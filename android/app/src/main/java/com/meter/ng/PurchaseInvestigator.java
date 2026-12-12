package com.meter.ng;

import java.util.ArrayList;
import java.util.List;

/**
 * Plans a purchase investigation: which purchase SMS to anchor on, the time window to query,
 * and which balance messages to compare against. Pure logic so it can be unit tested.
 */
public final class PurchaseInvestigator {
    private static final long DAY = 86_400_000L;
    private static final long TWELVE_HOURS = 12L * 3_600_000L;

    private PurchaseInvestigator() {
    }

    public static final class Plan {
        public final SmsDataEvent purchase;
        public final long targetDayStart;
        public final long startMillis;
        public final long endMillis;
        public final String carrier;
        public final long amountNaira;
        public final long claimedMB;
        public final boolean nextMorning;
        public final List<SmsDataEvent> balancesAfter;

        Plan(SmsDataEvent purchase, long targetDayStart, long startMillis, long endMillis,
             String carrier, long amountNaira, long claimedMB, boolean nextMorning,
             List<SmsDataEvent> balancesAfter) {
            this.purchase = purchase;
            this.targetDayStart = targetDayStart;
            this.startMillis = startMillis;
            this.endMillis = endMillis;
            this.carrier = carrier;
            this.amountNaira = amountNaira;
            this.claimedMB = claimedMB;
            this.nextMorning = nextMorning;
            this.balancesAfter = balancesAfter;
        }
    }

    public static Plan plan(List<SmsDataEvent> events, String carrier, long amountNaira,
                            long claimedMB, long targetDayStart, boolean nextMorning, long now) {
        List<SmsDataEvent> purchases = new ArrayList<>();
        if (events != null) {
            for (SmsDataEvent event : events) {
                if (event != null && event.isPurchase()) purchases.add(event);
            }
        }

        SmsDataEvent purchase = choose(purchases, carrier, amountNaira, targetDayStart, true);
        if (purchase == null) {
            // Relax the amount match: the SMS may not state the price the user typed.
            purchase = choose(purchases, carrier, 0L, targetDayStart, false);
        }

        long dayStart;
        if (targetDayStart > 0) {
            dayStart = targetDayStart;
        } else if (purchase != null) {
            dayStart = UsageWindow.startOfDay(purchase.dateMillis, 0);
        } else {
            dayStart = UsageWindow.startOfDay(now, 0);
        }

        long start;
        if (purchase != null && purchase.dateMillis > dayStart && purchase.dateMillis < dayStart + DAY) {
            start = purchase.dateMillis;
        } else {
            start = dayStart;
        }
        long end = UsageWindow.nextDay(dayStart) + TWELVE_HOURS;
        if (end <= start) end = start + DAY;

        List<SmsDataEvent> balances = new ArrayList<>();
        if (events != null) {
            for (SmsDataEvent event : events) {
                if (event == null || !event.isBalance()) continue;
                if (carrier != null && !carrier.equalsIgnoreCase(event.carrier)) continue;
                if (purchase != null && event.dateMillis <= purchase.dateMillis) continue;
                if (event.dateMillis < start || event.dateMillis > end + 3 * DAY) continue;
                balances.add(event);
            }
            balances.sort((left, right) -> Long.compare(left.dateMillis, right.dateMillis));
        }

        return new Plan(purchase, targetDayStart, start, end, carrier, amountNaira,
                claimedMB, nextMorning, balances);
    }

    private static SmsDataEvent choose(List<SmsDataEvent> purchases, String carrier,
                                       long amountNaira, long targetDayStart, boolean strictAmount) {
        SmsDataEvent best = null;
        long bestDistance = Long.MAX_VALUE;
        for (SmsDataEvent event : purchases) {
            if (carrier != null && !carrier.equalsIgnoreCase(event.carrier)) continue;
            if (strictAmount && amountNaira > 0 && !amountMatches(event.amountNaira, amountNaira)) continue;
            if (targetDayStart > 0) {
                long day = UsageWindow.startOfDay(event.dateMillis, 0);
                if (Math.abs(day - targetDayStart) > DAY) continue;
            }
            long distance = targetDayStart > 0
                    ? Math.abs(event.dateMillis - targetDayStart)
                    : -event.dateMillis; // latest when no target day
            if (distance < bestDistance) {
                bestDistance = distance;
                best = event;
            }
        }
        return best;
    }

    private static boolean amountMatches(long smsNaira, long wantedNaira) {
        if (smsNaira <= 0) return false;
        long tolerance = Math.max(50L, wantedNaira / 100L);
        return Math.abs(smsNaira - wantedNaira) <= tolerance;
    }
}
