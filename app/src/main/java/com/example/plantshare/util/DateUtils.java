package com.example.plantshare.util;

import java.text.DateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Date formatting shown to the user (French locale) and date-range helpers. */
public final class DateUtils {

    private static final Locale FRENCH = Locale.FRANCE;

    private DateUtils() {
    }

    /** "26 nov. 2026" */
    public static String formatDate(Date date) {
        return DateFormat.getDateInstance(DateFormat.MEDIUM, FRENCH).format(date);
    }

    /**
     * The Material date picker returns UTC midnight. Converts it to 00:00:00.000
     * of the same calendar day in the device time zone.
     */
    public static Date startOfDayFromUtcSelection(long utcMillis) {
        Calendar local = localDayFromUtcSelection(utcMillis);
        return local.getTime();
    }

    /** Same as {@link #startOfDayFromUtcSelection(long)} but at 23:59:59.999. */
    public static Date endOfDayFromUtcSelection(long utcMillis) {
        Calendar local = localDayFromUtcSelection(utcMillis);
        local.set(Calendar.HOUR_OF_DAY, 23);
        local.set(Calendar.MINUTE, 59);
        local.set(Calendar.SECOND, 59);
        local.set(Calendar.MILLISECOND, 999);
        return local.getTime();
    }

    /** Converts a local date back to the UTC midnight expected by the date picker. */
    public static long toUtcSelection(Date localDate) {
        Calendar local = Calendar.getInstance();
        local.setTime(localDate);
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH));
        return utc.getTimeInMillis();
    }

    private static Calendar localDayFromUtcSelection(long utcMillis) {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.setTimeInMillis(utcMillis);
        Calendar local = Calendar.getInstance();
        local.clear();
        local.set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH));
        return local;
    }
}
