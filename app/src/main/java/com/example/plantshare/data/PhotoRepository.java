package com.example.plantshare.data;

import com.example.plantshare.model.Photo;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Reads and writes documents of the "photos" collection. */
public class PhotoRepository {

    /** How many recent photos are loaded before shuffling for the random feed. */
    private static final int FEED_POOL_SIZE = 100;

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
                    List<Photo> photos = toPhotos(snapshot);
                    Collections.shuffle(photos);
                    callback.onSuccess(photos.size() > limit
                            ? new ArrayList<>(photos.subList(0, limit))
                            : photos);
                })
                .addOnFailureListener(callback::onError);
    }

    /** Loads one photo by id (used by the detail screen). */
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

    private static List<Photo> toPhotos(QuerySnapshot snapshot) {
        List<Photo> photos = new ArrayList<>();
        for (Photo photo : snapshot.toObjects(Photo.class)) {
            if (photo != null) photos.add(photo);
        }
        return photos;
    }
}
