package com.example.plantshare.data;

import com.example.plantshare.model.AppNotification;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Recent notifications of a user, stored in users/{uid}/notifications and kept 7 days. */
public class NotificationRepository {

    public static final String NOTIFICATIONS = "notifications";
    public static final long RETENTION_DAYS = 7;

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    private CollectionReference collection(String uid) {
        return db.collection(FirestoreContract.USERS).document(uid).collection(NOTIFICATIONS);
    }

    /** Returns a Task so that the background worker can wait for it. */
    public Task<Void> save(String uid, AppNotification notification) {
        return collection(uid).document(notification.photoId).set(notification);
    }

    /** Notifications of the last 7 days, newest first; older ones are deleted. */
    public void getRecent(String uid, Callback<List<AppNotification>> callback) {
        long cutoffMillis = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(RETENTION_DAYS);
        collection(uid)
                .orderBy(FirestoreContract.F_CREATED_AT, Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<AppNotification> recent = new ArrayList<>();
                    WriteBatch cleanup = db.batch();
                    int expired = 0;
                    for (DocumentSnapshot doc : snapshot) {
                        AppNotification notification = doc.toObject(AppNotification.class);
                        if (notification == null) continue;
                        Timestamp createdAt = notification.createdAt;
                        if (createdAt != null && createdAt.toDate().before(new Date(cutoffMillis))) {
                            cleanup.delete(doc.getReference());
                            expired++;
                        } else {
                            recent.add(notification);
                        }
                    }
                    if (expired > 0) cleanup.commit();
                    callback.onSuccess(recent);
                })
                .addOnFailureListener(callback::onError);
    }
}
