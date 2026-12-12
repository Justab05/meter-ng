package com.meter.ng;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class AppInventory {
    private AppInventory() {
    }

    public static List<AppInfo> scan(Context context) {
        PackageManager pm = context.getPackageManager();
        String self = context.getPackageName();
        List<AppInfo> apps = new ArrayList<>();
        for (PackageInfo packageInfo : pm.getInstalledPackages(0)) {
            ApplicationInfo applicationInfo = packageInfo.applicationInfo;
            if (applicationInfo == null || self.equals(packageInfo.packageName)) {
                continue;
            }
            CharSequence label = pm.getApplicationLabel(applicationInfo);
            Drawable icon = null;
            try {
                icon = applicationInfo.loadIcon(pm);
            } catch (RuntimeException ignored) {
                // Some OEM packages expose broken icon resources.
            }
            boolean system = (applicationInfo.flags
                    & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
            apps.add(new AppInfo(
                    packageInfo.packageName,
                    label == null ? packageInfo.packageName : label.toString(),
                    applicationInfo.uid,
                    system,
                    icon
            ));
        }
        apps.sort(Comparator.comparing(app -> app.label.toLowerCase(Locale.ROOT)));
        return apps;
    }
}
