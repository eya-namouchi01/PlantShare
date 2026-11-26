package com.example.plantshare.model;

import java.util.Date;

/**
 * Search criteria chosen in the filter sheet. Never stored in Firestore.
 * A null field means "no filter on this criterion".
 */
public class PhotoFilter {

    public String site;
    public String placeName;
    public Date startDate;
    public Date endDate;
    public String authorId;
    public Double centerLatitude;
    public Double centerLongitude;
    public Integer radiusMeters;

    public boolean isEmpty() {
        return site == null && placeName == null && startDate == null && endDate == null
                && authorId == null && radiusMeters == null;
    }

    public boolean hasRadius() {
        return centerLatitude != null && centerLongitude != null && radiusMeters != null;
    }
}
