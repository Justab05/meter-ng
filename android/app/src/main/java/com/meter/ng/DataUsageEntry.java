package com.meter.ng;

import android.graphics.drawable.Drawable;

public final class DataUsageEntry {
    public final String label;
    public final String packageName;
    public final String category;
    public final int uid;
    public final long bytes;
    public final boolean system;
    public final Drawable icon;

    public DataUsageEntry(String label, String packageName, String category, int uid,
                          long bytes, boolean system, Drawable icon) {
        this.label = label;
        this.packageName = packageName;
        this.category = category;
        this.uid = uid;
        this.bytes = bytes;
        this.system = system;
        this.icon = icon;
    }

    public boolean isHotspot() {
        return "Hotspot".equals(category);
    }

    public boolean isUnattributed() {
        return "Unattributed".equals(category);
    }

    public boolean isRemoved() {
        return "Removed".equals(category);
    }
}
