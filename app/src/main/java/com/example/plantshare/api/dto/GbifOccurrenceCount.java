package com.example.plantshare.api.dto;

/** JSON returned by GBIF GET /v1/occurrence/search with limit=0: only the total count is read. */
public class GbifOccurrenceCount {
    public long count;
}
