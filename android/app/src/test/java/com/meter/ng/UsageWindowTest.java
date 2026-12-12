package com.meter.ng;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.TimeZone;

import org.junit.Test;

public class UsageWindowTest {

    private static final long DAY = 86_400_000L;

    private static long utc(int year, int month, int day, int hour, int minute) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, 0);
        return calendar.getTimeInMillis();
    }

    @Test
    public void todayStartsAtLagosMidnight() {
        long now = utc(2026, 12, 12, 6, 35);
        // Lagos is UTC+1, so Lagos midnight is 23:00 UTC the previous day.
        assertEquals(utc(2026, 12, 11, 23, 0), UsageWindow.startOfDay(now, 0));
        long[] window = UsageWindow.forDays(UsageWindow.TODAY, now);
        assertEquals(utc(2026, 12, 11, 23, 0), window[0]);
        assertEquals(now, window[1]);
    }

    @Test
    public void yesterdayIsFullLagosDay() {
        long now = utc(2026, 12, 12, 6, 35);
        long[] window = UsageWindow.forDays(UsageWindow.YESTERDAY, now);
        assertEquals(utc(2026, 12, 10, 23, 0), window[0]);
        assertEquals(utc(2026, 12, 11, 23, 0), window[1]);
        assertEquals(DAY, window[1] - window[0]);
    }

    @Test
    public void multiDayWindowsAnchorToMidnight() {
        long now = utc(2026, 12, 12, 6, 35);
        long[] week = UsageWindow.forDays(7, now);
        assertEquals(utc(2026, 12, 5, 23, 0), week[0]);
        assertEquals(now, week[1]);

        long[] month = UsageWindow.forDays(30, now);
        assertEquals(utc(2026, 11, 12, 23, 0), month[0]);
        assertEquals(now, month[1]);
    }

    @Test
    public void hourBucketsUseLagosHour() {
        // 06:35 UTC is 07:35 Lagos, so the hour starts at 07:00 Lagos == 06:00 UTC.
        assertEquals(utc(2026, 12, 12, 6, 0), UsageWindow.hourStart(utc(2026, 12, 12, 6, 35)));
    }

    @Test
    public void nearUtcMidnightBelongsToNextLagosDay() {
        // 23:30 UTC is 00:30 Lagos the next day; the day must start at 23:00 UTC.
        assertEquals(utc(2026, 12, 11, 23, 0), UsageWindow.startOfDay(utc(2026, 12, 11, 23, 30), 0));
    }

    @Test
    public void deviceTimezoneDoesNotChangeWindows() {
        long now = utc(2026, 12, 12, 6, 35);
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
            assertEquals(utc(2026, 12, 11, 23, 0), UsageWindow.startOfDay(now, 0));
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"));
            assertEquals(utc(2026, 12, 11, 23, 0), UsageWindow.startOfDay(now, 0));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void atStartOfDayBuildsLagosMidnight() {
        assertEquals(utc(2026, 12, 9, 23, 0), UsageWindow.atStartOfDay(2026, 12, 10));
    }

    @Test
    public void daysInWindowCountsCalendarDays() {
        long start = UsageWindow.atStartOfDay(2026, 12, 1);
        long end = UsageWindow.nextDay(UsageWindow.atStartOfDay(2026, 12, 10));
        assertEquals(10, UsageWindow.daysInWindow(start, end));
    }

    @Test
    public void futureDetection() {
        long now = utc(2026, 12, 12, 6, 35);
        assertTrue(UsageWindow.isFuture(UsageWindow.atStartOfDay(2026, 12, 13), now));
        assertFalse(UsageWindow.isFuture(UsageWindow.atStartOfDay(2026, 12, 12), now));
    }
}
