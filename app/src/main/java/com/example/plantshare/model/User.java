package com.example.plantshare.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.ServerTimestamp;

/** Document of the "users" collection (registered users only). */
public class User {

    @DocumentId
    public String uid;

    public String displayName;
    public String email;

    @ServerTimestamp
    public Timestamp createdAt;

    /** Required by Firestore. */
    public User() {
    }

    public User(String displayName, String email) {
        this.displayName = displayName;
        this.email = email;
    }
}
