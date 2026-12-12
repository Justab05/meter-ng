package com.meter.ng;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Lagos-time day windows. The tracker must not inherit the device timezone: a phone set to
 * another zone would otherwise start "today" at 11pm or 1am instead of Lagos midnight.
 */
public final class UsageWindow {
    public static final int YESTERDAY = 0;
    public static final int TODAY = 1;
    public static final TimeZone LAGOS = TimeZone.getTimeZone("Africa/Lagos");

    private static final long HOUR_MILLIS = 3_600_000L;

    private UsageWindow() {
    }

    public static long startOfDay(long millis, int daysAgo) {
        Calendar calendar = Calendar.getInstance(LAGOS);
        calendar.setTimeInMillis(millis);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        if (daysAgo != 0) calendar.add(Calendar.DAY_OF_MONTH, -daysAgo);
        return calendar.getTimeInMillis();
    }

    /** Returns {startMillis, endMillis} anchored to Lagos midnight. */
    public static long[] forDays(int days, long now) {
        long startToday = startOfDay(now, 0);
        if (days == YESTERDAY) {
            return new long[]{startOfDay(now, 1), startToday};
        }
        if (days <= TODAY) {
            return new long[]{startToday, now};
        }
        return new long[]{startOfDay(now, days - 1), now};
    }

    /** Start of the Lagos local hour that contains {@code millis}, returned in UTC millis. */
    public static long hourStart(long millis) {
        int offset = LAGOS.getOffset(millis);
        long shifted = millis + offset;
        return shifted - (shifted % HOUR_MILLIS) - offset;
    }

    /** Lagos midnight for a calendar date (month is 1-based). */
    public static long atStartOfDay(int year, int month, int day) {
        Calendar calendar = Calendar.getInstance(LAGOS);
        calendar.clear();
        calendar.set(year, month - 1, day, 0, 0, 0);
        return calendar.getTimeInMillis();
    }

    /** Exclusive end of the Lagos day that starts at {@code dayStartMillis}. */
    public static long nextDay(long dayStartMillis) {
        return startOfDay(dayStartMillis, -1);
    }

    /** Number of Lagos calendar days touched by the window, at least 1. */
    public static int daysInWindow(long start, long end) {
        if (end <= start) return 1;
        long cursor = end - 1;
        int days = 0;
        while (cursor >= start && days < 400) {
            days++;
            cursor = startOfDay(cursor, 1);
        }
        return Math.max(1, days);
    }

    public static boolean isFuture(long startMillis, long now) {
        return startMillis > now;
    }

    /** {year, month (1-based), day} in Lagos time. */
    public static int[] lagosDate(long millis) {
        Calendar calendar = Calendar.getInstance(LAGOS);
        calendar.setTimeInMillis(millis);
        return new int[]{calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH)};
    }
}
