package com.example.plantshare.model;

import androidx.annotation.Nullable;

/** Species information gathered from GBIF for the detail screen. */
public class GbifInfo {

    public long speciesKey;
    @Nullable public String frenchName;
    @Nullable public String kingdom;
    @Nullable public String order;
    @Nullable public String family;
    /** Number of observations recorded in France, -1 if unknown. */
    public long occurrencesInFrance = -1;
}
