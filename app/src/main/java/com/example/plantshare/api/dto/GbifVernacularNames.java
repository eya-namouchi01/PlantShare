package com.example.plantshare.api.dto;

import java.util.List;

/** JSON returned by GBIF GET /v1/species/{key}/vernacularNames. */
public class GbifVernacularNames {

    public List<Item> results;

    public static class Item {
        public String vernacularName;
        /** ISO 639-2 code, e.g. "fra" for French. */
        public String language;
    }
}
