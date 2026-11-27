package com.example.plantshare.util;

import java.util.Locale;

/** Small helpers for coordinates. */
public final class LocationUtils {

    private LocationUtils() {
    }

    /**
     * Rounds a coordinate to 3 decimals (about 100 m), used when the author
     * chooses an approximate location.
     */
    public static double roundForPrivacy(double coordinate) {
        return Math.round(coordinate * 1000d) / 1000d;
    }

    /** "43.63160, 3.86400" */
    public static String format(double latitude, double longitude) {
        return String.format(Locale.US, "%.5f, %.5f", latitude, longitude);
    }
}
