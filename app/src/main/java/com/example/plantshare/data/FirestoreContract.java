package com.example.plantshare.data;

/**
 * Single place where Firestore collection and field names are written.
 * Always use these constants instead of typing names by hand.
 */
public final class FirestoreContract {

    private FirestoreContract() {
    }

    // ----- Collections -----
    public static final String USERS = "users";
    public static final String FOLLOWS = "follows";        // users/{uid}/follows
    public static final String PHOTOS = "photos";
    public static final String LIKES = "likes";            // photos/{id}/likes
    public static final String COMMENTS = "comments";      // photos/{id}/comments
    public static final String MEDIA = "media";
    public static final String REPORTS = "reports";

    // ----- Common fields -----
    public static final String F_CREATED_AT = "createdAt";

    // ----- photos fields -----
    public static final String F_AUTHOR_ID = "authorId";
    public static final String F_AUTHOR_NAME = "authorName";
    public static final String F_SITE = "site";
    public static final String F_PLACE_NAME = "placeName";
    public static final String F_TAKEN_AT = "takenAt";
    public static final String F_LIKE_COUNT = "likeCount";
    public static final String F_COMMENT_COUNT = "commentCount";
    public static final String F_REPORT_COUNT = "reportCount";
    public static final String F_ABUSE_REPORT_COUNT = "abuseReportCount";

    // ----- follows fields -----
    public static final String F_TYPE = "type";
    public static final String F_TARGET_ID = "targetId";

    // ----- Site values -----
    public static final String SITE_TRIOLET = "triolet";
    public static final String SITE_JARDIN_PLANTES = "jardin_plantes";

    // ----- Follow types -----
    public static final String FOLLOW_AUTHOR = "AUTHOR";
    public static final String FOLLOW_PLACE = "PLACE";

    // ----- Media types -----
    public static final String MEDIA_IMAGE = "image";
    public static final String MEDIA_AUDIO = "audio";

    // ----- Report reasons -----
    public static final String REASON_INAPPROPRIATE = "INAPPROPRIATE_CONTENT";
    public static final String REASON_WRONG_IDENTIFICATION = "WRONG_IDENTIFICATION";
    public static final String REASON_WRONG_LOCATION = "WRONG_LOCATION";
    public static final String REASON_SPAM = "SPAM";
    public static final String REASON_OTHER = "OTHER";

    /** Reasons that hide the photo: for the reporter at once, for everyone above the threshold. */
    public static boolean isAbuseReason(String reason) {
        return REASON_INAPPROPRIATE.equals(reason) || REASON_SPAM.equals(reason);
    }
}
