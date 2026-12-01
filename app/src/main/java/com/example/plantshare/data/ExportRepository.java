package com.example.plantshare.data;

import com.example.plantshare.model.Photo;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.List;

/** Loads the observations exported as RDF. Photos hidden after abuse reports are never exported. */
public class ExportRepository {

    /** Keeps one export within the free Firestore read quota. */
    private static final int MAX_EXPORTED_PHOTOS = 500;

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** All public observations, most recent first. */
    public void getAllPhotos(Callback<List<Photo>> callback) {
        db.collection(FirestoreContract.PHOTOS)
                .orderBy(FirestoreContract.F_CREATED_AT, Query.Direction.DESCENDING)
                .limit(MAX_EXPORTED_PHOTOS)
                .get()
                .addOnSuccessListener(snapshot -> callback.onSuccess(visiblePhotos(snapshot)))
                .addOnFailureListener(callback::onError);
    }

    /** Observations published by one author. */
    public void getPhotosOf(String authorId, Callback<List<Photo>> callback) {
        db.collection(FirestoreContract.PHOTOS)
                .whereEqualTo(FirestoreContract.F_AUTHOR_ID, authorId)
                .get()
                .addOnSuccessListener(snapshot -> callback.onSuccess(visiblePhotos(snapshot)))
                .addOnFailureListener(callback::onError);
    }

    private static List<Photo> visiblePhotos(QuerySnapshot snapshot) {
        List<Photo> photos = new ArrayList<>();
        for (DocumentSnapshot doc : snapshot) {
            Photo photo = doc.toObject(Photo.class);
            if (photo != null && photo.abuseReportCount < PhotoRepository.REPORT_HIDE_THRESHOLD) {
                photos.add(photo);
            }
        }
        return photos;
    }
}