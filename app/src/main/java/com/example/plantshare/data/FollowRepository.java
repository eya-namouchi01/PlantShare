package com.example.plantshare.data;

import androidx.annotation.Nullable;

import com.example.plantshare.model.Follow;
import com.example.plantshare.util.TextNormalizer;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Follows of the signed-in user, stored in users/{uid}/follows/{type}_{targetId}.
 * An author is identified by its uid, a place by its site and normalised name.
 */
public class FollowRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final AuthRepository authRepository = new AuthRepository();

    /** Key shared by "Bâtiment 5" and "batiment 5" on the same site, e.g. "triolet-batiment5". */
    public static String placeKey(@Nullable String site, @Nullable String placeName) {
        return (site == null ? "" : site) + "-" + TextNormalizer.normalize(placeName);
    }

    public void isFollowing(String type, String targetId, Callback<Boolean> callback) {
        DocumentReference ref = followRef(type, targetId);
        if (ref == null) {
            callback.onSuccess(false);
            return;
        }
        ref.get()
                .addOnSuccessListener(snapshot -> callback.onSuccess(snapshot.exists()))
                .addOnFailureListener(callback::onError);
    }

    public void follow(String type, String targetId, String label, Callback<Void> callback) {
        DocumentReference ref = followRef(type, targetId);
        if (ref == null) {
            callback.onError(new IllegalStateException("Not signed in"));
            return;
        }
        ref.set(new Follow(type, targetId, label))
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(callback::onError);
    }

    public void unfollow(String type, String targetId, Callback<Void> callback) {
        DocumentReference ref = followRef(type, targetId);
        if (ref == null) {
            callback.onError(new IllegalStateException("Not signed in"));
            return;
        }
        ref.delete()
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(callback::onError);
    }

    @Nullable
    private DocumentReference followRef(String type, String targetId) {
        String uid = authRepository.getUid();
        if (uid == null) return null;
        return db.collection(FirestoreContract.USERS)
                .document(uid)
                .collection(FirestoreContract.FOLLOWS)
                .document(Follow.buildId(type, targetId));
    }
}
