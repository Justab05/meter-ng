package com.meter.ng;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@SuppressLint("SetTextI18n")
public final class MainActivity extends Activity {
    private static final int REQ_VPN = 41;
    private static final int REQ_NOTIFICATIONS = 42;
    private static final int REQ_SMS = 43;

    private static final int BG = 0xFF080B09;
    private static final int PANEL = 0xFF111711;
    private static final int PANEL_2 = 0xFF0D130E;
    private static final int LINE = 0xFF243026;
    private static final int INK = 0xFFF3F1E8;
    private static final int MUTED = 0xFF8D978F;
    private static final int MUTED_2 = 0xFF626C65;
    private static final int LIME = 0xFFC6FF4A;
    private static final int AMBER = 0xFFFFB84D;
    private static final int RED = 0xFFFF6B5F;

    private static final int SANS = 0;
    private static final int MONO = 1;
    private static final int SERIF = 2;

    private SharedPreferences prefs;
    private Handler handler;
    private Runnable refreshRunnable;

    private ListView listView;
    private AppAdapter adapter;
    private final List<AppInfo> allApps = new ArrayList<>();
    private final List<AppInfo> visibleApps = new ArrayList<>();
    private final Set<String> allowSelection = new HashSet<>();
    private final Set<String> blockSelection = new HashSet<>();
    private String focusPackage;
    private boolean showSystemApps;
    private boolean scanning;
    private boolean usageAccess;
    private boolean notificationsGranted;
    private boolean smsGranted;
    private boolean vpnReady;
    private boolean onboardingShown;
    private boolean lockShown;
    private String selectedMode = MeterVpnService.MODE_FOCUS;

    private String pendingAction;
    private String pendingPackage;
    private String[] pendingPackages;
    private boolean pendingLaunchFocus;

    private TextView statusChip;
    private TextView statusDetail;
    private TextView focusTarget;
    private TextView selectionSummary;
    private TextView modeHint;
    private TextView permissionText;
    private TextView appsValue;
    private TextView dataValue;
    private TextView blockedValue;
    private TextView foregroundValue;
    private TextView eventValue;
    private TextView emptyText;
    private TextView appListHint;
    private TextView contactBrandText;
    private TextView connectionValue;
    private TextView connectionChip;

    private Button vpnButton;
    private Button usageButton;
    private Button smsButton;
    private Button notificationButton;
    private Button reviewPermissionsButton;
    private Button primaryButton;
    private Button sealAllButton;
    private Button restoreButton;
    private Button scanButton;
    private Button diagnosticsButton;
    private Button notesButton;

    private Spinner modeSpinner;
    private EditText searchInput;
    private Switch systemSwitch;
    private Switch blockWifiSwitch;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        prefs = getSharedPreferences(MeterVpnService.PREFS, MODE_PRIVATE);
        handler = new Handler(Looper.getMainLooper());
        loadSavedState();
        buildUi();
        refreshPermissions(false);
        refreshStatus();
        if (!UserIdentity.termsAccepted(this)) {
            showTermsDialog(this::continueAfterTerms);
        } else {
            continueAfterTerms();
        }
        scanApps();

        refreshRunnable = new Runnable() {
            @Override
            public void run() {
                refreshPermissions(false);
                refreshStatus();
                handler.postDelayed(this, 1500L);
            }
        };
        handler.postDelayed(refreshRunnable, 1500L);
    }

    private void loadSavedState() {
        String savedMode = prefs.getString(MeterVpnService.KEY_MODE, MeterVpnService.MODE_FOCUS);
        if (MeterVpnService.MODE_ALLOW.equals(savedMode)) selectedMode = MeterVpnService.MODE_ALLOW;
        else if (MeterVpnService.MODE_BLOCK.equals(savedMode)) selectedMode = MeterVpnService.MODE_BLOCK;
        else selectedMode = MeterVpnService.MODE_FOCUS;
        focusPackage = prefs.getString(MeterVpnService.KEY_FOCUS, null);
        allowSelection.addAll(prefs.getStringSet(MeterVpnService.KEY_ALLOWED, new HashSet<>()));
        blockSelection.addAll(prefs.getStringSet(MeterVpnService.KEY_BLOCKED, new HashSet<>()));
        if (focusPackage != null && getPackageManager().getLaunchIntentForPackage(focusPackage) == null) {
            focusPackage = null;
        }
    }

    private void buildUi() {
        listView = new ListView(this);
        listView.setBackgroundColor(BG);
        listView.setDivider(new ColorDrawable(LINE));
        listView.setDividerHeight(dp(1));
        listView.setItemsCanFocus(true);
        listView.setClipToPadding(false);
        listView.setPadding(0, 0, 0, dp(24));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(16), dp(18), dp(16), dp(4));

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = text("METER", LIME, 21, MONO, true);
        TextView brandNg = text("NG", LIME, 9, MONO, true);
        LinearLayout.LayoutParams ngParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ngParams.leftMargin = dp(4);
        brandRow.addView(brand);
        brandRow.addView(brandNg, ngParams);
        View brandSpacer = new View(this);
        brandRow.addView(brandSpacer, new LinearLayout.LayoutParams(0, 1, 1));
        connectionChip = chip(ConnectionInfo.chipLabel(this), LIME);
        brandRow.addView(connectionChip);
        header.addView(brandRow);

        TextView title = text("Your data.\nOne lane.", INK, 34, SERIF, false);
        title.setLineSpacing(dp(1), 1f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(18);
        header.addView(title, titleParams);

        LinearLayout subtitleRow = new LinearLayout(this);
        subtitleRow.setOrientation(LinearLayout.HORIZONTAL);
        subtitleRow.setGravity(Gravity.CENTER_VERTICAL);
        subtitleRow.addView(text("Scans this device, then blocks data per app.",
                        MUTED, 12, SANS, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        subtitleRow.addView(text("built by JustAb", LIME, 8, MONO, true));
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = dp(8);
        header.addView(subtitleRow, subParams);

        LinearLayout statusCard = card();
        LinearLayout statusHead = new LinearLayout(this);
        statusHead.setOrientation(LinearLayout.HORIZONTAL);
        statusHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView statusLabel = label("CURRENT LANE");
        statusHead.addView(statusLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        statusChip = chip("IDLE", MUTED);
        statusHead.addView(statusChip);
        statusCard.addView(statusHead);
        statusDetail = text("No lane active. Choose a mode below.", MUTED, 11, SANS, false);
        LinearLayout.LayoutParams statusDetailParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusDetailParams.topMargin = dp(9);
        statusCard.addView(statusDetail, statusDetailParams);
        header.addView(statusCard);

        LinearLayout permissionCard = card();
        permissionCard.addView(sectionTitle("Device access"));
        permissionText = text("Checking permissions…", MUTED, 9, MONO, false);
        permissionCard.addView(permissionText, topMargin(7));
        vpnButton = button("Grant VPN permission", true);
        vpnButton.setOnClickListener(v -> requestVpnPermission());
        permissionCard.addView(vpnButton, topMargin(12));
        usageButton = button("Grant usage access", false);
        usageButton.setOnClickListener(v -> openUsageAccessSettings());
        permissionCard.addView(usageButton, topMargin(8));
        smsButton = button("Grant SMS access", false);
        smsButton.setOnClickListener(v -> requestSmsPermission());
        permissionCard.addView(smsButton, topMargin(8));
        notificationButton = button("Allow notifications", false);
        notificationButton.setOnClickListener(v -> requestNotificationPermission());
        permissionCard.addView(notificationButton, topMargin(8));
        reviewPermissionsButton = button("Review all permissions", false);
        reviewPermissionsButton.setOnClickListener(v -> showPermissionOnboarding(true));
        permissionCard.addView(reviewPermissionsButton, topMargin(8));
        permissionCard.addView(text(
                "VPN is required for blocking. Usage access powers foreground detection and per-app mobile counters. SMS access is used only to parse carrier data messages on this device.",
                MUTED_2, 8, MONO, false
        ), topMargin(11));
        header.addView(permissionCard);

        LinearLayout controlCard = card();
        controlCard.addView(sectionTitle("Control lane"));

        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setGravity(Gravity.CENTER_VERTICAL);
        modeRow.setPadding(dp(10), 0, dp(10), 0);
        modeRow.setBackground(rounded(PANEL_2, LINE));
        modeSpinner = new Spinner(this);
        modeSpinner.setBackground(null);
        ArrayAdapter<String> modeAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"Focus one app", "Saver lane · allow selected", "Block selected apps"}) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                styleSpinner(view);
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getDropDownView(position, convertView, parent);
                styleSpinner(view);
                view.setBackgroundColor(PANEL);
                return view;
            }
        };
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        modeSpinner.setAdapter(modeAdapter);
        modeSpinner.setPopupBackgroundDrawable(rounded(PANEL, LINE));
        modeSpinner.setSelection(selectedMode.equals(MeterVpnService.MODE_ALLOW) ? 1
                : selectedMode.equals(MeterVpnService.MODE_BLOCK) ? 2 : 0, false);
        modeRow.addView(modeSpinner, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        modeRow.addView(text("▾", MUTED, 14, SANS, false));
        controlCard.addView(modeRow, topMargin(10));

        modeHint = text("Tap an app row to set the focus target. Leaving it seals all data.",
                MUTED, 10, SANS, false);
        controlCard.addView(modeHint, topMargin(10));
        focusTarget = text("Focus target: not set", INK, 11, MONO, true);
        controlCard.addView(focusTarget, topMargin(10));
        selectionSummary = text("Saver list: 0 · Block list: 0", MUTED_2, 9, MONO, false);
        controlCard.addView(selectionSummary, topMargin(5));
        primaryButton = button("Enter focus lane", true);
        primaryButton.setOnClickListener(v -> applySelectedMode());
        controlCard.addView(primaryButton, topMargin(12));

        LinearLayout laneActions = new LinearLayout(this);
        laneActions.setOrientation(LinearLayout.HORIZONTAL);
        sealAllButton = button("Seal all", false);
        restoreButton = button("Restore normal", false);
        LinearLayout.LayoutParams sealParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        sealParams.rightMargin = dp(4);
        LinearLayout.LayoutParams restoreParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        restoreParams.leftMargin = dp(4);
        laneActions.addView(sealAllButton, sealParams);
        laneActions.addView(restoreButton, restoreParams);
        controlCard.addView(laneActions, topMargin(8));
        sealAllButton.setOnClickListener(v -> startLane(MeterVpnService.ACTION_SEAL_ALL, null, null, false));
        restoreButton.setOnClickListener(v -> stopLane());
        blockWifiSwitch = new Switch(this);
        blockWifiSwitch.setText("Block on Wi-Fi too");
        blockWifiSwitch.setTextSize(10);
        blockWifiSwitch.setTypeface(Typeface.MONOSPACE);
        ColorStateList wifiText = new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, new int[]{}},
                new int[]{INK, MUTED});
        ColorStateList wifiThumb = new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, new int[]{}},
                new int[]{LIME, MUTED_2});
        ColorStateList wifiTrack = new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, new int[]{}},
                new int[]{0x55C6FF4A, 0x33243026});
        blockWifiSwitch.setTextColor(wifiText);
        blockWifiSwitch.setThumbTintList(wifiThumb);
        blockWifiSwitch.setTrackTintList(wifiTrack);
        blockWifiSwitch.setChecked(prefs.getBoolean(MeterVpnService.KEY_BLOCK_WIFI, true));
        blockWifiSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean(MeterVpnService.KEY_BLOCK_WIFI, isChecked).apply();
            if (!isChecked && ConnectionInfo.isWifi(this)
                    && prefs.getBoolean(MeterVpnService.KEY_ACTIVE, false)) {
                stopLane("Wi-Fi blocking is off. Meter NG lane stopped on Wi-Fi.");
            }
        });
        controlCard.addView(blockWifiSwitch, topMargin(8));
        controlCard.addView(text("Focus and saver apply to both Wi-Fi and mobile data. Turn this off to pause the lane on Wi-Fi.",
                MUTED_2, 8, MONO, false), topMargin(6));
        Switch supportGoogleSwitch = new Switch(this);
        supportGoogleSwitch.setText("Keep Google services online");
        supportGoogleSwitch.setTextSize(10);
        supportGoogleSwitch.setTypeface(Typeface.MONOSPACE);
        supportGoogleSwitch.setTextColor(wifiText);
        supportGoogleSwitch.setThumbTintList(wifiThumb);
        supportGoogleSwitch.setTrackTintList(wifiTrack);
        supportGoogleSwitch.setChecked(prefs.getBoolean(MeterVpnService.KEY_SUPPORT_GOOGLE, true));
        supportGoogleSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean(MeterVpnService.KEY_SUPPORT_GOOGLE, isChecked).apply();
            if (prefs.getBoolean(MeterVpnService.KEY_ACTIVE, false)) {
                startService(new Intent(this, MeterVpnService.class)
                        .setAction(MeterVpnService.ACTION_RELOAD));
            }
        });
        controlCard.addView(supportGoogleSwitch, topMargin(8));
        controlCard.addView(text("Gmail, Gemini and other Google apps need Play services. Keep this on for them to work.",
                MUTED_2, 8, MONO, false), topMargin(6));
        Button lockdownButton = button("VPN lockdown settings", false);
        lockdownButton.setOnClickListener(v -> openVpnSettings());
        controlCard.addView(lockdownButton, topMargin(8));
        controlCard.addView(text(
                "Focus and saver capture every app except the ones you allow, over IPv4 and IPv6. "
                        + "For total cutoff even if Meter NG stops, turn on Always-on VPN and Block connections without VPN.",
                MUTED_2, 8, MONO, false), topMargin(7));
        header.addView(controlCard);

        LinearLayout statsCard = card();
        statsCard.addView(sectionTitle("Live device state"));
        appsValue = statRow(statsCard, "Apps scanned");
        dataValue = statRow(statsCard, "Mobile data today");
        connectionValue = statRow(statsCard, "Connection");
        blockedValue = statRow(statsCard, "Blocked now");
        foregroundValue = statRow(statsCard, "Foreground app");
        eventValue = statRow(statsCard, "Last event");
        eventValue.setMaxLines(2);
        diagnosticsButton = button("Copy diagnostics", false);
        diagnosticsButton.setOnClickListener(v -> copyDiagnostics());
        statsCard.addView(diagnosticsButton, topMargin(10));
        header.addView(statsCard);

        if (UsageLimiter.shouldShowAds(this)) {
            LinearLayout adCard = card();
            adCard.addView(sectionTitle("Ad space"));
            adCard.addView(text("Free tier ad. Upgrade to premium to remove ads.",
                    MUTED, 10, SANS, false), topMargin(6));
            header.addView(adCard);
        }

        LinearLayout trackerCard = card();
        trackerCard.addView(sectionTitle("Data tracker"));
        trackerCard.addView(text("See every app, system service, and hotspot byte. Build a plain-English report that compares the phone with your carrier.",
                MUTED, 10, SANS, false), topMargin(7));
        Button trackerButton = button("Open data tracker", true);
        trackerButton.setOnClickListener(v -> startActivity(new Intent(this, DataTrackerActivity.class)));
        trackerCard.addView(trackerButton, topMargin(10));
        trackerCard.addView(text("SMS evidence is optional. It stays on this device and is used only for data-purchase analysis.",
                MUTED_2, 8, MONO, false), topMargin(8));
        header.addView(trackerCard);

        LinearLayout appsCard = card();
        LinearLayout appsHead = new LinearLayout(this);
        appsHead.setOrientation(LinearLayout.HORIZONTAL);
        appsHead.setGravity(Gravity.CENTER_VERTICAL);
        appsHead.addView(sectionTitle("Apps on this device"), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        scanButton = button("Rescan", false);
        scanButton.setOnClickListener(v -> scanApps());
        appsHead.addView(scanButton);
        appsCard.addView(appsHead);
        appListHint = text("Tap a row to set the focus target. Tick apps for saver or block lists.",
                MUTED_2, 8, MONO, false);
        appsCard.addView(appListHint, topMargin(8));

        searchInput = new EditText(this);
        searchInput.setHint("Search apps");
        searchInput.setHintTextColor(MUTED_2);
        searchInput.setTextColor(INK);
        searchInput.setTextSize(12);
        searchInput.setTypeface(Typeface.MONOSPACE);
        searchInput.setSingleLine(true);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        searchInput.setBackground(rounded(PANEL_2, LINE));
        searchInput.setPadding(dp(12), dp(8), dp(12), dp(8));
        appsCard.addView(searchInput, topMargin(10));
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) { applyFilter(); }
        });

        systemSwitch = new Switch(this);
        systemSwitch.setText("Show system apps");
        systemSwitch.setTextSize(10);
        systemSwitch.setTypeface(Typeface.MONOSPACE);
        ColorStateList switchText = new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, new int[]{}},
                new int[]{INK, MUTED});
        ColorStateList switchThumb = new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, new int[]{}},
                new int[]{LIME, MUTED_2});
        ColorStateList switchTrack = new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, new int[]{}},
                new int[]{0x55C6FF4A, 0x33243026});
        systemSwitch.setTextColor(switchText);
        systemSwitch.setThumbTintList(switchThumb);
        systemSwitch.setTrackTintList(switchTrack);
        systemSwitch.setChecked(showSystemApps);
        systemSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            showSystemApps = isChecked;
            applyFilter();
        });
        appsCard.addView(systemSwitch, topMargin(6));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        progressBar.setIndeterminateTintList(ColorStateList.valueOf(LIME));
        progressBar.setVisibility(View.GONE);
        appsCard.addView(progressBar, topMargin(8));
        emptyText = text("Scanning device…", MUTED, 10, MONO, false);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(0, dp(18), 0, dp(18));
        appsCard.addView(emptyText);
        header.addView(appsCard);

        listView.addHeaderView(header, null, false);

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(dp(16), dp(8), dp(16), dp(28));
        notesButton = button("Build notes & limits", false);
        notesButton.setOnClickListener(v -> showBuildNotes());
        footer.addView(notesButton);
        TextView footerNote = text(
                "VPN-based. No root. No traffic is forwarded or inspected.",
                MUTED_2, 8, MONO, false
        );
        footer.addView(footerNote, topMargin(10));
        addContactCard(footer);
        listView.addFooterView(footer, null, false);

        adapter = new AppAdapter();
        listView.setAdapter(adapter);
        setContentView(listView);

        modeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedMode = position == 1 ? MeterVpnService.MODE_ALLOW
                        : position == 2 ? MeterVpnService.MODE_BLOCK
                        : MeterVpnService.MODE_FOCUS;
                updateModeUi();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        updateModeUi();
    }

    private void styleSpinner(TextView view) {
        view.setTextColor(INK);
        view.setTextSize(12);
        view.setTypeface(Typeface.MONOSPACE);
        view.setPadding(dp(2), dp(4), dp(2), dp(4));
    }

    private void requestVpnPermission() {
        Intent prepare = VpnService.prepare(this);
        if (prepare == null) {
            vpnReady = true;
            refreshPermissionUi();
            toast("VPN permission is already granted.");
        } else {
            startActivityForResult(prepare, REQ_VPN);
        }
    }

    private void openUsageAccessSettings() {
        BrandGuide.showGuide(this, BrandGuide.PERMISSION_USAGE,
                () -> BrandGuide.openUsageSettings(this));
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        } else {
            toast("Notifications are already available on this Android version.");
        }
    }

    private void requestSmsPermission() {
        requestPermissions(new String[]{Manifest.permission.READ_SMS}, REQ_SMS);
    }

    private void refreshPermissions(boolean rescanIfChanged) {
        boolean previousUsage = usageAccess;
        vpnReady = VpnService.prepare(this) == null;
        usageAccess = UsageReader.hasUsageAccess(this);
        notificationsGranted = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        smsGranted = SmsReader.hasSmsPermission(this);
        refreshPermissionUi();
        if (rescanIfChanged && usageAccess && !previousUsage) {
            scanApps();
        }
    }

    private void refreshPermissionUi() {
        if (vpnButton == null) return;
        styleAccessButton(vpnButton, !vpnReady, vpnReady ? "VPN permission ready" : "Grant VPN permission");
        styleAccessButton(usageButton, !usageAccess, usageAccess ? "Usage access ready" : "Grant usage access");
        styleAccessButton(smsButton, !smsGranted, smsGranted ? "SMS access ready" : "Grant SMS access");
        styleAccessButton(notificationButton, !notificationsGranted,
                notificationsGranted ? "Notifications ready" : "Allow notifications");
        notificationButton.setVisibility(Build.VERSION.SDK_INT >= 33 ? View.VISIBLE : View.GONE);
        permissionText.setText("VPN: " + (vpnReady ? "ready" : "missing")
                + " · Usage: " + (usageAccess ? "ready" : "missing")
                + " · SMS: " + (smsGranted ? "ready" : "missing")
                + " · Notifications: " + (notificationsGranted ? "ready" : "missing"));
    }

    private void styleAccessButton(Button button, boolean primary, String label) {
        button.setText(label);
        applyButtonStyle(button, primary);
    }

    private void continueAfterTerms() {
        if (BrandGuide.brand(this) == null) {
            BrandGuide.showBrandPicker(this, this::showPermissionOnboardingIfNeeded);
        } else {
            showPermissionOnboardingIfNeeded();
        }
    }

    private void showTermsDialog(Runnable onAccept) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(6), dp(20), dp(4));
        content.addView(text(
                "Meter NG reads Android's mobile and Wi-Fi usage counters and, if you allow it, "
                        + "carrier SMS on this device to build your report. SMS and usage data stay on the phone.\n\n"
                        + "On accept, Meter NG sends a stable user ID (derived from a hashed device identifier), your signup time, phone brand, and an "
                        + "optional referral code to the developer's notification service so the developer can "
                        + "count users and referrals. No SMS, contacts, or personal data are sent.\n\n"
                        + "Use Meter NG on your own device and SIM. Do not copy, rebrand, or republish the app. "
                        + "See the LICENSE and NOTICE in the repository.\n\n"
                        + "By tapping Accept, you agree to these terms.",
                MUTED, 11, SANS, false));
        EditText referral = new EditText(this);
        referral.setHint("Referral code (optional)");
        referral.setHintTextColor(MUTED_2);
        referral.setTextColor(INK);
        referral.setTextSize(11);
        referral.setSingleLine(true);
        referral.setInputType(InputType.TYPE_CLASS_TEXT);
        referral.setBackground(rounded(PANEL_2, LINE));
        referral.setPadding(dp(10), dp(8), dp(10), dp(8));
        content.addView(referral, topMargin(10));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Meter NG terms")
                .setView(scroll)
                .setPositiveButton("Accept", (d, w) -> {
                    UserIdentity.acceptTerms(this, referral.getText().toString());
                    if (onAccept != null) onAccept.run();
                })
                .setNegativeButton("Exit", (d, w) -> finishAffinity())
                .setCancelable(false)
                .create();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    Math.round(getResources().getDisplayMetrics().widthPixels * 0.94f),
                    Math.round(getResources().getDisplayMetrics().heightPixels * 0.82f)
            );
        }
    }

    private void showPermissionOnboardingIfNeeded() {
        if (vpnReady && usageAccess && smsGranted && notificationsGranted) return;
        showPermissionOnboarding(false);
    }

    private void showPermissionOnboarding(boolean force) {
        if (onboardingShown && !force) return;
        onboardingShown = true;

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(6), dp(20), dp(4));
        content.addView(text(
                "Meter NG needs these permissions before it can track and control data. Each one is explained below.",
                MUTED, 11, SANS, false
        ));

        final AlertDialog[] dialogRef = new AlertDialog[1];
        addPermissionRow(content, "VPN access",
                "Blocks data for the apps you choose. Android will show a VPN prompt.",
                vpnReady, this::requestVpnPermission, dialogRef);
        addPermissionRow(content, "Usage access",
                "Shows which apps and system services used mobile data, and helps detect when you leave a focus app. On Android 13+, a sideloaded app may need \"Allow restricted settings\" first.",
                usageAccess, this::openUsageAccessSettings, dialogRef);
        addPermissionRow(content, "SMS access",
                "Reads carrier data messages on this device so the report can reconstruct recent data purchases. Messages are not uploaded or stored in full.",
                smsGranted, this::requestSmsPermission, dialogRef);
        if (Build.VERSION.SDK_INT >= 33) {
            addPermissionRow(content, "Notifications",
                    "Shows the ongoing lane status and lets you seal or restore data from the notification.",
                    notificationsGranted, this::requestNotificationPermission, dialogRef);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Set up Meter NG")
                .setView(scroll)
                .setNegativeButton("Later", null)
                .create();
        dialogRef[0] = dialog;
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    Math.round(getResources().getDisplayMetrics().widthPixels * 0.94f),
                    Math.round(getResources().getDisplayMetrics().heightPixels * 0.82f)
            );
        }
    }

    private void addPermissionRow(LinearLayout parent, String title, String description,
                                  boolean granted, Runnable action, AlertDialog[] dialogRef) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        row.addView(text(title, granted ? LIME : INK, 12, SANS, true));
        row.addView(text(description, MUTED, 9, SANS, false), topMargin(4));
        if (granted) {
            row.addView(text("Granted", LIME, 8, MONO, true), topMargin(5));
        } else {
            Button grant = button("Grant", true);
            grant.setOnClickListener(v -> {
                if (dialogRef[0] != null) dialogRef[0].dismiss();
                action.run();
            });
            row.addView(grant, topMargin(7));
        }
        parent.addView(row);
        View divider = new View(this);
        divider.setBackgroundColor(LINE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        params.topMargin = dp(4);
        params.bottomMargin = dp(4);
        parent.addView(divider, params);
    }

    private void applySelectedMode() {
        if (MeterVpnService.MODE_FOCUS.equals(selectedMode)) {
            if (focusPackage == null) {
                toast("Tap an app row to choose the focus target first.");
                return;
            }
            startLane(MeterVpnService.ACTION_FOCUS, focusPackage, null, true);
        } else if (MeterVpnService.MODE_ALLOW.equals(selectedMode)) {
            if (allowSelection.isEmpty()) {
                toast("Tick at least one app to allow.");
                return;
            }
            startLane(MeterVpnService.ACTION_ALLOW, null,
                    allowSelection.toArray(new String[0]), false);
        } else {
            if (blockSelection.isEmpty()) {
                toast("Tick at least one app to block.");
                return;
            }
            startLane(MeterVpnService.ACTION_BLOCK, null,
                    blockSelection.toArray(new String[0]), false);
        }
    }

    private void startLane(String action, String packageName, String[] packages, boolean launchFocus) {
        if (!prefs.getBoolean(MeterVpnService.KEY_BLOCK_WIFI, true) && ConnectionInfo.isWifi(this)) {
            toast("Block on Wi-Fi is off. Turn it on to use a lane on Wi-Fi.");
            return;
        }
        if (VpnConflict.hasOtherVpn(this)) {
            toast("Another VPN is active. Turn it off before starting a Meter NG lane.");
            return;
        }
        Intent prepare = VpnService.prepare(this);
        if (prepare != null) {
            pendingAction = action;
            pendingPackage = packageName;
            pendingPackages = packages;
            pendingLaunchFocus = launchFocus;
            startActivityForResult(prepare, REQ_VPN);
            return;
        }
        vpnReady = true;
        Intent intent = new Intent(this, MeterVpnService.class).setAction(action);
        if (packageName != null) intent.putExtra(MeterVpnService.EXTRA_PACKAGE, packageName);
        if (packages != null) intent.putExtra(MeterVpnService.EXTRA_PACKAGES, packages);
        startForegroundService(intent);
        String confirmation;
        if (MeterVpnService.ACTION_FOCUS.equals(action)) {
            confirmation = "Focus lane on. Only " + labelFor(packageName) + " can use data.";
        } else if (MeterVpnService.ACTION_ALLOW.equals(action)) {
            confirmation = "Saver lane on. " + (packages == null ? 0 : packages.length)
                    + " app(s) allowed; everything else is blocked.";
        } else if (MeterVpnService.ACTION_BLOCK.equals(action)) {
            confirmation = "Block lane on. " + (packages == null ? 0 : packages.length)
                    + " app(s) blocked.";
        } else if (MeterVpnService.ACTION_SEAL_ALL.equals(action)) {
            confirmation = "Seal all on. Every app is blocked.";
        } else {
            confirmation = "Lane started.";
        }
        statusDetail.setText(confirmation);
        toast(confirmation);
        refreshPermissionUi();
        if (launchFocus && packageName != null) {
            handler.postDelayed(() -> launchApp(packageName), 550L);
        }
    }

    private void launchApp(String packageName) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
        if (launch == null) {
            toast("This package has no launch screen. Use the block list instead.");
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        startActivity(launch);
    }

    private void openVpnSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_VPN_SETTINGS));
        } catch (Exception error) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void stopLane() {
        stopLane("Normal data restored. All apps can use data again.");
    }

    private void stopLane(String message) {
        Intent intent = new Intent(this, MeterVpnService.class).setAction(MeterVpnService.ACTION_STOP);
        startService(intent);
        statusDetail.setText(message);
        toast(message);
    }

    private void scanApps() {
        if (scanning) return;
        scanning = true;
        progressBar.setVisibility(View.VISIBLE);
        scanButton.setEnabled(false);
        emptyText.setText("Scanning device…");
        emptyText.setVisibility(View.VISIBLE);
        new Thread(() -> {
            List<AppInfo> apps = AppInventory.scan(this);
            Map<Integer, Long> mobile = UsageReader.readMobileToday(this);
            for (AppInfo app : apps) {
                app.mobileBytesToday = mobile.getOrDefault(app.uid, -1L);
                app.totalBytesSinceBoot = UsageReader.totalSinceBoot(app.uid);
            }
            runOnUiThread(() -> {
                allApps.clear();
                allApps.addAll(apps);
                scanning = false;
                progressBar.setVisibility(View.GONE);
                scanButton.setEnabled(true);
                if (focusPackage != null && findApp(focusPackage) == null) {
                    focusPackage = null;
                }
                allowSelection.removeIf(packageName -> findApp(packageName) == null);
                blockSelection.removeIf(packageName -> findApp(packageName) == null);
                applyFilter();
                updateSelectionTexts();
                refreshStatus();
            });
        }, "meter-app-scan").start();
    }

    private void applyFilter() {
        if (adapter == null) return;
        String query = searchInput == null ? "" : searchInput.getText().toString().trim().toLowerCase(Locale.US);
        visibleApps.clear();
        for (AppInfo app : allApps) {
            if (!showSystemApps && app.system) continue;
            if (!query.isEmpty() && !app.searchKey().contains(query)) continue;
            visibleApps.add(app);
        }
        visibleApps.sort((left, right) -> {
            long leftBytes = left.mobileBytesToday >= 0 ? left.mobileBytesToday : left.totalBytesSinceBoot;
            long rightBytes = right.mobileBytesToday >= 0 ? right.mobileBytesToday : right.totalBytesSinceBoot;
            int usage = Long.compare(rightBytes, leftBytes);
            if (usage != 0) return usage;
            return left.label.compareToIgnoreCase(right.label);
        });
        adapter.notifyDataSetChanged();
        if (emptyText != null) {
            if (scanning) {
                emptyText.setText("Scanning device…");
                emptyText.setVisibility(View.VISIBLE);
            } else if (visibleApps.isEmpty()) {
                emptyText.setText("No apps match this filter.");
                emptyText.setVisibility(View.VISIBLE);
            } else {
                emptyText.setVisibility(View.GONE);
            }
        }
    }

    private void updateModeUi() {
        updateSelectionTexts();
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void updateSelectionTexts() {
        if (primaryButton == null) return;
        if (MeterVpnService.MODE_FOCUS.equals(selectedMode)) {
            primaryButton.setText("Enter focus lane");
            modeHint.setText("Tap an app row to set the focus target. Leaving it seals all data.");
            appListHint.setText("Tap a row to set the focus target. Checkboxes are used by saver and block modes.");
        } else if (MeterVpnService.MODE_ALLOW.equals(selectedMode)) {
            primaryButton.setText("Activate saver lane");
            modeHint.setText("Tick the apps that should keep data. Everything else is blocked.");
            appListHint.setText("Tap rows to tick apps that should keep data. Everything else is blocked.");
        } else {
            primaryButton.setText("Block selected apps");
            modeHint.setText("Tick the apps that should lose data. Everything else keeps working.");
            appListHint.setText("Tap rows to tick apps that should lose data. Everything else keeps working.");
        }
        String focusLabel = focusPackage == null ? "Focus target: not set" : "Focus target: " + labelFor(focusPackage);
        focusTarget.setText(focusLabel);
        selectionSummary.setText("Saver list: " + allowSelection.size() + " · Block list: " + blockSelection.size());
    }

    private void refreshStatus() {
        if (statusChip == null) return;
        if (UserIdentity.termsAccepted(this) && UsageLimiter.isLocked(this)) {
            showUsageLock();
            return;
        }
        boolean active = prefs.getBoolean(MeterVpnService.KEY_ACTIVE, false);
        String mode = prefs.getString(MeterVpnService.KEY_MODE, MeterVpnService.MODE_IDLE);
        String focus = prefs.getString(MeterVpnService.KEY_FOCUS, null);
        Set<String> blocked = prefs.getStringSet(MeterVpnService.KEY_BLOCKED, new HashSet<>());
        Set<String> allowed = prefs.getStringSet(MeterVpnService.KEY_ALLOWED, new HashSet<>());
        String event = prefs.getString(MeterVpnService.KEY_EVENT, "No event yet.");
        String foreground = prefs.getString(MeterVpnService.KEY_FOREGROUND, "");

        if (!active) {
            setChip(statusChip, "IDLE", MUTED);
            statusDetail.setText("No lane active. Choose a mode and start when ready.");
        } else if (MeterVpnService.MODE_FOCUS.equals(mode)) {
            setChip(statusChip, "FOCUS", LIME);
            statusDetail.setText("Only " + labelFor(focus) + " can use data. Opening another app or locking the screen seals everything.");
        } else if (MeterVpnService.MODE_ALLOW.equals(mode)) {
            setChip(statusChip, "SAVER", LIME);
            statusDetail.setText(allowed.size() + " apps allowed. Everything else is blocked.");
        } else if (MeterVpnService.MODE_BLOCK.equals(mode)) {
            setChip(statusChip, "BLOCK", AMBER);
            statusDetail.setText(blocked.size() + " apps blocked. Everything else can use data.");
        } else if (MeterVpnService.MODE_SEALED.equals(mode)) {
            setChip(statusChip, "SEALED", RED);
            statusDetail.setText("All app data is blocked. Restore normal flow to reopen.");
        } else {
            setChip(statusChip, "IDLE", MUTED);
            statusDetail.setText("No lane active. Choose a mode and start when ready.");
        }

        appsValue.setText(String.valueOf(allApps.size()));
        long mobileTotal = 0;
        boolean hasMobileCounter = false;
        for (AppInfo app : allApps) {
            if (app.mobileBytesToday >= 0) {
                mobileTotal += app.mobileBytesToday;
                hasMobileCounter = true;
            }
        }
        dataValue.setText(usageAccess
                ? (hasMobileCounter ? UsageReader.formatBytes(mobileTotal) : "No counters")
                : "Grant usage access");
        if (connectionValue != null) connectionValue.setText(ConnectionInfo.label(this));
        if (connectionChip != null) connectionChip.setText(ConnectionInfo.chipLabel(this));
        blockedValue.setText(blockedNow(active, mode, blocked.size(), allowed.size()));
        foregroundValue.setText(foreground == null || foreground.isEmpty()
                ? "—" : labelFor(foreground) + " · " + foreground);
        eventValue.setText(event == null || event.isEmpty() ? "No event yet." : event);
    }

    private String blockedNow(boolean active, String mode, int blockedCount, int allowedCount) {
        if (!active) return "0";
        if (MeterVpnService.MODE_FOCUS.equals(mode)) return String.valueOf(Math.max(0, allApps.size() - 1));
        if (MeterVpnService.MODE_ALLOW.equals(mode)) return String.valueOf(Math.max(0, allApps.size() - allowedCount));
        if (MeterVpnService.MODE_BLOCK.equals(mode)) return String.valueOf(blockedCount);
        if (MeterVpnService.MODE_SEALED.equals(mode)) return String.valueOf(allApps.size());
        return "0";
    }

    private void addContactCard(LinearLayout parent) {
        LinearLayout card = card();
        card.addView(sectionTitle("Meet the developer"));
        card.addView(text("Questions or setup help? Reach me directly.",
                MUTED, 10, SANS, false), topMargin(6));
        addContactRow(card, R.drawable.ic_gmail, "Email", ContactLinks.EMAIL,
                v -> ContactLinks.openEmail(this));
        addContactRow(card, R.drawable.ic_whatsapp, "WhatsApp", "Message me",
                v -> ContactLinks.openWhatsApp(this));
        addContactRow(card, R.drawable.ic_phone, "Call", ContactLinks.PHONE_1_LABEL,
                v -> ContactLinks.openPhone(this, ContactLinks.PHONE_1));
        addContactRow(card, R.drawable.ic_phone, "Call", ContactLinks.PHONE_2_LABEL,
                v -> ContactLinks.openPhone(this, ContactLinks.PHONE_2));
        contactBrandText = text("Phone brand: " + BrandGuide.brandLabel(this) + " · Change",
                LIME, 9, MONO, true);
        contactBrandText.setOnClickListener(v -> BrandGuide.showBrandPicker(this, () -> {
            if (contactBrandText != null) {
                contactBrandText.setText("Phone brand: " + BrandGuide.brandLabel(this) + " · Change");
            }
        }));
        card.addView(contactBrandText, topMargin(8));
        final String userId = UserIdentity.id(this);
        TextView referral = text("Your referral code: " + userId, LIME, 9, MONO, true);
        referral.setMaxLines(2);
        referral.setOnClickListener(v -> {
            ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (manager != null) {
                manager.setPrimaryClip(ClipData.newPlainText("Meter NG referral code", userId));
            }
            toast("Referral code copied.");
        });
        card.addView(referral, topMargin(8));
        card.addView(text("Share this code. New users can paste it when they accept the terms.",
                MUTED_2, 8, MONO, false), topMargin(4));
        long signup = UserIdentity.signupTime(this);
        if (signup > 0) {
            card.addView(text("Signed up: " + date(signup), MUTED_2, 8, MONO, false), topMargin(4));
        }
        parent.addView(card);
    }

    private void addContactRow(LinearLayout parent, int iconRes, String label, String value,
                               View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setContentDescription(label);
        row.addView(icon, new LinearLayout.LayoutParams(dp(26), dp(26)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(10), 0, 0, 0);
        texts.addView(text(label, MUTED_2, 8, MONO, true));
        texts.addView(text(value, INK, 10, SANS, false));
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.setOnClickListener(click);
        row.setClickable(true);
        parent.addView(row);
    }

    private void copyDiagnostics() {
        String text = "Meter NG field build\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "VPN permission: " + vpnReady + "\n"
                + "Usage access: " + usageAccess + "\n"
                + "Active: " + prefs.getBoolean(MeterVpnService.KEY_ACTIVE, false) + "\n"
                + "Mode: " + prefs.getString(MeterVpnService.KEY_MODE, MeterVpnService.MODE_IDLE) + "\n"
                + "Focus: " + focusPackage + "\n"
                + "Saver list: " + allowSelection.size() + "\n"
                + "Block list: " + blockSelection.size() + "\n"
                + "Last event: " + prefs.getString(MeterVpnService.KEY_EVENT, "") + "\n";
        copyToClipboard("Meter NG diagnostics", text);
        toast("Diagnostics copied.");
    }

    private void copyToClipboard(String label, String text) {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager != null) manager.setPrimaryClip(ClipData.newPlainText(label, text));
    }

    private void showBuildNotes() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Meter NG field build")
                .setMessage("How control works\n"
                        + "Meter NG uses Android VpnService. Blocked apps are routed into the VPN and their packets are discarded. Allowed apps bypass the VPN and keep normal internet.\n\n"
                        + "Focus one app\n"
                        + "Only the selected app bypasses the VPN. If you open another app or lock the screen, Meter NG reconfigures the VPN to block everything. Opening Meter NG itself counts as leaving the focus app.\n\n"
                        + "Saver lane\n"
                        + "Only the ticked apps bypass the VPN. Everything else is blocked. This reduces background data; it is not a compression proxy and does not guarantee a faster radio link.\n\n"
                        + "Block selected apps\n"
                        + "Tick the apps that should lose data. Everything else bypasses the VPN. This can target system apps, but blocking system services can break push, Play services, and OEM features.\n\n"
                        + "Data tracker\n"
                        + "The tracker reads Android's per-app mobile counters, includes system apps, and shows a hotspot or tethering bucket when the device exposes one. It can parse carrier data messages locally to show recent data purchases or balances. Enter the carrier dashboard total to compare the phone total with the bill. The report explains what the phone recorded and whether there is a gap worth raising. It cannot prove carrier overbilling.\n\n"
                        + "SMS privacy\n"
                        + "SMS parsing happens on this device. Meter NG uses only the parsed amount, date, carrier, and a short snippet. It does not upload messages, send messages, or store full message bodies.\n\n"
                        + "Requirements and limits\n"
                        + "• Usage access is required for foreground detection and per-app mobile counters.\n"
                        + "• SMS access is optional. Without it, the report leaves out SMS evidence.\n"
                        + "• Android allows one active VPN. Disable any other VPN or always-on VPN before starting a lane.\n"
                        + "• Shared-UID packages and privileged system networks may escape per-app rules.\n"
                        + "• The app never forwards or inspects traffic; it only drops captured packets.\n"
                        + "• No root. Sideloaded field build.")
                .setPositiveButton("Close", null)
                .show();
    }

    private void setChip(TextView chip, String text, int color) {
        chip.setText(text);
        chip.setTextColor(color);
        chip.setBackground(rounded(Color.TRANSPARENT, color));
    }

    private TextView statRow(LinearLayout parent, String labelText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));
        TextView label = text(labelText, MUTED, 9, MONO, false);
        TextView value = text("—", INK, 10, MONO, false);
        value.setGravity(Gravity.END);
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(value, new LinearLayout.LayoutParams(dp(150), ViewGroup.LayoutParams.WRAP_CONTENT));
        parent.addView(row);
        return value;
    }

    private TextView sectionTitle(String value) {
        return text(value, INK, 17, SERIF, false);
    }

    private TextView label(String value) {
        return text(value, MUTED_2, 8, MONO, true);
    }

    private TextView chip(String value, int color) {
        TextView chip = text(value, color, 8, MONO, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(7), dp(4), dp(7), dp(4));
        chip.setBackground(rounded(Color.TRANSPARENT, color));
        return chip;
    }

    private TextView text(String value, int color, int sizeSp, int style, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(sizeSp);
        if (style == MONO) view.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        else if (style == SERIF) view.setTypeface(Typeface.SERIF, bold ? Typeface.BOLD : Typeface.NORMAL);
        else view.setTypeface(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL);
        return view;
    }

    private Button button(String value, boolean primary) {
        Button button = new Button(this);
        button.setText(value);
        button.setAllCaps(false);
        button.setTextSize(11);
        button.setTypeface(Typeface.MONOSPACE);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(42));
        button.setMinWidth(0);
        button.setPadding(dp(10), dp(8), dp(10), dp(8));
        button.setStateListAnimator(null);
        applyButtonStyle(button, primary);
        return button;
    }

    private void applyButtonStyle(Button button, boolean primary) {
        if (button == null) return;
        button.setTextColor(primary ? BG : INK);
        button.setBackground(primary
                ? rounded(LIME, Color.TRANSPARENT)
                : rounded(Color.TRANSPARENT, LINE));
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        card.setBackground(rounded(PANEL, LINE));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(12);
        card.setLayoutParams(params);
        return card;
    }

    private GradientDrawable rounded(int fill, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(12));
        if (stroke != Color.TRANSPARENT) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private LinearLayout.LayoutParams topMargin(int value) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(value);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private AppInfo findApp(String packageName) {
        for (AppInfo app : allApps) {
            if (app.packageName.equals(packageName)) return app;
        }
        return null;
    }

    private String labelFor(String packageName) {
        if (packageName == null || packageName.isEmpty()) return "—";
        AppInfo app = findApp(packageName);
        if (app != null) return app.label;
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
        } catch (PackageManager.NameNotFoundException error) {
            return packageName;
        }
    }

    private Set<String> currentSelection() {
        return MeterVpnService.MODE_ALLOW.equals(selectedMode) ? allowSelection : blockSelection;
    }

    private String date(long millis) {
        java.text.SimpleDateFormat format =
                new java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.UK);
        format.setTimeZone(UsageWindow.LAGOS);
        return format.format(new java.util.Date(millis));
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        UsageLimiter.startSession(this);
        if (UserIdentity.termsAccepted(this) && UsageLimiter.isLocked(this)) {
            showUsageLock();
            return;
        }
        if (prefs != null) {
            refreshPermissions(true);
            refreshStatus();
        }
    }

    @Override
    protected void onPause() {
        UsageLimiter.endSession(this);
        super.onPause();
    }

    private void showUsageLock() {
        if (lockShown) return;
        lockShown = true;
        Intent stop = new Intent(this, MeterVpnService.class).setAction(MeterVpnService.ACTION_STOP);
        startService(stop);
        if (statusDetail != null) {
            statusDetail.setText("Free usage finished. Upgrade to premium to continue.");
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Free usage finished")
                .setMessage("You have used your free Meter NG time for today. Meter NG unlocks again tomorrow. "
                        + "Upgrade to premium (₦500/month) to keep using the app now.")
                .setPositiveButton("WhatsApp to upgrade", (d, w) -> {
                    ContactLinks.openWhatsApp(this);
                    finishAffinity();
                })
                .setNegativeButton("Close app", (d, w) -> finishAffinity())
                .setCancelable(false)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN) {
            if (resultCode == RESULT_OK) {
                vpnReady = true;
                refreshPermissionUi();
                if (pendingAction != null) {
                    String action = pendingAction;
                    String packageName = pendingPackage;
                    String[] packages = pendingPackages;
                    boolean launchFocus = pendingLaunchFocus;
                    pendingAction = null;
                    pendingPackage = null;
                    pendingPackages = null;
                    pendingLaunchFocus = false;
                    startLane(action, packageName, packages, launchFocus);
                }
            } else {
                pendingAction = null;
                pendingPackage = null;
                pendingPackages = null;
                pendingLaunchFocus = false;
                toast("VPN permission is required for per-app data control.");
                BrandGuide.showGuide(this, BrandGuide.PERMISSION_VPN, this::requestVpnPermission);
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_SMS) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (!granted) {
                BrandGuide.showGuide(this, BrandGuide.PERMISSION_SMS, this::requestSmsPermission);
            }
        } else if (requestCode == REQ_NOTIFICATIONS) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (!granted) {
                BrandGuide.showGuide(this, BrandGuide.PERMISSION_NOTIFICATIONS,
                        this::requestNotificationPermission);
            }
        }
        refreshPermissions(false);
    }

    @Override
    protected void onDestroy() {
        if (handler != null && refreshRunnable != null) {
            handler.removeCallbacks(refreshRunnable);
        }
        super.onDestroy();
    }

    private final class AppAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return visibleApps.size();
        }

        @Override
        public AppInfo getItem(int position) {
            return visibleApps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Holder holder;
            if (convertView == null) {
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(16), dp(10), dp(16), dp(10));
                row.setMinimumHeight(dp(66));

                ImageView icon = new ImageView(MainActivity.this);
                LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(38), dp(38));
                icon.setLayoutParams(iconParams);
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);

                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(12), 0, dp(8), 0);
                texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                TextView name = text("", INK, 15, SANS, true);
                TextView meta = text("", MUTED_2, 9, MONO, false);
                meta.setSingleLine(true);
                TextView usage = text("", MUTED, 9, MONO, false);
                texts.addView(name);
                texts.addView(meta);
                texts.addView(usage);

                CheckBox check = new CheckBox(MainActivity.this);
                check.setButtonTintList(new ColorStateList(
                        new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                        new int[]{LIME, MUTED_2}
                ));
                check.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
                check.setGravity(Gravity.CENTER);

                row.addView(icon);
                row.addView(texts);
                row.addView(check);
                holder = new Holder(icon, name, meta, usage, check);
                row.setTag(holder);
                convertView = row;
            } else {
                holder = (Holder) convertView.getTag();
            }

            AppInfo app = visibleApps.get(position);
            holder.name.setText(app.label);
            holder.meta.setText(app.packageName + (app.system ? " · SYSTEM" : "") + " · UID " + app.uid);
            if (app.mobileBytesToday >= 0) {
                holder.usage.setText("Mobile today: " + UsageReader.formatBytes(app.mobileBytesToday));
                holder.usage.setTextColor(app.mobileBytesToday > 0 ? LIME : MUTED);
            } else if (app.totalBytesSinceBoot >= 0) {
                holder.usage.setText("Since boot: " + UsageReader.formatBytes(app.totalBytesSinceBoot));
                holder.usage.setTextColor(app.totalBytesSinceBoot > 0 ? LIME : MUTED);
            } else {
                holder.usage.setText("No usage counter available");
                holder.usage.setTextColor(MUTED_2);
            }
            if (app.icon != null) holder.icon.setImageDrawable(app.icon);
            else holder.icon.setImageResource(android.R.drawable.sym_def_app_icon);

            boolean focusMode = MeterVpnService.MODE_FOCUS.equals(selectedMode);
            boolean selected = focusMode
                    ? app.packageName.equals(focusPackage)
                    : currentSelection().contains(app.packageName);
            GradientDrawable background = rounded(selected ? 0x1FC6FF4A : Color.TRANSPARENT,
                    selected ? LIME : Color.TRANSPARENT);
            convertView.setBackground(background);

            holder.check.setOnCheckedChangeListener(null);
            if (focusMode) {
                holder.check.setVisibility(View.GONE);
            } else {
                holder.check.setVisibility(View.VISIBLE);
                holder.check.setChecked(currentSelection().contains(app.packageName));
                holder.check.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    Set<String> selection = currentSelection();
                    if (isChecked) selection.add(app.packageName);
                    else selection.remove(app.packageName);
                    updateSelectionTexts();
                    notifyDataSetChanged();
                });
            }

            convertView.setOnClickListener(v -> {
                if (MeterVpnService.MODE_FOCUS.equals(selectedMode)) {
                    if (getPackageManager().getLaunchIntentForPackage(app.packageName) == null) {
                        toast("This package has no launch screen. Use the block list instead.");
                        return;
                    }
                    focusPackage = app.packageName;
                    updateSelectionTexts();
                    notifyDataSetChanged();
                    toast("Focus target: " + app.label);
                } else {
                    Set<String> selection = currentSelection();
                    if (selection.contains(app.packageName)) selection.remove(app.packageName);
                    else selection.add(app.packageName);
                    updateSelectionTexts();
                    notifyDataSetChanged();
                }
            });
            return convertView;
        }
    }

    private static final class Holder {
        final ImageView icon;
        final TextView name;
        final TextView meta;
        final TextView usage;
        final CheckBox check;

        Holder(ImageView icon, TextView name, TextView meta, TextView usage, CheckBox check) {
            this.icon = icon;
            this.name = name;
            this.meta = meta;
            this.usage = usage;
            this.check = check;
        }
    }
}
