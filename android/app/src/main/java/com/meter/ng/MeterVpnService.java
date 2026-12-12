package com.meter.ng;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class MeterVpnService extends VpnService {
    public static final String ACTION_FOCUS = "com.meter.ng.action.FOCUS";
    public static final String ACTION_ALLOW = "com.meter.ng.action.ALLOW";
    public static final String ACTION_BLOCK = "com.meter.ng.action.BLOCK";
    public static final String ACTION_SEAL_ALL = "com.meter.ng.action.SEAL_ALL";
    public static final String ACTION_STOP = "com.meter.ng.action.STOP";

    public static final String EXTRA_PACKAGE = "extra_package";
    public static final String EXTRA_PACKAGES = "extra_packages";

    public static final String PREFS = "meter_state";
    public static final String KEY_MODE = "mode";
    public static final String KEY_ACTIVE = "active";
    public static final String KEY_FOCUS = "focus_package";
    public static final String KEY_BLOCKED = "blocked_packages";
    public static final String KEY_ALLOWED = "allowed_packages";
    public static final String KEY_FOREGROUND = "foreground_package";
    public static final String KEY_EVENT = "last_event";
    public static final String KEY_EVENT_TIME = "last_event_time";
    public static final String KEY_SEALED_FROM = "sealed_from";

    public static final String MODE_IDLE = "idle";
    public static final String MODE_FOCUS = "focus";
    public static final String MODE_ALLOW = "allow";
    public static final String MODE_BLOCK = "block";
    public static final String MODE_SEALED = "sealed";

    private static final String CHANNEL_ID = "meter_vpn";
    private static final int NOTIFICATION_ID = 4102;
    private static final long FOCUS_GRACE_MS = 6500L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ParcelFileDescriptor tunnel;
    private Thread readerThread;
    private volatile boolean readerRunning;
    private boolean monitorScheduled;
    private long focusStartedAt;

    private String mode = MODE_IDLE;
    private String focusPackage;
    private Set<String> blockedPackages = new HashSet<>();
    private Set<String> allowedPackages = new HashSet<>();

    private final Runnable focusMonitor = new Runnable() {
        @Override
        public void run() {
            if (!MODE_FOCUS.equals(mode)) {
                monitorScheduled = false;
                return;
            }
            if (SystemClock.elapsedRealtime() - focusStartedAt < FOCUS_GRACE_MS) {
                handler.postDelayed(this, 700L);
                return;
            }
            String foreground = currentForegroundPackage();
            if (foreground != null) {
                prefs().edit().putString(KEY_FOREGROUND, foreground).apply();
            }
            if (foreground != null
                    && !foreground.equals(focusPackage)
                    && !isTransientSystemUi(foreground)) {
                sealAllInternal("Left " + labelFor(focusPackage) + " — all data sealed");
                return;
            }
            handler.postDelayed(this, 900L);
        }
    };

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction()) && MODE_FOCUS.equals(mode)) {
                sealAllInternal("Screen locked — all data sealed");
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(screenReceiver, filter);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIFICATION_ID, buildNotification("Preparing lane…", "Setting up the VPN.", MODE_IDLE));
        if (intent == null || intent.getAction() == null) {
            restoreState();
            return START_STICKY;
        }

        String action = intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopVpn("Stopped from Meter NG");
            return START_NOT_STICKY;
        }

        if (ACTION_FOCUS.equals(action)) {
            mode = MODE_FOCUS;
            focusPackage = intent.getStringExtra(EXTRA_PACKAGE);
            blockedPackages.clear();
            allowedPackages.clear();
        } else if (ACTION_ALLOW.equals(action)) {
            mode = MODE_ALLOW;
            focusPackage = null;
            allowedPackages = new HashSet<>(stringSet(intent.getStringArrayExtra(EXTRA_PACKAGES)));
            blockedPackages.clear();
        } else if (ACTION_BLOCK.equals(action)) {
            mode = MODE_BLOCK;
            focusPackage = null;
            blockedPackages = new HashSet<>(stringSet(intent.getStringArrayExtra(EXTRA_PACKAGES)));
            allowedPackages.clear();
        } else if (ACTION_SEAL_ALL.equals(action)) {
            mode = MODE_SEALED;
            if (focusPackage != null) {
                prefs().edit().putString(KEY_SEALED_FROM, focusPackage).apply();
            }
            focusPackage = null;
            blockedPackages.clear();
            allowedPackages.clear();
        }

        startForeground(NOTIFICATION_ID, buildNotificationForMode());
        startFocusMonitorIfNeeded();
        new Thread(this::configureVpn, "meter-vpn-config").start();
        return START_STICKY;
    }

    private void restoreState() {
        SharedPreferences prefs = prefs();
        mode = prefs.getString(KEY_MODE, MODE_IDLE);
        focusPackage = prefs.getString(KEY_FOCUS, null);
        blockedPackages = new HashSet<>(prefs.getStringSet(KEY_BLOCKED, new HashSet<>()));
        allowedPackages = new HashSet<>(prefs.getStringSet(KEY_ALLOWED, new HashSet<>()));
        if (MODE_IDLE.equals(mode)) {
            stopVpn("Idle");
            return;
        }
        startForeground(NOTIFICATION_ID, buildNotificationForMode());
        startFocusMonitorIfNeeded();
        new Thread(this::configureVpn, "meter-vpn-restore").start();
    }

    private synchronized void configureVpn() {
        stopTunnelOnly();
        if (MODE_IDLE.equals(mode)) return;

        // Capture every app by default. Only the focus app, or the saver-lane apps, bypass.
        // Meter NG is captured too; it does not need network while a lane is active.
        Set<String> disallowed = new HashSet<>();

        if (MODE_FOCUS.equals(mode)) {
            if (focusPackage != null) disallowed.add(focusPackage);
        } else if (MODE_ALLOW.equals(mode)) {
            disallowed.addAll(allowedPackages);
        } else if (MODE_BLOCK.equals(mode)) {
            List<AppInfo> installed = AppInventory.scan(this);
            for (AppInfo app : installed) {
                if (!blockedPackages.contains(app.packageName)) {
                    disallowed.add(app.packageName);
                }
            }
        }

        Builder builder = new Builder()
                .setSession("Meter NG field lane")
                .setMtu(1500)
                .addAddress("10.8.0.2", 32)
                .addAddress("fd00:1:fd00:1:fd00:1:fd00:1", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .addDnsServer("1.1.1.1")
                .setBlocking(true);

        for (String packageName : disallowed) {
            try {
                builder.addDisallowedApplication(packageName);
            } catch (Exception ignored) {
                // A package may disappear between the scan and the VPN build.
            }
        }

        try {
            tunnel = builder.establish();
        } catch (Exception error) {
            tunnel = null;
        }

        if (tunnel == null) {
            mode = MODE_IDLE;
            handler.removeCallbacks(focusMonitor);
            monitorScheduled = false;
            saveState("VPN could not start. Check the VPN permission.", false);
            updateNotification("VPN not active", "Check the VPN permission and try again.", MODE_IDLE);
            return;
        }

        readerRunning = true;
        readerThread = new Thread(this::drainTunnel, "meter-vpn-drain");
        readerThread.start();
        saveState(null, true);
        updateNotificationForMode();
    }

    private void drainTunnel() {
        ParcelFileDescriptor current = tunnel;
        if (current == null) return;
        try (FileInputStream input = new FileInputStream(current.getFileDescriptor())) {
            byte[] buffer = new byte[32768];
            while (readerRunning && input.read(buffer) >= 0) {
                // Captured packets are intentionally discarded. Allowed apps bypass the tunnel.
            }
        } catch (IOException ignored) {
            // The tunnel was closed or the VPN was revoked.
        }
    }

    private void startFocusMonitorIfNeeded() {
        if (MODE_FOCUS.equals(mode)) {
            focusStartedAt = SystemClock.elapsedRealtime();
            if (!monitorScheduled) {
                monitorScheduled = true;
                handler.postDelayed(focusMonitor, 700L);
            }
        } else {
            handler.removeCallbacks(focusMonitor);
            monitorScheduled = false;
        }
    }

    private void sealAllInternal(String event) {
        if (MODE_SEALED.equals(mode)) return;
        String left = focusPackage;
        mode = MODE_SEALED;
        focusPackage = null;
        blockedPackages.clear();
        allowedPackages.clear();
        handler.removeCallbacks(focusMonitor);
        monitorScheduled = false;
        if (left != null) {
            prefs().edit().putString(KEY_SEALED_FROM, left).apply();
        }
        saveState(event, tunnel != null);
        updateNotificationForMode();
        new Thread(this::configureVpn, "meter-vpn-seal").start();
    }

    private String currentForegroundPackage() {
        UsageStatsManager manager = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
        if (manager == null) return null;
        long now = System.currentTimeMillis();
        try {
            UsageEvents events = manager.queryEvents(now - 10000L, now);
            if (events == null) return null;
            UsageEvents.Event event = new UsageEvents.Event();
            String last = null;
            while (events.hasNextEvent()) {
                events.getNextEvent(event);
                int type = event.getEventType();
                if (type == UsageEvents.Event.ACTIVITY_RESUMED || type == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    last = event.getPackageName();
                }
            }
            return last;
        } catch (Exception error) {
            return null;
        }
    }

    private boolean isTransientSystemUi(String packageName) {
        return "com.android.systemui".equals(packageName)
                || "com.google.android.permissioncontroller".equals(packageName)
                || "com.android.permissioncontroller".equals(packageName)
                || "com.android.packageinstaller".equals(packageName)
                || "com.google.android.packageinstaller".equals(packageName)
                || "com.android.documentsui".equals(packageName)
                || "com.google.android.documentsui".equals(packageName)
                || "com.android.intentresolver".equals(packageName)
                || "com.google.android.intentresolver".equals(packageName)
                || "android".equals(packageName);
    }

    private String labelFor(String packageName) {
        if (packageName == null) return "the focused app";
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
        } catch (PackageManager.NameNotFoundException error) {
            return packageName;
        }
    }

    private void stopVpn(String event) {
        handler.removeCallbacks(focusMonitor);
        monitorScheduled = false;
        stopTunnelOnly();
        mode = MODE_IDLE;
        focusPackage = null;
        blockedPackages.clear();
        allowedPackages.clear();
        saveState(event, false);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void stopTunnelOnly() {
        readerRunning = false;
        if (readerThread != null) {
            readerThread.interrupt();
            readerThread = null;
        }
        if (tunnel != null) {
            try {
                tunnel.close();
            } catch (IOException ignored) {
                // Already closed.
            }
            tunnel = null;
        }
    }

    @Override
    public void onRevoke() {
        stopVpn("VPN permission revoked");
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        stopTunnelOnly();
        handler.removeCallbacks(focusMonitor);
        saveState("Service stopped", false);
        try {
            unregisterReceiver(screenReceiver);
        } catch (IllegalArgumentException ignored) {
            // Receiver was not registered.
        }
        super.onDestroy();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    private void saveState(String event, boolean active) {
        SharedPreferences.Editor editor = prefs().edit()
                .putString(KEY_MODE, mode)
                .putBoolean(KEY_ACTIVE, active)
                .putString(KEY_FOCUS, focusPackage)
                .putStringSet(KEY_BLOCKED, new HashSet<>(blockedPackages))
                .putStringSet(KEY_ALLOWED, new HashSet<>(allowedPackages));
        if (event != null) {
            editor.putString(KEY_EVENT, event);
            editor.putLong(KEY_EVENT_TIME, System.currentTimeMillis());
        }
        editor.apply();
    }

    private void updateNotificationForMode() {
        updateNotificationForMode(mode);
    }

    private void updateNotificationForMode(String currentMode) {
        String title;
        String text;
        if (MODE_FOCUS.equals(currentMode)) {
            title = "Focus lane active";
            text = "Only " + labelFor(focusPackage) + " can use data. Leaving it seals everything.";
        } else if (MODE_ALLOW.equals(currentMode)) {
            title = "Saver lane active";
            text = allowedPackages.size() + " allowed apps. Everything else is blocked.";
        } else if (MODE_BLOCK.equals(currentMode)) {
            title = "Block list active";
            text = blockedPackages.size() + " apps are blocked.";
        } else if (MODE_SEALED.equals(currentMode)) {
            title = "Data sealed";
            text = "All app data is blocked. Tap to restore normal flow.";
        } else {
            title = "Meter NG";
            text = "No data lane active.";
        }
        updateNotification(title, text, currentMode);
    }

    private void updateNotification(String title, String text, String currentMode) {
        Notification notification = buildNotification(title, text, currentMode);
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID, notification);
    }

    private Notification buildNotificationForMode() {
        if (MODE_FOCUS.equals(mode)) {
            return buildNotification("Focus lane active", "Only " + labelFor(focusPackage) + " can use data.", mode);
        }
        if (MODE_ALLOW.equals(mode)) {
            return buildNotification("Saver lane active", allowedPackages.size() + " allowed apps.", mode);
        }
        if (MODE_BLOCK.equals(mode)) {
            return buildNotification("Block list active", blockedPackages.size() + " apps blocked.", mode);
        }
        if (MODE_SEALED.equals(mode)) {
            return buildNotification("Data sealed", "All app data is blocked.", mode);
        }
        return buildNotification("Preparing lane…", "Setting up the VPN.", mode);
    }

    private Notification buildNotification(String title, String text, String currentMode) {
        Intent openIntent = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                this, 1, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(openPending)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE);

        if (MODE_SEALED.equals(currentMode)) {
            builder.addAction(new Notification.Action.Builder(
                    android.R.drawable.ic_lock_lock, "Restore normal flow", servicePending(ACTION_STOP, 2)
            ).build());
        } else if (MODE_FOCUS.equals(currentMode) || MODE_ALLOW.equals(currentMode) || MODE_BLOCK.equals(currentMode)) {
            builder.addAction(new Notification.Action.Builder(
                    android.R.drawable.ic_lock_lock, "Seal all data", servicePending(ACTION_SEAL_ALL, 3)
            ).build());
        }
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return builder.build();
    }

    private PendingIntent servicePending(String action, int requestCode) {
        Intent intent = new Intent(this, MeterVpnService.class).setAction(action);
        return PendingIntent.getService(
                this, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private void createChannel() {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.vpn_channel_name),
                NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription(getString(R.string.vpn_channel_description));
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }

    private static List<String> stringSet(String[] values) {
        if (values == null) return new ArrayList<>();
        return Arrays.asList(values);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return super.onBind(intent);
    }
}
