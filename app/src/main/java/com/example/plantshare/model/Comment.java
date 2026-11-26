package com.example.plantshare.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.ServerTimestamp;

/** Document of the "photos/{photoId}/comments" sub-collection. */
public class Comment {

    @DocumentId
    public String id;

    public String authorId;
    public String authorName;
    public String text;

    @ServerTimestamp
    public Timestamp createdAt;

    /** Required by Firestore. */
    public Comment() {
    }

    public Comment(String authorId, String authorName, String text) {
        this.authorId = authorId;
        this.authorName = authorName;
        this.text = text;
    }
}
