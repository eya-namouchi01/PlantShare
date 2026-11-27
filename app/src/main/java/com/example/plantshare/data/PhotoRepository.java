package com.example.plantshare.data;

import com.example.plantshare.model.Photo;
import com.google.firebase.firestore.FirebaseFirestore;

/** Reads and writes documents of the "photos" collection. */
public class PhotoRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** Creates a new photo document and returns its id. */
    public void createPhoto(Photo photo, Callback<String> callback) {
        db.collection(FirestoreContract.PHOTOS)
                .add(photo)
                .addOnSuccessListener(ref -> callback.onSuccess(ref.getId()))
                .addOnFailureListener(callback::onError);
    }
}
