package com.meter.ng;

import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class PurchaseReportWriterTest {
    private static final long HOUR = 3_600_000L;
    private static final long MB = 1024L * 1024L;

    @Test
    public void reportMentionsPriceBundleAppsAndVerdict() {
        long day = UsageWindow.atStartOfDay(2026, 12, 10);
        SmsDataEvent bought = new SmsDataEvent(day + 9 * HOUR, "Airtel", "Airtel",
                "You have bought a data bundle of N1,234", 0, 1234, SmsClassifier.Kind.PURCHASE);
        SmsDataEvent after = new SmsDataEvent(day + 26 * HOUR, "Airtel", "Airtel",
                "Your data balances: 2.5GB", 1536, 0, SmsClassifier.Kind.BALANCE);
        PurchaseInvestigator.Plan plan = PurchaseInvestigator.plan(
                Arrays.asList(bought, after), "Airtel", 1234, 4096, day, true, day + 1000);

        List<DataUsageEntry> entries = new ArrayList<>();
        entries.add(new DataUsageEntry("Chat app", "com.example.chat", "App", 101, 2L * 1024 * MB, false, null));
        entries.add(new DataUsageEntry("Browser", "com.example.browser", "App", 102, 1024 * MB, false, null));
        long total = 3L * 1024 * MB;
        DataReport window = new DataReport(plan.startMillis, plan.endMillis, 1, total, total,
                0L, 0L, 0L, entries, new ArrayList<>(), true, true, new ArrayList<>());

        String text = PurchaseReportWriter.build(plan, window);
        assertTrue(text.contains("N1,234"));
        assertTrue(text.contains("Chat app"));
        assertTrue(text.contains("Browser"));
        assertTrue(text.contains("Does it add up?"));
        assertTrue(text.toLowerCase().contains("cannot prove carrier overbilling"));
    }

    @Test
    public void futureReportSaysNoDataUsed() {
        long now = System.currentTimeMillis();
        long start = now + 10L * 86_400_000L;
        DataReport report = new DataReport(start, start + 86_400_000L, 1, 0L, 0L, 0L, 0L, 0L,
                new ArrayList<>(), new ArrayList<>(), true, true, new ArrayList<>());
        String text = ReportWriter.build(report, 0L);
        assertTrue(text.contains("No data has been used during this period"));
    }
}
