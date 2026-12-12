package com.meter.ng;

import java.util.ArrayList;
import java.util.List;

public final class DataReport {
    public final long startMillis;
    public final long endMillis;
    public final int days;
    public final long deviceTotalBytes;
    public final long attributedBytes;
    public final long systemBytes;
    public final long hotspotBytes;
    public final long unattributedBytes;
    public final List<DataUsageEntry> entries;
    public final List<SmsDataEvent> smsEvents;
    public final boolean usageGranted;
    public final boolean smsGranted;
    public final List<DailyShare> dailyShares;

    public DataReport(long startMillis, long endMillis, int days, long deviceTotalBytes,
                      long attributedBytes, long systemBytes, long hotspotBytes,
                      long unattributedBytes, List<DataUsageEntry> entries,
                      List<SmsDataEvent> smsEvents, boolean usageGranted, boolean smsGranted,
                      List<DailyShare> dailyShares) {
        this.startMillis = startMillis;
        this.endMillis = endMillis;
        this.days = days;
        this.deviceTotalBytes = deviceTotalBytes;
        this.attributedBytes = attributedBytes;
        this.systemBytes = systemBytes;
        this.hotspotBytes = hotspotBytes;
        this.unattributedBytes = unattributedBytes;
        this.entries = entries == null ? new ArrayList<>() : entries;
        this.smsEvents = smsEvents == null ? new ArrayList<>() : smsEvents;
        this.usageGranted = usageGranted;
        this.smsGranted = smsGranted;
        this.dailyShares = dailyShares == null ? new ArrayList<>() : dailyShares;
    }

    public DataUsageEntry topApp() {
        for (DataUsageEntry entry : entries) {
            if (entry.uid >= 0 && entry.bytes > 0) return entry;
        }
        return null;
    }
}
