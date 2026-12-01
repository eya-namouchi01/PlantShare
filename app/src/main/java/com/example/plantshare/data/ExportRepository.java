package com.example.plantshare.data;

import com.example.plantshare.model.Photo;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.List;

/** Loads the data exported as RDF. */
public class ExportRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** All photos published by one author. */
    public void getPhotosOf(String authorId, Callback<List<Photo>> callback) {
        db.collection(FirestoreContract.PHOTOS)
                .whereEqualTo(FirestoreContract.F_AUTHOR_ID, authorId)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<Photo> photos = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot) {
                        Photo photo = doc.toObject(Photo.class);
                        if (photo != null) photos.add(photo);
                    }
                    callback.onSuccess(photos);
                })
                .addOnFailureListener(callback::onError);
    }
}
