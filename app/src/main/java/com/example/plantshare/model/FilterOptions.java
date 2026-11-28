package com.example.plantshare.model;

import java.util.List;
import java.util.Map;

/** Values offered in the filter sheet and as suggestions, computed from published photos. */
public class FilterOptions {

    /** Distinct place names, sorted alphabetically. */
    public final List<String> placeNames;

    /** Authors who published at least one photo: uid -> display name. */
    public final Map<String, String> authors;

    public FilterOptions(List<String> placeNames, Map<String, String> authors) {
        this.placeNames = placeNames;
        this.authors = authors;
    }
}
