package com.example.plantshare.data;

import android.location.Location;

import com.example.plantshare.model.FilterOptions;
import com.example.plantshare.model.Photo;
import com.example.plantshare.model.PhotoFilter;
import com.example.plantshare.util.TextNormalizer;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads and writes documents of the "photos" collection. */
public class PhotoRepository {

    /** How many recent photos are loaded before shuffling for the random feed. */
    private static final int FEED_POOL_SIZE = 100;

    /** Photos reported as inappropriate or spam by at least this many users are hidden from lists. */
    public static final int REPORT_HIDE_THRESHOLD = 10;

    /** How many photos are read for a filtered search or to build the filter options. */
    private static final int SEARCH_POOL_SIZE = 300;

    /** Maximum number of ids accepted by a Firestore "in" query. */
    private static final int MAX_IN_QUERY_SIZE = 30;

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** Creates a new photo document and returns its id. */
    public void createPhoto(Photo photo, Callback<String> callback) {
        db.collection(FirestoreContract.PHOTOS)
                .add(photo)
                .addOnSuccessListener(ref -> callback.onSuccess(ref.getId()))
                .addOnFailureListener(callback::onError);
    }

    /**
     * Discovery feed: loads the most recent photos, shuffles them and keeps
     * {@code limit} of them, so the order changes at every refresh.
     */
    public void getRandomFeed(int limit, Callback<List<Photo>> callback) {
        db.collection(FirestoreContract.PHOTOS)
                .orderBy(FirestoreContract.F_CREATED_AT, Query.Direction.DESCENDING)
                .limit(FEED_POOL_SIZE)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<Photo> photos = withoutHiddenPhotos(toPhotos(snapshot));
                    Collections.shuffle(photos);
                    callback.onSuccess(photos.size() > limit
                            ? new ArrayList<>(photos.subList(0, limit))
                            : photos);
                })
                .addOnFailureListener(callback::onError);
    }

    /** Loads one photo by id. */
    public void getPhoto(String photoId, Callback<Photo> callback) {
        db.collection(FirestoreContract.PHOTOS)
                .document(photoId)
                .get()
                .addOnSuccessListener(snapshot -> {
                    Photo photo = snapshot.toObject(Photo.class);
                    if (photo == null) {
                        callback.onError(new IllegalStateException("Photo not found: " + photoId));
                    } else {
                        callback.onSuccess(photo);
                    }
                })
                .addOnFailureListener(callback::onError);
    }

    /**
     * Listens to one photo in real time (counters update as soon as someone
     * likes or comments). The caller must call remove() on the returned registration.
     */
    public ListenerRegistration listenPhoto(String photoId, Callback<Photo> callback) {
        return db.collection(FirestoreContract.PHOTOS)
                .document(photoId)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        callback.onError(error);
                        return;
                    }
                    Photo photo = snapshot == null ? null : snapshot.toObject(Photo.class);
                    if (photo != null) callback.onSuccess(photo);
                });
    }

    /**
     * Reloads the given photos (up to 30) and returns them in the same order,
     * used to refresh counters without reshuffling the feed.
     */
    public void getPhotosByIds(List<String> ids, Callback<List<Photo>> callback) {
        if (ids.isEmpty()) {
            callback.onSuccess(new ArrayList<>());
            return;
        }
        List<String> requested = ids.size() > MAX_IN_QUERY_SIZE ? ids.subList(0, MAX_IN_QUERY_SIZE) : ids;
        db.collection(FirestoreContract.PHOTOS)
                .whereIn(FieldPath.documentId(), new ArrayList<>(requested))
                .get()
                .addOnSuccessListener(snapshot -> {
                    Map<String, Photo> byId = new HashMap<>();
                    for (Photo photo : toPhotos(snapshot)) byId.put(photo.id, photo);
                    List<Photo> ordered = new ArrayList<>();
                    for (String id : requested) {
                        Photo photo = byId.get(id);
                        if (photo != null) ordered.add(photo);
                    }
                    callback.onSuccess(withoutHiddenPhotos(ordered));
                })
                .addOnFailureListener(callback::onError);
    }

    /**
     * Filtered search. Only one criterion (author or site) is sent to Firestore,
     * which needs no composite index; all criteria are then checked in Java.
     * Results are sorted from the most recent to the oldest.
     */
    public void search(PhotoFilter filter, Callback<List<Photo>> callback) {
        Query query = db.collection(FirestoreContract.PHOTOS);
        if (filter.authorId != null) {
            query = query.whereEqualTo(FirestoreContract.F_AUTHOR_ID, filter.authorId);
        } else if (filter.site != null) {
            query = query.whereEqualTo(FirestoreContract.F_SITE, filter.site);
        }
        query.limit(SEARCH_POOL_SIZE)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<Photo> results = new ArrayList<>();
                    for (Photo photo : withoutHiddenPhotos(toPhotos(snapshot))) {
                        if (matches(photo, filter)) results.add(photo);
                    }
                    Collections.sort(results, (a, b) -> {
                        if (a.createdAt == null) return b.createdAt == null ? 0 : 1;
                        if (b.createdAt == null) return -1;
                        return b.createdAt.compareTo(a.createdAt);
                    });
                    callback.onSuccess(results);
                })
                .addOnFailureListener(callback::onError);
    }

    /** Recent photos to show on the map (hidden photos excluded). */
    public void getMapPhotos(Callback<List<Photo>> callback) {
        db.collection(FirestoreContract.PHOTOS)
                .orderBy(FirestoreContract.F_CREATED_AT, Query.Direction.DESCENDING)
                .limit(SEARCH_POOL_SIZE)
                .get()
                .addOnSuccessListener(snapshot -> callback.onSuccess(withoutHiddenPhotos(toPhotos(snapshot))))
                .addOnFailureListener(callback::onError);
    }

    /** Distinct place names and authors of the published photos. */
    public void getFilterOptions(Callback<FilterOptions> callback) {
        db.collection(FirestoreContract.PHOTOS)
                .orderBy(FirestoreContract.F_CREATED_AT, Query.Direction.DESCENDING)
                .limit(SEARCH_POOL_SIZE)
                .get()
                .addOnSuccessListener(snapshot -> {
                    // For each normalized place, keep the spelling used most often.
                    Map<String, Map<String, Integer>> spellings = new HashMap<>();
                    Map<String, String> authors = new LinkedHashMap<>();
                    for (Photo photo : toPhotos(snapshot)) {
                        if (photo.placeName != null && !photo.placeName.trim().isEmpty()) {
                            String place = photo.placeName.trim();
                            Map<String, Integer> counts = spellings.computeIfAbsent(
                                    TextNormalizer.normalize(place), k -> new HashMap<>());
                            counts.merge(place, 1, Integer::sum);
                        }
                        if (photo.authorId != null && photo.authorName != null
                                && !authors.containsKey(photo.authorId)) {
                            authors.put(photo.authorId, photo.authorName);
                        }
                    }
                    List<String> places = new ArrayList<>();
                    for (Map<String, Integer> counts : spellings.values()) {
                        String best = null;
                        int bestCount = 0;
                        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                            if (entry.getValue() > bestCount) {
                                best = entry.getKey();
                                bestCount = entry.getValue();
                            }
                        }
                        places.add(best);
                    }
                    Collections.sort(places, String.CASE_INSENSITIVE_ORDER);
                    callback.onSuccess(new FilterOptions(places, authors));
                })
                .addOnFailureListener(callback::onError);
    }

    /** True if the photo satisfies every criterion of the filter. */
    private static boolean matches(Photo photo, PhotoFilter filter) {
        if (filter.site != null && !filter.site.equals(photo.site)) return false;
        if (filter.authorId != null && !filter.authorId.equals(photo.authorId)) return false;

        // Place: tolerant match, "bat 5" finds "Bâtiment 5".
        if (filter.placeName != null) {
            String wanted = TextNormalizer.normalize(filter.placeName);
            if (!TextNormalizer.normalize(photo.placeName).contains(wanted)) return false;
        }

        if (filter.hasPeriod()) {
            if (photo.takenAt == null) return false;
            Date takenAt = photo.takenAt.toDate();
            if (filter.startDate != null && takenAt.before(filter.startDate)) return false;
            if (filter.endDate != null && takenAt.after(filter.endDate)) return false;
        }

        if (filter.hasRadius()) {
            float[] distance = new float[1];
            Location.distanceBetween(filter.centerLatitude, filter.centerLongitude,
                    photo.latitude, photo.longitude, distance);
            if (distance[0] > filter.radiusMeters) return false;
        }
        return true;
    }

    private static List<Photo> withoutHiddenPhotos(List<Photo> photos) {
        List<Photo> visible = new ArrayList<>();
        for (Photo photo : photos) {
            if (photo.abuseReportCount < REPORT_HIDE_THRESHOLD) visible.add(photo);
        }
        return visible;
    }

    private static List<Photo> toPhotos(QuerySnapshot snapshot) {
        List<Photo> photos = new ArrayList<>();
        for (Photo photo : snapshot.toObjects(Photo.class)) {
            if (photo != null) photos.add(photo);
        }
        return photos;
    }
}
