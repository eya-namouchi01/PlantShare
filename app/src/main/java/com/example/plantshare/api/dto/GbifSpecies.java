package com.example.plantshare.api.dto;

/** JSON returned by GBIF GET /v1/species/{key} (only the fields used by the app). */
public class GbifSpecies {
    public long key;
    public String scientificName;
    public String canonicalName;
    public String vernacularName;
    public String kingdom;
    public String order;
    public String family;
    public String genus;
}
