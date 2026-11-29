package com.example.plantshare.model;

import androidx.annotation.Nullable;

/** One species proposed by Pl@ntNet for a photo. */
public class SpeciesSuggestion {

    public final String scientificName;
    @Nullable public final String commonName;
    @Nullable public final String family;
    /** Confidence between 0 and 1. */
    public final double score;
    /** GBIF species key, 0 if unknown. */
    public final long gbifKey;

    public SpeciesSuggestion(String scientificName, @Nullable String commonName,
                             @Nullable String family, double score, long gbifKey) {
        this.scientificName = scientificName;
        this.commonName = commonName;
        this.family = family;
        this.score = score;
        this.gbifKey = gbifKey;
    }
}
