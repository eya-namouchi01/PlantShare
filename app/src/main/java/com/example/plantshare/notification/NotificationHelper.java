package com.example.plantshare.notification;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.TextUtils;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.plantshare.R;
import com.example.plantshare.model.Photo;
import com.example.plantshare.ui.detail.PhotoDetailActivity;

/** Local notifications announcing new photos from followed authors or places. */
public final class NotificationHelper {

    public static final String CHANNEL_NEW_PHOTOS = "new_photo_alerts";

    private NotificationHelper() {
    }

    /** The channel must exist before any notification is posted (Android 8+). */
    public static void createChannel(Context context) {
        NotificationChannel channel = new NotificationChannel(CHANNEL_NEW_PHOTOS,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(context.getString(R.string.notification_channel_description));
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    public static boolean canNotify(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    public static String titleOf(Context context, Photo photo, boolean fromFollowedAuthor) {
        return fromFollowedAuthor
                ? context.getString(R.string.notification_new_photo_author, photo.authorName)
                : context.getString(R.string.notification_new_photo_place, photo.placeName);
    }

    /** Species name when known, otherwise the place. */
    public static String textOf(Context context, Photo photo) {
        if (!TextUtils.isEmpty(photo.speciesCommonName)) return photo.speciesCommonName;
        if (!TextUtils.isEmpty(photo.speciesScientificName)) return photo.speciesScientificName;
        return context.getString(R.string.notification_new_photo_text, photo.placeName);
    }

    /** Shows one notification; tapping it opens the photo detail. */
    @SuppressWarnings("MissingPermission") // checked by canNotify()
    public static void showNewPhoto(Context context, Photo photo, boolean fromFollowedAuthor) {
        if (photo.id == null) return;
        if (!canNotify(context)) {
            Log.w("NotificationHelper", "Notifications are disabled for PlantShare");
            return;
        }

        String title = titleOf(context, photo, fromFollowedAuthor);
        String text = textOf(context, photo);

        Intent intent = new Intent(context, PhotoDetailActivity.class)
                .putExtra(PhotoDetailActivity.EXTRA_PHOTO_ID, photo.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(context, photo.id.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_NEW_PHOTOS)
                .setSmallIcon(R.drawable.ic_leaf)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH);

        NotificationManagerCompat.from(context).notify(photo.id.hashCode(), builder.build());
    }
}
