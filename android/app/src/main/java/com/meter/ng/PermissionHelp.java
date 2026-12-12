package com.meter.ng;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

/** OEM-safe permission help, including Android 13+ "Restricted settings" on sideloaded apps. */
public final class PermissionHelp {
    private PermissionHelp() {
    }

    public static void showUsageAccessHelp(Activity activity) {
        new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Enable Usage access")
                .setMessage("Android 13 and newer can block Usage access for a sideloaded app. "
                        + "The toggle shows \"Controlled by Restricted Setting\" and stays grey.\n\n"
                        + "1. Tap \"Open app info\" below.\n"
                        + "2. Tap the three-dot menu (top right).\n"
                        + "3. Tap \"Allow restricted settings\" and confirm with your PIN, pattern, or fingerprint.\n"
                        + "4. Go back to Settings > Apps > Special app access > Usage access > Meter NG, "
                        + "then turn on \"Permit usage access\".\n\n"
                        + "On Tecno/HiOS you may also see \"Risks May Exist\". Tap \"More\" and allow or ignore "
                        + "the warning, or allow Meter NG in Phone Master / App security.\n\n"
                        + "If \"Allow restricted settings\" is missing, uninstall and reinstall Meter NG, "
                        + "open it once, then check the three-dot menu again.")
                .setPositiveButton("Open app info", (dialog, which) -> openAppInfo(activity))
                .setNeutralButton("Usage access", (dialog, which) -> openUsageSettings(activity))
                .setNegativeButton("Close", null)
                .show();
    }

    public static void openAppInfo(Activity activity) {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + activity.getPackageName()));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            activity.startActivity(intent);
        } catch (Exception error) {
            activity.startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    public static void openUsageSettings(Activity activity) {
        try {
            activity.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        } catch (Exception error) {
            openAppInfo(activity);
        }
    }
}
