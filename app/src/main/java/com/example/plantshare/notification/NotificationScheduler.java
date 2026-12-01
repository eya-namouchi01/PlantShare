package com.example.plantshare.notification;

import android.content.Context;

import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/** Schedules the new photos check with WorkManager. */
public final class NotificationScheduler {

    private static final String PERIODIC_WORK = "new_photos_periodic";
    private static final String IMMEDIATE_WORK = "new_photos_now";
    /** Shortest interval allowed by WorkManager. */
    private static final long INTERVAL_MINUTES = 15;

    private NotificationScheduler() {
    }

    private static Constraints networkConstraint() {
        return new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
    }

    /** Periodic check, kept across app restarts and reboots. */
    public static void schedulePeriodic(Context context) {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                NewPhotosWorker.class, INTERVAL_MINUTES, TimeUnit.MINUTES)
                .setConstraints(networkConstraint())
                .build();
        WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    /** One check as soon as possible, e.g. when the app is opened. */
    public static void checkNow(Context context) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(NewPhotosWorker.class)
                .setConstraints(networkConstraint())
                .build();
        WorkManager.getInstance(context)
                .enqueueUniqueWork(IMMEDIATE_WORK, ExistingWorkPolicy.REPLACE, request);
    }
}
