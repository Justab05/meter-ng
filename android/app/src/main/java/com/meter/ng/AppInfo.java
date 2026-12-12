package com.meter.ng;

import android.graphics.drawable.Drawable;

import java.util.Locale;

public final class AppInfo {
    public final String packageName;
    public final String label;
    public final int uid;
    public final boolean system;
    public final Drawable icon;
    public long mobileBytesToday = -1L;
    public long totalBytesSinceBoot = -1L;

    public AppInfo(String packageName, String label, int uid, boolean system, Drawable icon) {
        this.packageName = packageName;
        this.label = label;
        this.uid = uid;
        this.system = system;
        this.icon = icon;
    }

    public String searchKey() {
        return (label + " " + packageName).toLowerCase(Locale.ROOT);
    }
}
