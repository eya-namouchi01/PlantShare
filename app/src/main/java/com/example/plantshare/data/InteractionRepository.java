package com.example.plantshare.data;

import com.example.plantshare.model.Comment;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Transaction;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Likes, reports and comments of a photo.
 * Counters stored in the photo document are always updated in the same
 * transaction or batch as the sub-document, so they never drift.
 */
public class InteractionRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    private DocumentReference photoRef(String photoId) {
        return db.collection(FirestoreContract.PHOTOS).document(photoId);
    }

    // ---------------------------------------------------------------- likes

    /** True if the current user (anonymous or registered) already liked the photo. */
    public void isLiked(String photoId, Callback<Boolean> callback) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) {
            callback.onSuccess(false);
            return;
        }
        photoRef(photoId).collection(FirestoreContract.LIKES).document(uid)
                .get()
                .addOnSuccessListener(snapshot -> callback.onSuccess(snapshot.exists()))
                .addOnFailureListener(callback::onError);
    }

    /**
     * Likes the photo if not liked yet, removes the like otherwise.
     * Returns the new state (true = liked).
     */
    public void toggleLike(String photoId, Callback<Boolean> callback) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) {
            callback.onError(new IllegalStateException("No signed-in user"));
            return;
        }
        DocumentReference photo = photoRef(photoId);
        DocumentReference like = photo.collection(FirestoreContract.LIKES).document(uid);

        db.runTransaction((Transaction.Function<Boolean>) transaction -> {
                    if (transaction.get(like).exists()) {
                        transaction.delete(like);
                        transaction.update(photo, FirestoreContract.F_LIKE_COUNT, FieldValue.increment(-1));
                        return false;
                    }
                    Map<String, Object> data = new HashMap<>();
                    data.put(FirestoreContract.F_CREATED_AT, FieldValue.serverTimestamp());
                    transaction.set(like, data);
                    transaction.update(photo, FirestoreContract.F_LIKE_COUNT, FieldValue.increment(1));
                    return true;
                })
                .addOnSuccessListener(callback::onSuccess)
                .addOnFailureListener(callback::onError);
    }

    // -------------------------------------------------------------- reports

    /** True if the current user already reported the photo. */
    public void isReported(String photoId, Callback<Boolean> callback) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) {
            callback.onSuccess(false);
            return;
        }
        db.collection(FirestoreContract.REPORTS).document(photoId + "_" + uid)
                .get()
                .addOnSuccessListener(snapshot -> callback.onSuccess(snapshot.exists()))
                .addOnFailureListener(callback::onError);
    }

    /** Ids of the photos the current user reported as inappropriate or spam (hidden from their feed). */
    public void getMyReportedPhotoIds(Callback<Set<String>> callback) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) {
            callback.onSuccess(new HashSet<>());
            return;
        }
        db.collection(FirestoreContract.REPORTS)
                .whereEqualTo("reporterId", uid)
                .get()
                .addOnSuccessListener(snapshot -> {
                    Set<String> ids = new HashSet<>();
                    snapshot.getDocuments().forEach(doc -> {
                        String photoId = doc.getString("photoId");
                        String reason = doc.getString("reason");
                        if (photoId != null && FirestoreContract.isAbuseReason(reason)) ids.add(photoId);
                    });
                    callback.onSuccess(ids);
                })
                .addOnFailureListener(callback::onError);
    }

    /**
     * Reports the photo. A user can report a given photo only once:
     * returns true for a new report, false if it was already reported.
     */
    public void report(String photoId, String reason, Callback<Boolean> callback) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) {
            callback.onError(new IllegalStateException("No signed-in user"));
            return;
        }
        DocumentReference photo = photoRef(photoId);
        DocumentReference report = db.collection(FirestoreContract.REPORTS).document(photoId + "_" + uid);

        db.runTransaction((Transaction.Function<Boolean>) transaction -> {
                    if (transaction.get(report).exists()) {
                        return false;
                    }
                    Map<String, Object> data = new HashMap<>();
                    data.put("photoId", photoId);
                    data.put("reporterId", uid);
                    data.put("reason", reason);
                    data.put(FirestoreContract.F_CREATED_AT, FieldValue.serverTimestamp());
                    transaction.set(report, data);
                    transaction.update(photo, FirestoreContract.F_REPORT_COUNT, FieldValue.increment(1));
                    if (FirestoreContract.isAbuseReason(reason)) {
                        transaction.update(photo, FirestoreContract.F_ABUSE_REPORT_COUNT, FieldValue.increment(1));
                    }
                    return true;
                })
                .addOnSuccessListener(callback::onSuccess)
                .addOnFailureListener(callback::onError);
    }

    // ------------------------------------------------------------- comments

    /**
     * Listens to the comments of a photo, oldest first, in real time.
     * The caller must call remove() on the returned registration.
     */
    public ListenerRegistration listenComments(String photoId, Callback<List<Comment>> callback) {
        return photoRef(photoId).collection(FirestoreContract.COMMENTS)
                .orderBy(FirestoreContract.F_CREATED_AT, Query.Direction.ASCENDING)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        callback.onError(error);
                        return;
                    }
                    if (snapshot != null) callback.onSuccess(snapshot.toObjects(Comment.class));
                });
    }

    /** Adds a comment and increments the comment counter in one batch. */
    public void addComment(String photoId, String authorName, String text, Callback<Void> callback) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) {
            callback.onError(new IllegalStateException("No signed-in user"));
            return;
        }
        DocumentReference photo = photoRef(photoId);
        DocumentReference comment = photo.collection(FirestoreContract.COMMENTS).document();

        WriteBatch batch = db.batch();
        batch.set(comment, new Comment(uid, authorName, text));
        batch.update(photo, FirestoreContract.F_COMMENT_COUNT, FieldValue.increment(1));
        batch.commit()
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(callback::onError);
    }
}
