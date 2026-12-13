package com.meter.ng;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

@SuppressLint("SetTextI18n")
/** First-run phone-brand picker and brand-aware "permission blocked" guides. */
public final class BrandGuide {
    public static final String PERMISSION_USAGE = "usage";
    public static final String PERMISSION_SMS = "sms";
    public static final String PERMISSION_VPN = "vpn";
    public static final String PERMISSION_NOTIFICATIONS = "notifications";

    private static final String PREFS = "meter_brand";
    private static final String KEY_BRAND = "phone_brand";
    private static final String KEY_ATTEMPTS = "attempts_";

    private static final String[] BRANDS = {
            "Tecno", "Infinix", "itel", "Samsung",
            "Xiaomi / Redmi / POCO", "Oppo / Realme / OnePlus",
            "vivo / iQOO", "Huawei / Honor", "Google / Pixel", "Other"
    };

    private BrandGuide() {
    }

    public static String brand(Context context) {
        return prefs(context).getString(KEY_BRAND, null);
    }

    public static String brandLabel(Context context) {
        String value = brand(context);
        return value == null ? "Other" : value;
    }

    public static void setBrand(Context context, String value) {
        prefs(context).edit().putString(KEY_BRAND, value).apply();
    }

    public static void showBrandPicker(Activity activity, Runnable onDone) {
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(activity, 20), dp(activity, 4), dp(activity, 20), dp(activity, 8));

        TextView intro = new TextView(activity);
        intro.setText("Choose your phone brand. This lets Meter NG show the right fix if your phone blocks a permission.");
        intro.setTextColor(0xFF8D978F);
        intro.setTextSize(12);
        content.addView(intro, margins(activity, 0, 0, 0, 8));

        final AlertDialog[] dialogRef = new AlertDialog[1];
        for (String brand : BRANDS) {
            Button button = brandButton(activity, brand);
            button.setOnClickListener(v -> {
                setBrand(activity, brand);
                if (dialogRef[0] != null) dialogRef[0].dismiss();
                if (onDone != null) onDone.run();
            });
            content.addView(button, margins(activity, 0, 4, 0, 4));
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content);
        AlertDialog dialog = new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Choose your phone brand")
                .setView(scroll)
                .setNegativeButton("Skip", (d, w) -> {
                    setBrand(activity, "Other");
                    if (onDone != null) onDone.run();
                })
                .setCancelable(false)
                .create();
        dialogRef[0] = dialog;
        dialog.show();
    }

    public static void showGuide(Activity activity, String permission, Runnable retry) {
        String brand = brandLabel(activity);
        int attempts = bumpAttempt(activity, permission);
        String title = "Fix " + label(permission) + " (" + brand + ")";
        String message = stepsFor(brand, permission);
        if (attempts >= 3) {
            message += "\n\nStill stuck after 3 tries? Message me on WhatsApp and I will walk you through it.";
        }

        TextView body = new TextView(activity);
        body.setText(message);
        body.setTextColor(0xFFF3F1E8);
        body.setTextSize(13);
        body.setLineSpacing(dp(activity, 2), 1f);
        body.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), dp(activity, 8));
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(body);

        AlertDialog.Builder builder = new AlertDialog.Builder(activity,
                android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title)
                .setView(scroll)
                .setNegativeButton("Close", null);
        if (attempts >= 3) {
            builder.setPositiveButton("WhatsApp", (d, w) -> ContactLinks.openWhatsApp(activity));
        } else {
            builder.setPositiveButton(primaryLabel(permission),
                    (d, w) -> primaryAction(activity, permission));
        }
        builder.setNeutralButton("Try again", (d, w) -> {
            if (retry != null) retry.run();
            else primaryAction(activity, permission);
        });
        builder.show();
    }

    private static String primaryLabel(String permission) {
        if (PERMISSION_VPN.equals(permission)) return "VPN settings";
        if (PERMISSION_NOTIFICATIONS.equals(permission)) return "App settings";
        return "Open app info";
    }

    private static void primaryAction(Activity activity, String permission) {
        if (PERMISSION_VPN.equals(permission)) {
            openVpnSettings(activity);
        } else if (PERMISSION_NOTIFICATIONS.equals(permission)) {
            openNotificationSettings(activity);
        } else {
            openAppInfo(activity);
        }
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

    public static void openVpnSettings(Activity activity) {
        try {
            activity.startActivity(new Intent(Settings.ACTION_VPN_SETTINGS));
        } catch (Exception error) {
            openAppInfo(activity);
        }
    }

    public static void openNotificationSettings(Activity activity) {
        try {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName());
            activity.startActivity(intent);
        } catch (Exception error) {
            openAppInfo(activity);
        }
    }

    private static String label(String permission) {
        if (PERMISSION_USAGE.equals(permission)) return "Usage access";
        if (PERMISSION_SMS.equals(permission)) return "SMS access";
        if (PERMISSION_VPN.equals(permission)) return "VPN access";
        return "Notifications";
    }

    private static String stepsFor(String brand, String permission) {
        if (PERMISSION_SMS.equals(permission)) {
            return "1. Open Settings > Apps > Meter NG > Permissions > SMS.\n"
                    + "2. Tap Allow.\n"
                    + "3. If it is grey, tap the three dots > Allow restricted settings, then try again.";
        }
        if (PERMISSION_VPN.equals(permission)) {
            return "1. When Android asks to allow a VPN connection, tap OK.\n"
                    + "2. If no prompt appears, open Settings > Network & internet > VPN and allow Meter NG.\n"
                    + "3. Turn off any other VPN or always-on VPN first.";
        }
        if (PERMISSION_NOTIFICATIONS.equals(permission)) {
            return "1. Open Settings > Apps > Meter NG > Notifications.\n"
                    + "2. Turn on notifications.\n"
                    + "3. If it is grey, tap the three dots > Allow restricted settings.";
        }
        if (brand.startsWith("Tecno") || brand.startsWith("Infinix") || brand.startsWith("itel")) {
            return "1. Open Settings > Apps > Meter NG.\n"
                    + "2. Tap the three dots at the top right.\n"
                    + "3. Tap Allow restricted settings. Confirm with your PIN.\n"
                    + "4. Go to Settings > Apps > Special app access > Usage access > Meter NG.\n"
                    + "5. Turn on Permit usage access.\n"
                    + "If you see Risks May Exist, tap More and allow it.";
        }
        if (brand.startsWith("Samsung")) {
            return "1. Open Settings > Apps > Meter NG.\n"
                    + "2. Tap the three dots > Allow restricted settings. Confirm.\n"
                    + "3. Go to Settings > Apps > Special app access > Usage access > Meter NG and turn it on.";
        }
        if (brand.startsWith("Xiaomi")) {
            return "1. Open Settings > Apps > Manage apps > Meter NG.\n"
                    + "2. Tap the three dots > Allow restricted settings.\n"
                    + "3. Go to Settings > Apps > Special app access > Usage access > Meter NG and turn it on.\n"
                    + "4. Also turn on Autostart and set Battery > No restrictions.";
        }
        if (brand.startsWith("Oppo")) {
            return "1. Open Settings > Apps > App management > Meter NG.\n"
                    + "2. Tap the three dots > Allow restricted settings.\n"
                    + "3. Go to Settings > Apps > Special app access > Usage access > Meter NG and turn it on.\n"
                    + "4. Also turn on Auto-launch and allow background activity.";
        }
        if (brand.startsWith("vivo")) {
            return "1. Open Settings > Apps > App manager > Meter NG.\n"
                    + "2. Tap the three dots > Allow restricted settings.\n"
                    + "3. Go to Settings > Apps > Special app access > Usage access > Meter NG and turn it on.\n"
                    + "4. Also turn on Autostart and set battery to high background.";
        }
        if (brand.startsWith("Huawei")) {
            return "1. Open Settings > Apps > Apps > Meter NG.\n"
                    + "2. Tap the three dots > Allow restricted settings.\n"
                    + "3. Go to Settings > Apps > Special app access > Usage access > Meter NG and turn it on.\n"
                    + "4. Also set App launch to Manage manually and allow background.";
        }
        return "1. Open Settings > Apps > Meter NG.\n"
                + "2. Tap the three dots > Allow restricted settings. Confirm.\n"
                + "3. Go to Settings > Apps > Special app access > Usage access > Meter NG and turn it on.";
    }

    private static int bumpAttempt(Activity activity, String permission) {
        SharedPreferences prefs = prefs(activity);
        String key = KEY_ATTEMPTS + permission;
        int value = prefs.getInt(key, 0) + 1;
        prefs.edit().putInt(key, value).apply();
        return value;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Button brandButton(Activity activity, String text) {
        Button button = new Button(activity);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(0xFFF3F1E8);
        button.setTextSize(13);
        button.setTypeface(Typeface.MONOSPACE);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFF111711);
        background.setCornerRadius(dp(activity, 12));
        background.setStroke(dp(activity, 1), 0xFF243026);
        button.setBackground(background);
        return button;
    }

    private static LinearLayout.LayoutParams margins(Activity activity, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.leftMargin = dp(activity, left);
        params.topMargin = dp(activity, top);
        params.rightMargin = dp(activity, right);
        params.bottomMargin = dp(activity, bottom);
        return params;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
