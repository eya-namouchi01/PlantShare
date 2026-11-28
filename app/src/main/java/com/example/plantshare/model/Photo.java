package com.example.plantshare.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.ServerTimestamp;

/**
 * Document of the "photos" collection: one published plant observation.
 * The full image and the voice note live in the "media" collection;
 * this document only keeps a small thumbnail and their ids.
 */
public class Photo {

    @DocumentId
    public String id;

    // Author
    public String authorId;
    public String authorName;

    // Media
    public String thumbnailBase64;   // JPEG ~300 px, shown in lists
    public String imageId;           // -> media/{imageId}
    public String audioId;           // -> media/{audioId}, null if no voice note
    public long audioDurationSec;

    // Texts
    public String description;
    public String howToGetThere;

    // Location
    public String site;              // FirestoreContract.SITE_*
    public String placeName;         // e.g. "Building 5"
    public double latitude;
    public double longitude;
    public boolean preciseLocation;  // false = rounded coordinates (~100 m)

    // Dates
    public Timestamp takenAt;
    @ServerTimestamp
    public Timestamp createdAt;

    // Species (filled by Pl@ntNet, may be null)
    public String speciesScientificName;
    public String speciesCommonName;
    public String family;
    public double identificationScore;
    public long gbifKey;

    // Counters
    public long likeCount;
    public long commentCount;
    public long reportCount;
    public long abuseReportCount;    // inappropriate content + spam only

    /** Required by Firestore. */
    public Photo() {
    }

    public boolean hasVoiceNote() {
        return audioId != null && !audioId.isEmpty();
    }

    public boolean hasSpecies() {
        return speciesScientificName != null && !speciesScientificName.isEmpty();
    }
}
