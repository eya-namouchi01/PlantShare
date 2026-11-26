package com.example.plantshare.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.ServerTimestamp;

/**
 * Document of the "media" collection: a file (image or audio) stored as Base64.
 * A Firestore document must stay under 1 MB.
 */
public class Media {

    @DocumentId
    public String id;

    public String type;          // FirestoreContract.MEDIA_IMAGE or MEDIA_AUDIO
    public String dataBase64;
    public long sizeBytes;
    public long durationSec;     // audio only
    public String ownerId;

    @ServerTimestamp
    public Timestamp createdAt;

    /** Required by Firestore. */
    public Media() {
    }
}
