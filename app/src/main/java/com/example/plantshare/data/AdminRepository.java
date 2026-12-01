package com.example.plantshare.data;

import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Administrator role. An administrator has a document admins/{uid}, created by hand
 * in the Firebase console; the security rules forbid creating it from the app.
 */
public class AdminRepository {

    public static final String ADMINS = "admins";

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final AuthRepository authRepository = new AuthRepository();

    public void isAdmin(Callback<Boolean> callback) {
        String uid = authRepository.getUid();
        if (uid == null || !authRepository.isRegistered()) {
            callback.onSuccess(false);
            return;
        }
        db.collection(ADMINS).document(uid).get()
                .addOnSuccessListener(snapshot -> callback.onSuccess(snapshot.exists()))
                .addOnFailureListener(callback::onError);
    }
}