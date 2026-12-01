package com.example.plantshare.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.ServerTimestamp;

/**
 * Document of the "users/{uid}/notifications" sub-collection: one notification
 * kept for a few days so it can be opened again from the app.
 * The document id is the photo id, so a photo is never listed twice.
 */
public class AppNotification {

    @DocumentId
    public String id;

    public String photoId;
    public String title;
    public String text;
    public String thumbnailBase64;

    @ServerTimestamp
    public Timestamp createdAt;

    /** Required by Firestore. */
    public AppNotification() {
    }

    public AppNotification(String photoId, String title, String text, String thumbnailBase64) {
        this.photoId = photoId;
        this.title = title;
        this.text = text;
        this.thumbnailBase64 = thumbnailBase64;
    }
}
