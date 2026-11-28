package com.example.plantshare.model;

import java.io.Serializable;
import java.util.Date;

/**
 * Search criteria chosen in the filter sheet. Never stored in Firestore.
 * A null field means "no filter on this criterion".
 */
public class PhotoFilter implements Serializable {

    public String site;
    public String placeName;
    public Date startDate;
    public Date endDate;
    public String authorId;
    public Double centerLatitude;
    public Double centerLongitude;
    public Integer radiusMeters;

    public boolean hasPeriod() {
        return startDate != null || endDate != null;
    }

    public boolean hasRadius() {
        return centerLatitude != null && centerLongitude != null && radiusMeters != null;
    }

    /** Number of active criteria (a period counts as one). */
    public int countActive() {
        int count = 0;
        if (site != null) count++;
        if (placeName != null) count++;
        if (hasPeriod()) count++;
        if (authorId != null) count++;
        if (hasRadius()) count++;
        return count;
    }

    public boolean isEmpty() {
        return countActive() == 0;
    }
}
