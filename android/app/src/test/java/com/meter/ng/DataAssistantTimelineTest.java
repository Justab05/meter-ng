package com.meter.ng;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class DataAssistantTimelineTest {
    private static final long MB = 1024L * 1024L;
    private static final long HOUR = 3_600_000L;

    @Test
    public void appAnswerUsesTrackerTotalAndSkipsUnreliableBreakdown() {
        long day = UsageWindow.atStartOfDay(2026, 12, 12);
        List<AppTimeline.Slice> slices = new ArrayList<>();
        slices.add(new AppTimeline.Slice(day + 7 * HOUR, day + 8 * HOUR, 268 * MB, 40 * MB, 228 * MB));
        slices.add(new AppTimeline.Slice(day + 9 * HOUR, day + 10 * HOUR, 77 * MB, 12 * MB, 65 * MB));
        AppTimeline timeline = new AppTimeline("MovieBox", slices, 54 * MB, 305 * MB,
                true, true, 1, 609 * MB);

        String text = DataAssistant.timelineAnswer(timeline);

        assertTrue(text.contains("609"));
        assertTrue(text.contains("MovieBox"));
        assertTrue(text.contains("not going to show spike windows"));
        assertFalse(text.contains("biggest detailed windows"));
        assertFalse(text.toLowerCase().contains("heavy background use"));
        assertFalse(text.contains("was in the background"));
    }

    @Test
    public void appAnswerStillReportsTotalWithoutSlices() {
        long reported = Math.round(164.6 * MB);
        AppTimeline timeline = new AppTimeline("WhatsApp", new ArrayList<>(), 0L, 0L,
                true, false, 1, reported);
        String text = DataAssistant.timelineAnswer(timeline);
        assertTrue(text.contains("WhatsApp"));
        assertTrue(text.contains("164.6"));
        assertFalse(text.contains("biggest detailed windows"));
    }
}
