package com.example.plantshare.data;

import com.example.plantshare.model.Media;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Stores files (images, voice notes) as Base64 documents in the "media" collection.
 * Each document must stay under the 1 MB Firestore limit.
 */
public class MediaRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** Saves one file and returns the id of the new media document. */
    public void saveMedia(String type, String dataBase64, long sizeBytes, long durationSec,
                          Callback<String> callback) {
        Media media = new Media();
        media.type = type;
        media.dataBase64 = dataBase64;
        media.sizeBytes = sizeBytes;
        media.durationSec = durationSec;
        media.ownerId = FirebaseAuth.getInstance().getUid();

        db.collection(FirestoreContract.MEDIA)
                .add(media)
                .addOnSuccessListener(ref -> callback.onSuccess(ref.getId()))
                .addOnFailureListener(callback::onError);
    }

    /** Loads one media document (used by the photo detail screen). */
    public void getMedia(String mediaId, Callback<Media> callback) {
        db.collection(FirestoreContract.MEDIA)
                .document(mediaId)
                .get()
                .addOnSuccessListener(snapshot -> {
                    Media media = snapshot.toObject(Media.class);
                    if (media == null) {
                        callback.onError(new IllegalStateException("Media not found: " + mediaId));
                    } else {
                        callback.onSuccess(media);
                    }
                })
                .addOnFailureListener(callback::onError);
    }
}
