package com.meter.ng;

import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class DataUsageRepository {
    private static final int UID_ALL = -1;
    private static final int UID_REMOVED = -4;
    private static final int UID_TETHERING = -5;
    private static final int DAILY_SHARE_LIMIT = 31;

    private DataUsageRepository() {
    }

    public static DataReport collect(Context context, int days) {
        long now = System.currentTimeMillis();
        long[] window = UsageWindow.forDays(days, now);
        int reportDays = days == UsageWindow.YESTERDAY ? 1 : days;
        return collectRangeInternal(context, window[0], window[1], reportDays);
    }

    /** Collect a report for an arbitrary window, used by the custom date picker. */
    public static DataReport collectRange(Context context, long start, long end) {
        return collectRangeInternal(context, start, end, UsageWindow.daysInWindow(start, end));
    }

    private static DataReport collectRangeInternal(Context context, long start, long end, int reportDays) {
        boolean usageGranted = UsageReader.hasUsageAccess(context);
        boolean smsGranted = SmsReader.hasSmsPermission(context);
        List<SmsDataEvent> smsEvents = SmsReader.readDataMessages(context, 90);

        if (!usageGranted) {
            return new DataReport(start, end, reportDays, 0L, 0L, 0L, 0L, 0L,
                    new ArrayList<>(), smsEvents, false, smsGranted, new ArrayList<>());
        }

        NetworkStatsManager manager = (NetworkStatsManager) context.getSystemService(Context.NETWORK_STATS_SERVICE);
        long deviceTotal = 0L;
        Map<Integer, Long> byUid = new HashMap<>();
        if (manager != null) {
            try {
                NetworkStats.Bucket device = manager.querySummaryForDevice(
                        ConnectivityManager.TYPE_MOBILE, null, start, end);
                deviceTotal = device.getRxBytes() + device.getTxBytes();
            } catch (Exception ignored) {
                // Fall back to the sum of UID buckets.
            }
            try {
                NetworkStats stats = manager.querySummary(
                        ConnectivityManager.TYPE_MOBILE, null, start, end);
                NetworkStats.Bucket bucket = new NetworkStats.Bucket();
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket);
                    long bytes = bucket.getRxBytes() + bucket.getTxBytes();
                    if (bytes > 0) byUid.merge(bucket.getUid(), bytes, Long::sum);
                }
                stats.close();
            } catch (Exception ignored) {
                // Some OEMs restrict NetworkStatsManager even with usage access.
            }
        }

        PackageManager pm = context.getPackageManager();
        List<DataUsageEntry> entries = new ArrayList<>();
        long attributed = 0L;
        long hotspot = 0L;
        long otherNegative = 0L;

        for (Map.Entry<Integer, Long> item : byUid.entrySet()) {
            int uid = item.getKey();
            long bytes = item.getValue();
            if (bytes <= 0 || uid == UID_ALL) continue;

            if (uid == UID_TETHERING) {
                hotspot += bytes;
                entries.add(new DataUsageEntry("Hotspot / tethering", "hotspot",
                        "Hotspot", uid, bytes, false, null));
                continue;
            }
            if (uid == UID_REMOVED) {
                otherNegative += bytes;
                entries.add(new DataUsageEntry("Removed app", "removed",
                        "Removed", uid, bytes, false, null));
                continue;
            }
            if (uid < 0) {
                otherNegative += bytes;
                entries.add(new DataUsageEntry("System bucket " + uid, "uid:" + uid,
                        "System", uid, bytes, true, null));
                continue;
            }

            attributed += bytes;
            String[] packages = null;
            try {
                packages = pm.getPackagesForUid(uid);
            } catch (Exception ignored) {
                // Fall through to a UID label.
            }
            if (packages != null && packages.length > 0) {
                String firstPackage = packages[0];
                try {
                    ApplicationInfo info = pm.getApplicationInfo(firstPackage, 0);
                    String label = pm.getApplicationLabel(info).toString();
                    if (packages.length > 1) label += " (+" + (packages.length - 1) + " shared)";
                    boolean system = (info.flags
                            & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                            || uid < 10000;
                    Drawable icon = null;
                    try {
                        icon = info.loadIcon(pm);
                    } catch (RuntimeException ignored) {
                        // Broken OEM icon.
                    }
                    entries.add(new DataUsageEntry(label, firstPackage,
                            system ? "System" : "App", uid, bytes, system, icon));
                } catch (PackageManager.NameNotFoundException ignored) {
                    entries.add(new DataUsageEntry(firstPackage, firstPackage,
                            uid < 10000 ? "System" : "App", uid, bytes, uid < 10000, null));
                }
            } else {
                boolean system = uid < 10000;
                String label = uid == 0 ? "Android system" : "System service (UID " + uid + ")";
                entries.add(new DataUsageEntry(label, "uid:" + uid,
                        system ? "System" : "App", uid, bytes, system, null));
            }
        }

        long accounted = attributed + hotspot + otherNegative;
        if (deviceTotal < accounted) deviceTotal = accounted;
        long unattributed = Math.max(0L, deviceTotal - accounted);
        if (unattributed > 0) {
            entries.add(new DataUsageEntry(
                    "Unattributed / carrier or system overhead",
                    "unattributed", "Unattributed", -100, unattributed, false, null));
        }

        long systemBytes = 0L;
        for (DataUsageEntry entry : entries) {
            if (entry.system) systemBytes += entry.bytes;
        }
        entries.sort((left, right) -> Long.compare(right.bytes, left.bytes));

        List<DailyShare> dailyShares = manager == null
                ? new ArrayList<>()
                : dailyShares(manager, pm, start, end);

        return new DataReport(start, end, reportDays, deviceTotal, attributed, systemBytes,
                hotspot, unattributed, entries, smsEvents, true, smsGranted, dailyShares);
    }

    public static AppTimeline appTimeline(Context context, DataUsageEntry entry, int days) {
        long now = System.currentTimeMillis();
        long[] window = UsageWindow.forDays(days, now);
        return appTimelineRange(context, entry, window[0], window[1], days);
    }

    public static AppTimeline appTimelineRange(Context context, DataUsageEntry entry,
                                               long start, long end, int days) {
        if (entry == null || entry.uid < 0) {
            return new AppTimeline(entry == null ? "This app" : entry.label,
                    new ArrayList<>(), 0L, 0L, false, false, days, 0L);
        }
        NetworkStatsManager manager = (NetworkStatsManager) context.getSystemService(Context.NETWORK_STATS_SERVICE);
        if (manager == null) {
            return new AppTimeline(entry.label, new ArrayList<>(), 0L, 0L, false, false, days, entry.bytes);
        }

        List<RawBucket> rawBuckets = new ArrayList<>();
        try {
            NetworkStats stats = manager.queryDetailsForUid(
                    ConnectivityManager.TYPE_MOBILE, null, start, end, entry.uid);
            NetworkStats.Bucket bucket = new NetworkStats.Bucket();
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket);
                long bytes = bucket.getRxBytes() + bucket.getTxBytes();
                long bucketStart = bucket.getStartTimeStamp();
                long bucketEnd = bucket.getEndTimeStamp();
                if (bytes > 0 && bucketStart > 0 && bucketEnd > bucketStart) {
                    rawBuckets.add(new RawBucket(bucketStart, bucketEnd, bytes));
                }
            }
            stats.close();
        } catch (Exception error) {
            return new AppTimeline(entry.label, new ArrayList<>(), 0L, 0L, false, false, days, entry.bytes);
        }

        if (rawBuckets.isEmpty()) {
            return new AppTimeline(entry.label, new ArrayList<>(), 0L, 0L,
                    true, UsageReader.hasUsageAccess(context), days, entry.bytes);
        }

        List<long[]> foregroundIntervals = new ArrayList<>();
        boolean foregroundAvailable = false;
        if (UsageReader.hasUsageAccess(context)
                && entry.packageName != null
                && !entry.packageName.startsWith("uid:")) {
            foregroundAvailable = true;
            UsageStatsManager usageManager = (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usageManager != null) {
                try {
                    UsageEvents events = usageManager.queryEvents(start, end);
                    UsageEvents.Event event = new UsageEvents.Event();
                    long openedAt = -1L;
                    while (events != null && events.hasNextEvent()) {
                        events.getNextEvent(event);
                        if (!entry.packageName.equals(event.getPackageName())) continue;
                        long stamp = event.getTimeStamp();
                        int type = event.getEventType();
                        if (type == UsageEvents.Event.ACTIVITY_RESUMED
                                || type == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                            if (openedAt >= 0) foregroundIntervals.add(new long[]{openedAt, stamp});
                            openedAt = stamp;
                        } else if (type == UsageEvents.Event.ACTIVITY_PAUSED
                                || type == UsageEvents.Event.MOVE_TO_BACKGROUND) {
                            if (openedAt >= 0) {
                                foregroundIntervals.add(new long[]{openedAt, stamp});
                                openedAt = -1L;
                            }
                        }
                    }
                    if (openedAt >= 0) foregroundIntervals.add(new long[]{openedAt, end});
                } catch (Exception ignored) {
                    foregroundAvailable = false;
                    foregroundIntervals.clear();
                }
            }
        }

        Map<Long, long[]> byHour = new HashMap<>();
        for (RawBucket raw : rawBuckets) {
            long overlap = 0L;
            for (long[] interval : foregroundIntervals) {
                overlap += Math.max(0L, Math.min(raw.endMillis, interval[1])
                        - Math.max(raw.startMillis, interval[0]));
            }
            double ratio = foregroundIntervals.isEmpty()
                    ? 0d
                    : Math.min(1d, overlap / (double) Math.max(1L, raw.endMillis - raw.startMillis));
            long foreground = Math.round(raw.bytes * ratio);
            long background = raw.bytes - foreground;
            long hour = UsageWindow.hourStart(raw.startMillis);
            long[] aggregate = byHour.get(hour);
            if (aggregate == null) {
                aggregate = new long[]{0L, 0L, 0L};
                byHour.put(hour, aggregate);
            }
            aggregate[0] += raw.bytes;
            aggregate[1] += foreground;
            aggregate[2] += background;
        }

        List<AppTimeline.Slice> slices = new ArrayList<>();
        long foregroundTotal = 0L;
        long backgroundTotal = 0L;
        for (Map.Entry<Long, long[]> item : byHour.entrySet()) {
            long[] value = item.getValue();
            slices.add(new AppTimeline.Slice(item.getKey(), item.getKey() + 3_600_000L,
                    value[0], value[1], value[2]));
            foregroundTotal += value[1];
            backgroundTotal += value[2];
        }
        slices.sort((left, right) -> Long.compare(left.startMillis, right.startMillis));
        return new AppTimeline(entry.label, slices, foregroundTotal, backgroundTotal,
                true, foregroundAvailable, days, entry.bytes);
    }

    /**
     * Per-Lagos-day device total and busiest app, newest day first, capped so a 90-day window
     * does not fire hundreds of queries. Days are cut on Lagos midnight so the shares line up
     * with the window boundaries above.
     */
    private static List<DailyShare> dailyShares(NetworkStatsManager manager, PackageManager pm,
                                                long start, long end) {
        List<DailyShare> shares = new ArrayList<>();
        long dayEnd = end;
        int guard = 0;
        while (dayEnd > start && guard < DAILY_SHARE_LIMIT) {
            guard++;
            long dayStart = UsageWindow.startOfDay(dayEnd - 1, 0);
            if (dayStart < start) dayStart = start;

            long deviceTotal = 0L;
            try {
                NetworkStats.Bucket device = manager.querySummaryForDevice(
                        ConnectivityManager.TYPE_MOBILE, null, dayStart, dayEnd);
                deviceTotal = device.getRxBytes() + device.getTxBytes();
            } catch (Exception ignored) {
                // Leave zero and fall back to the UID sum.
            }

            Map<Integer, Long> byUid = new HashMap<>();
            long accounted = 0L;
            try {
                NetworkStats stats = manager.querySummary(
                        ConnectivityManager.TYPE_MOBILE, null, dayStart, dayEnd);
                NetworkStats.Bucket bucket = new NetworkStats.Bucket();
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket);
                    long bytes = bucket.getRxBytes() + bucket.getTxBytes();
                    if (bytes <= 0) continue;
                    int uid = bucket.getUid();
                    if (uid >= 0) {
                        byUid.merge(uid, bytes, Long::sum);
                        accounted += bytes;
                    } else if (uid == UID_TETHERING) {
                        accounted += bytes;
                    }
                }
                stats.close();
            } catch (Exception ignored) {
                // Some OEMs restrict NetworkStatsManager even with usage access.
            }

            long denominator = Math.max(deviceTotal, accounted);
            int topUid = -1;
            long topBytes = 0L;
            for (Map.Entry<Integer, Long> item : byUid.entrySet()) {
                if (item.getValue() > topBytes) {
                    topBytes = item.getValue();
                    topUid = item.getKey();
                }
            }
            String topLabel = topUid >= 0 && topBytes > 0 ? labelForUid(pm, topUid) : null;
            shares.add(0, new DailyShare(dayStart, dayEnd, denominator, topLabel, topBytes));
            dayEnd = dayStart;
        }
        return shares;
    }

    private static String labelForUid(PackageManager pm, int uid) {
        try {
            String[] packages = pm.getPackagesForUid(uid);
            if (packages != null && packages.length > 0) {
                ApplicationInfo info = pm.getApplicationInfo(packages[0], 0);
                return pm.getApplicationLabel(info).toString();
            }
        } catch (Exception ignored) {
            // Fall through to a UID label.
        }
        return uid == 0 ? "Android system" : "System service (UID " + uid + ")";
    }

    private static final class RawBucket {
        final long startMillis;
        final long endMillis;
        final long bytes;

        RawBucket(long startMillis, long endMillis, long bytes) {
            this.startMillis = startMillis;
            this.endMillis = endMillis;
            this.bytes = bytes;
        }
    }
}
