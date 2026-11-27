package com.example.plantshare.util;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/** Date formatting shown to the user (French locale). */
public final class DateUtils {

    private static final Locale FRENCH = Locale.FRANCE;

    private DateUtils() {
    }

    /** "26 nov. 2026" */
    public static String formatDate(Date date) {
        return DateFormat.getDateInstance(DateFormat.MEDIUM, FRENCH).format(date);
    }
}
