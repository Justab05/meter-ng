package com.meter.ng;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class AppTimeline {
    public final String appLabel;
    public final List<Slice> slices;
    public final long foregroundBytes;
    public final long backgroundBytes;
    public final boolean timelineAvailable;
    public final boolean foregroundAvailable;
    public final int days;
    /** The app total from the tracker summary. The detail buckets can cover less than this. */
    public final long reportedTotalBytes;

    public AppTimeline(String appLabel, List<Slice> slices, long foregroundBytes,
                       long backgroundBytes, boolean timelineAvailable,
                       boolean foregroundAvailable, int days, long reportedTotalBytes) {
        this.appLabel = appLabel;
        this.slices = slices == null ? new ArrayList<>() : slices;
        this.foregroundBytes = foregroundBytes;
        this.backgroundBytes = backgroundBytes;
        this.timelineAvailable = timelineAvailable;
        this.foregroundAvailable = foregroundAvailable;
        this.days = days;
        this.reportedTotalBytes = reportedTotalBytes;
    }

    public long totalBytes() {
        long total = 0L;
        for (Slice slice : slices) total += slice.bytes;
        return total;
    }

    public List<Slice> topSlices(int count) {
        List<Slice> copy = new ArrayList<>(slices);
        copy.sort(Comparator.comparingLong((Slice slice) -> slice.bytes).reversed());
        if (copy.size() > count) return new ArrayList<>(copy.subList(0, count));
        return copy;
    }

    public static final class Slice {
        public final long startMillis;
        public final long endMillis;
        public final long bytes;
        public final long foregroundBytes;
        public final long backgroundBytes;

        public Slice(long startMillis, long endMillis, long bytes,
                     long foregroundBytes, long backgroundBytes) {
            this.startMillis = startMillis;
            this.endMillis = endMillis;
            this.bytes = bytes;
            this.foregroundBytes = foregroundBytes;
            this.backgroundBytes = backgroundBytes;
        }
    }
}
