package com.meter.ng;

/** One Lagos day inside a tracker window: the device total and the single busiest app. */
public final class DailyShare {
    public final long dayStartMillis;
    public final long dayEndMillis;
    public final long deviceTotalBytes;
    public final String topLabel;
    public final long topBytes;

    public DailyShare(long dayStartMillis, long dayEndMillis, long deviceTotalBytes,
                      String topLabel, long topBytes) {
        this.dayStartMillis = dayStartMillis;
        this.dayEndMillis = dayEndMillis;
        this.deviceTotalBytes = deviceTotalBytes;
        this.topLabel = topLabel;
        this.topBytes = topBytes;
    }

    public boolean hasData() {
        return deviceTotalBytes > 0 && topBytes > 0 && topLabel != null;
    }

    public int topPercent() {
        if (deviceTotalBytes <= 0) return 0;
        return Math.round(topBytes * 100f / deviceTotalBytes);
    }
}
