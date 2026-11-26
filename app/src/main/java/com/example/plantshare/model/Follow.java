package com.example.plantshare.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.ServerTimestamp;

/**
 * Document of the "users/{uid}/follows" sub-collection.
 * AUTHOR: targetId = uid of the followed user.
 * PLACE:  targetId = followed placeName.
 */
public class Follow {

    @DocumentId
    public String id;            // "{type}_{targetId}"

    public String type;          // FirestoreContract.FOLLOW_AUTHOR or FOLLOW_PLACE
    public String targetId;
    public String label;         // name shown to the user

    @ServerTimestamp
    public Timestamp createdAt;

    /** Required by Firestore. */
    public Follow() {
    }

    public Follow(String type, String targetId, String label) {
        this.type = type;
        this.targetId = targetId;
        this.label = label;
    }

    /** Builds the document id so that the same target cannot be followed twice. */
    public static String buildId(String type, String targetId) {
        return type + "_" + targetId;
    }
}
