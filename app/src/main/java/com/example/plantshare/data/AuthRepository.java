package com.example.plantshare.data;

import android.util.Log;

import androidx.annotation.Nullable;

import com.example.plantshare.model.User;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * All account operations: anonymous session, registration, login, logout.
 * Screens never call FirebaseAuth directly.
 */
public class AuthRepository {

    private static final String TAG = "AuthRepository";
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    @Nullable
    public FirebaseUser getCurrentUser() {
        return auth.getCurrentUser();
    }

    @Nullable
    public String getUid() {
        FirebaseUser user = auth.getCurrentUser();
        return user == null ? null : user.getUid();
    }

    /** True for a user with an e-mail account, false for an anonymous visitor. */
    public boolean isRegistered() {
        FirebaseUser user = auth.getCurrentUser();
        return user != null && !user.isAnonymous();
    }

    /** Name shown in the app; falls back to the e-mail if no name was set. */
    @Nullable
    public String getDisplayName() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || user.isAnonymous()) {
            return null;
        }
        String name = user.getDisplayName();
        return (name == null || name.isEmpty()) ? user.getEmail() : name;
    }

    /** Creates an anonymous session if nobody is signed in. */
    public void ensureSignedIn(@Nullable Callback<FirebaseUser> callback) {
        FirebaseUser current = auth.getCurrentUser();
        if (current != null) {
            if (callback != null) callback.onSuccess(current);
            return;
        }
        auth.signInAnonymously()
                .addOnSuccessListener(result -> {
                    Log.d(TAG, "Anonymous session created: " + result.getUser().getUid());
                    if (callback != null) callback.onSuccess(result.getUser());
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Anonymous sign-in failed", e);
                    if (callback != null) callback.onError(e);
                });
    }

    /**
     * Creates an e-mail account. If the visitor is anonymous, the anonymous
     * account is upgraded (same uid), so likes made before registering are kept.
     * Then stores the display name in Auth and in users/{uid}.
     */
    public void register(String displayName, String email, String password,
                         Callback<FirebaseUser> callback) {
        FirebaseUser current = auth.getCurrentUser();
        Task<AuthResult> createTask;
        if (current != null && current.isAnonymous()) {
            AuthCredential credential = EmailAuthProvider.getCredential(email, password);
            createTask = current.linkWithCredential(credential);
        } else {
            createTask = auth.createUserWithEmailAndPassword(email, password);
        }

        createTask
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    FirebaseUser user = task.getResult().getUser();
                    UserProfileChangeRequest profile = new UserProfileChangeRequest.Builder()
                            .setDisplayName(displayName)
                            .build();
                    return user.updateProfile(profile);
                })
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    String uid = auth.getCurrentUser().getUid();
                    return db.collection(FirestoreContract.USERS)
                            .document(uid)
                            .set(new User(displayName, email));
                })
                .addOnSuccessListener(unused -> callback.onSuccess(auth.getCurrentUser()))
                .addOnFailureListener(callback::onError);
    }

    /** Signs in with an existing e-mail account (replaces the anonymous session). */
    public void login(String email, String password, Callback<FirebaseUser> callback) {
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> callback.onSuccess(result.getUser()))
                .addOnFailureListener(callback::onError);
    }

    /** Signs out, then opens a new anonymous session so browsing keeps working. */
    public void logout(@Nullable Callback<FirebaseUser> callback) {
        auth.signOut();
        ensureSignedIn(callback);
    }
}
