package com.example.plantshare.api.dto;

import java.util.List;

/** JSON returned by Pl@ntNet POST /v2/identify/{project} (only the fields used by the app). */
public class PlantNetResponse {

    public List<Result> results;

    public static class Result {
        public double score;
        public Species species;
        public ExternalId gbif;
    }

    public static class Species {
        public String scientificNameWithoutAuthor;
        public String scientificName;
        public Taxon genus;
        public Taxon family;
        public List<String> commonNames;
    }

    public static class Taxon {
        public String scientificNameWithoutAuthor;
        public String scientificName;
    }

    public static class ExternalId {
        public String id;
    }
}
