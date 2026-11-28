package com.example.plantshare.data;

import com.example.plantshare.model.Photo;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reads and writes documents of the "photos" collection. */
public class PhotoRepository {

    /** How many recent photos are loaded before shuffling for the random feed. */
    private static final int FEED_POOL_SIZE = 100;

    /** Photos reported as inappropriate or spam by at least this many users are hidden from lists. */
    public static final int REPORT_HIDE_THRESHOLD = 10;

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
