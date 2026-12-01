package com.example.plantshare.notification;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.plantshare.data.FirestoreContract;
import com.example.plantshare.data.FollowRepository;
import com.example.plantshare.data.NotificationRepository;
import com.example.plantshare.model.AppNotification;
import com.example.plantshare.data.PhotoRepository;
import com.example.plantshare.model.Follow;
import com.example.plantshare.model.Photo;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.Date;
import java.util.HashSet;
import java.util.Set;

/**
 * Background check: finds photos published since the last check and notifies the
 * ones whose author or place is followed by the signed-in user. Each notification is
 * also kept in users/{uid}/notifications so it can be opened again from the app.
 * Dates come from Firestore server timestamps only, so a wrong device clock has no effect.
 * doWork() runs on a background thread, so Firestore tasks are awaited directly.
 */
public class NewPhotosWorker extends Worker {

    private static final String TAG = "NewPhotosWorker";
    private static final String PREFS = "notifications";
    private static final String KEY_LAST_CHECK = "last_check_millis";
    private static final int MAX_PHOTOS_PER_CHECK = 50;

    public NewPhotosWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.isAnonymous()) {
            Log.d(TAG, "No registered user, nothing to check");
            return Result.success();
        }

        // One check date per account, so that switching accounts on the same device loses nothing.
        String lastCheckKey = KEY_LAST_CHECK + "_" + user.getUid();
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long lastCheck = prefs.getLong(lastCheckKey, 0);

        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();

            // First run for this account: start after the newest existing photo.
            if (lastCheck == 0) {
                long start = newestPhotoTime(db);
                prefs.edit().putLong(lastCheckKey, start).apply();
                Log.d(TAG, "First check for " + user.getUid() + ", starting after " + new Date(start));
                return Result.success();
            }

            Set<String> followedAuthors = new HashSet<>();
            Set<String> followedPlaces = new HashSet<>();
            QuerySnapshot follows = Tasks.await(db.collection(FirestoreContract.USERS)
                    .document(user.getUid())
                    .collection(FirestoreContract.FOLLOWS)
                    .get());
            for (DocumentSnapshot doc : follows) {
                Follow follow = doc.toObject(Follow.class);
                if (follow == null || follow.targetId == null) continue;
                if (FirestoreContract.FOLLOW_AUTHOR.equals(follow.type)) {
                    followedAuthors.add(follow.targetId);
                } else if (FirestoreContract.FOLLOW_PLACE.equals(follow.type)) {
                    followedPlaces.add(follow.targetId);
                }
            }

            QuerySnapshot photos = Tasks.await(db.collection(FirestoreContract.PHOTOS)
                    .whereGreaterThan(FirestoreContract.F_CREATED_AT, new Timestamp(new Date(lastCheck)))
                    .orderBy(FirestoreContract.F_CREATED_AT, Query.Direction.ASCENDING)
                    .limit(MAX_PHOTOS_PER_CHECK)
                    .get());

            long newestSeen = lastCheck;
            int notified = 0;
            for (DocumentSnapshot doc : photos) {
                Photo photo = doc.toObject(Photo.class);
                if (photo == null || photo.createdAt == null) continue;
                newestSeen = Math.max(newestSeen, photo.createdAt.toDate().getTime());

                if (user.getUid().equals(photo.authorId)) continue;
                if (photo.abuseReportCount >= PhotoRepository.REPORT_HIDE_THRESHOLD) continue;

                boolean byAuthor = photo.authorId != null && followedAuthors.contains(photo.authorId);
                boolean byPlace = followedPlaces.contains(FollowRepository.placeKey(photo.site, photo.placeName));
                if (byAuthor || byPlace) {
                    NotificationHelper.showNewPhoto(context, photo, byAuthor);
                    saveToHistory(context, user.getUid(), photo, byAuthor);
                    notified++;
                }
            }
            prefs.edit().putLong(lastCheckKey, newestSeen).apply();
            Log.d(TAG, "User " + user.getUid() + ": " + followedAuthors.size() + " author(s) and "
                    + followedPlaces.size() + " place(s) followed, " + photos.size()
                    + " new photo(s) since " + new Date(lastCheck) + ", " + notified + " notification(s)");
            return Result.success();
        } catch (Exception e) {
            Log.w(TAG, "Check failed, will retry", e);
            return Result.retry();
        }
    }

    private static void saveToHistory(Context context, String uid, Photo photo, boolean byAuthor) {
        try {
            Tasks.await(new NotificationRepository().save(uid, new AppNotification(photo.id,
                    NotificationHelper.titleOf(context, photo, byAuthor),
                    NotificationHelper.textOf(context, photo),
                    photo.thumbnailBase64)));
        } catch (Exception e) {
            // The system notification is already shown; only the history entry is missing.
            Log.w(TAG, "Notification history saving failed", e);
        }
    }

    /** Server time of the most recent photo, or 1 ms if there is none yet. */
    private static long newestPhotoTime(FirebaseFirestore db) throws Exception {
        QuerySnapshot newest = Tasks.await(db.collection(FirestoreContract.PHOTOS)
                .orderBy(FirestoreContract.F_CREATED_AT, Query.Direction.DESCENDING)
                .limit(1)
                .get());
        for (DocumentSnapshot doc : newest) {
            Timestamp createdAt = doc.getTimestamp(FirestoreContract.F_CREATED_AT);
            if (createdAt != null) return createdAt.toDate().getTime();
        }
        return 1;
    }
}