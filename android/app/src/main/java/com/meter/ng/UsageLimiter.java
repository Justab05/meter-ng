package com.meter.ng;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;

/**
 * Free-tier usage meter.
 * Week 1: unlimited. Week 2: 5 hours. Week 3 and later: 2 hours plus the ad placeholder.
 * Only foreground app use is counted; the VPN running in the background is not counted.
 */
public final class UsageLimiter {
    private static final String PREFS = "meter_usage";
    private static final String KEY_INSTALL = "install_time";
    private static final String KEY_WEEK = "week_index";
    private static final String KEY_USED = "used_ms";
    private static final String KEY_SESSION = "session_start";
    private static final String KEY_WARN_80 = "warn_80";
    private static final String KEY_WARN_100 = "warn_100";
    private static final String CHANNEL = "meter_usage";
    private static final long DAY = 86_400_000L;
    private static final long HOUR = 3_600_000L;

    private UsageLimiter() {
    }

    public static long installTime(Context context) {
        SharedPreferences prefs = prefs(context);
        long time = prefs.getLong(KEY_INSTALL, 0L);
        if (time <= 0L) {
            time = UserIdentity.signupTime(context);
            if (time <= 0L) time = System.currentTimeMillis();
            prefs.edit().putLong(KEY_INSTALL, time).apply();
        }
        return time;
    }

    public static int weekIndex(Context context) {
        long days = Math.max(0L, (System.currentTimeMillis() - installTime(context)) / DAY);
        return (int) (days / 7L);
    }

    public static long limitMs(Context context) {
        int week = weekIndex(context);
        if (week <= 0) return Long.MAX_VALUE;
        if (week == 1) return 5L * HOUR;
        return 2L * HOUR;
    }

    public static long usedMs(Context context) {
        resetIfNewWeek(context);
        SharedPreferences prefs = prefs(context);
        long used = prefs.getLong(KEY_USED, 0L);
        long start = prefs.getLong(KEY_SESSION, 0L);
        if (start > 0L) used += Math.max(0L, SystemClock.elapsedRealtime() - start);
        return used;
    }

    public static long remainingMs(Context context) {
        long limit = limitMs(context);
        if (limit == Long.MAX_VALUE) return Long.MAX_VALUE;
        return Math.max(0L, limit - usedMs(context));
    }

    public static boolean isLocked(Context context) {
        long limit = limitMs(context);
        return limit != Long.MAX_VALUE && usedMs(context) >= limit;
    }

    public static boolean shouldShowAds(Context context) {
        return weekIndex(context) >= 2;
    }

    public static void startSession(Context context) {
        resetIfNewWeek(context);
        SharedPreferences prefs = prefs(context);
        if (prefs.getLong(KEY_SESSION, 0L) <= 0L) {
            prefs.edit().putLong(KEY_SESSION, SystemClock.elapsedRealtime()).apply();
        }
    }

    public static void endSession(Context context) {
        SharedPreferences prefs = prefs(context);
        long start = prefs.getLong(KEY_SESSION, 0L);
        if (start <= 0L) return;
        long used = prefs.getLong(KEY_USED, 0L)
                + Math.max(0L, SystemClock.elapsedRealtime() - start);
        prefs.edit().putLong(KEY_USED, used).putLong(KEY_SESSION, 0L).apply();
        maybeNotify(context, used);
    }

    private static void resetIfNewWeek(Context context) {
        SharedPreferences prefs = prefs(context);
        int week = weekIndex(context);
        int stored = prefs.getInt(KEY_WEEK, -1);
        if (stored != week) {
            prefs.edit()
                    .putInt(KEY_WEEK, week)
                    .putLong(KEY_USED, 0L)
                    .putLong(KEY_SESSION, 0L)
                    .putBoolean(KEY_WARN_80, false)
                    .putBoolean(KEY_WARN_100, false)
                    .apply();
        }
    }

    private static void maybeNotify(Context context, long used) {
        long limit = limitMs(context);
        if (limit == Long.MAX_VALUE) return;
        SharedPreferences prefs = prefs(context);
        if (used * 100L >= limit * 80L && !prefs.getBoolean(KEY_WARN_80, false)) {
            prefs.edit().putBoolean(KEY_WARN_80, true).apply();
            notify(context, "Meter NG free time",
                    "About " + timeLeft(limit - used) + " of free use left.");
        }
        if (used >= limit && !prefs.getBoolean(KEY_WARN_100, false)) {
            prefs.edit().putBoolean(KEY_WARN_100, true).apply();
            notify(context, "Free usage finished",
                    "Upgrade to Meter NG premium to keep using the app.");
        }
    }

    private static String timeLeft(long millis) {
        long minutes = Math.max(1L, millis / 60_000L);
        if (minutes >= 60L) return (minutes / 60L) + "h " + (minutes % 60L) + "m";
        return minutes + " min";
    }

    private static void notify(Context context, String title, String text) {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Meter NG usage",
                NotificationManager.IMPORTANCE_DEFAULT);
        manager.createNotificationChannel(channel);
        PendingIntent open = PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(context, CHANNEL);
        Notification notification = builder
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        manager.notify((int) (System.currentTimeMillis() % 100000L), notification);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
