package com.meter.ng;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

@SuppressLint({"SetTextI18n", "ClickableViewAccessibility"})
public final class DataTrackerActivity extends Activity {
    private static final int REQ_SMS = 51;

    private static final int BG = 0xFF080B09;
    private static final int PANEL = 0xFF111711;
    private static final int PANEL_2 = 0xFF0D130E;
    private static final int LINE = 0xFF243026;
    private static final int INK = 0xFFF3F1E8;
    private static final int MUTED = 0xFF8D978F;
    private static final int MUTED_2 = 0xFF626C65;
    private static final int LIME = 0xFFC6FF4A;
    private static final int AMBER = 0xFFFFB84D;

    private static final int SANS = 0;
    private static final int MONO = 1;
    private static final int SERIF = 2;
    private static final int CUSTOM_PERIOD = -1;

    private int periodDays = 30;
    private long customStartMillis;
    private long customEndMillis;
    private ListView listView;
    private DataAdapter adapter;
    private final List<DataUsageEntry> entries = new ArrayList<>();
    private DataReport report;
    private boolean loading;
    private boolean lastUsageAccess;
    private boolean lastSmsGranted;
    private boolean lockShown;

    private TextView totalValue;
    private TextView connectionValue;
    private TextView topValue;
    private TextView systemValue;
    private TextView hotspotValue;
    private TextView unattributedValue;
    private TextView smsValue;
    private TextView statusText;
    private TextView smsStatus;
    private TextView rangeLabel;
    private Button todayButton;
    private Button yesterdayButton;
    private Button weekButton;
    private Button monthButton;
    private Button quarterButton;
    private Button customButton;
    private Button reportButton;
    private Button smsButton;
    private Button usageButton;
    private ProgressBar progressBar;
    private EditText carrierInput;
    private Spinner unitSpinner;
    private LinearLayout smsEventsContainer;
    private Button showMoreSmsButton;
    private Button hideSmsButton;
    private int smsVisibleCount = 8;
    private int smsExpansionStep;

    private ScrollView chatScroll;
    private LinearLayout chatMessages;
    private LinearLayout assistantChips;
    private EditText chatInput;
    private Button copyLastAnswerButton;
    private String lastAssistantAnswer = "";
    private final AssistantContext assistantContext = new AssistantContext();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        lastUsageAccess = UsageReader.hasUsageAccess(this);
        lastSmsGranted = SmsReader.hasSmsPermission(this);
        buildUi();
        loadReport();
    }

    private void buildUi() {
        listView = new ListView(this);
        listView.setBackgroundColor(BG);
        listView.setDivider(new ColorDrawable(LINE));
        listView.setDividerHeight(dp(1));
        listView.setClipToPadding(false);
        listView.setPadding(0, 0, 0, dp(28));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(16), dp(18), dp(16), dp(4));

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        brandRow.addView(text("METER", LIME, 18, MONO, true));
        TextView brandNg = text("NG", LIME, 8, MONO, true);
        LinearLayout.LayoutParams ngParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ngParams.leftMargin = dp(4);
        brandRow.addView(brandNg, ngParams);
        View spacer = new View(this);
        brandRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        brandRow.addView(chip("DATA TRACKER", LIME));
        header.addView(brandRow);

        TextView title = text("What ate your data?", INK, 32, SERIF, false);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(16);
        header.addView(title, titleParams);
        header.addView(text("Mobile data history from Android's own counters, in plain English.",
                MUTED, 11, SANS, false), topMargin(8));

        HorizontalScrollView periodScroll = new HorizontalScrollView(this);
        periodScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout periodRow = new LinearLayout(this);
        periodRow.setOrientation(LinearLayout.HORIZONTAL);
        periodRow.setPadding(0, dp(16), 0, 0);
        todayButton = periodButton("Today", UsageWindow.TODAY);
        yesterdayButton = periodButton("Yesterday", UsageWindow.YESTERDAY);
        weekButton = periodButton("7 days", 7);
        monthButton = periodButton("30 days", 30);
        quarterButton = periodButton("90 days", 90);
        customButton = button("Custom", false);
        customButton.setOnClickListener(v -> chooseCustomRange());
        addPeriod(periodRow, todayButton);
        addPeriod(periodRow, yesterdayButton);
        addPeriod(periodRow, weekButton);
        addPeriod(periodRow, monthButton);
        addPeriod(periodRow, quarterButton);
        addPeriod(periodRow, customButton);
        periodScroll.addView(periodRow);
        header.addView(periodScroll);
        rangeLabel = text("", MUTED_2, 8, MONO, false);
        header.addView(rangeLabel, topMargin(6));
        updatePeriodButtons();

        LinearLayout summaryCard = card();
        summaryCard.addView(sectionTitle("Summary"));
        totalValue = statRow(summaryCard, "Mobile data in period");
        connectionValue = statRow(summaryCard, "Connection now");
        topValue = statRow(summaryCard, "Top app");
        systemValue = statRow(summaryCard, "System apps");
        hotspotValue = statRow(summaryCard, "Hotspot / tethering");
        unattributedValue = statRow(summaryCard, "Unattributed");
        smsValue = statRow(summaryCard, "SMS evidence");
        summaryCard.addView(text("The VPN blocks selected apps on Wi-Fi and mobile data.",
                MUTED_2, 8, MONO, false), topMargin(4));
        statusText = text("Reading Android counters…", MUTED, 9, MONO, false);
        summaryCard.addView(statusText, topMargin(8));
        usageButton = button("Grant usage access", true);
        usageButton.setOnClickListener(v -> BrandGuide.showGuide(this, BrandGuide.PERMISSION_USAGE,
                () -> BrandGuide.openUsageSettings(this)));
        summaryCard.addView(usageButton, topMargin(9));
        header.addView(summaryCard);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        progressBar.setIndeterminateTintList(ColorStateList.valueOf(LIME));
        progressBar.setVisibility(View.GONE);
        header.addView(progressBar, topMargin(8));
        listView.addHeaderView(header, null, false);

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(dp(16), dp(8), dp(16), dp(28));

        LinearLayout smsCard = card();
        smsCard.addView(sectionTitle("SMS evidence"));
        smsStatus = text("SMS access is needed to read carrier data messages.", MUTED, 9, MONO, false);
        smsCard.addView(smsStatus, topMargin(7));
        smsEventsContainer = new LinearLayout(this);
        smsEventsContainer.setOrientation(LinearLayout.VERTICAL);
        smsCard.addView(smsEventsContainer, topMargin(8));
        LinearLayout smsActions = new LinearLayout(this);
        smsActions.setOrientation(LinearLayout.HORIZONTAL);
        showMoreSmsButton = button("Show more SMS", false);
        hideSmsButton = button("Hide extra", false);
        showMoreSmsButton.setOnClickListener(v -> expandSms());
        hideSmsButton.setOnClickListener(v -> collapseSms());
        showMoreSmsButton.setVisibility(View.GONE);
        hideSmsButton.setVisibility(View.GONE);
        smsActions.addView(showMoreSmsButton, weighted(1, 4));
        smsActions.addView(hideSmsButton, weighted(1, 4));
        smsCard.addView(smsActions, topMargin(8));
        smsButton = button("Grant SMS access", true);
        smsButton.setOnClickListener(v -> requestSmsPermission());
        smsCard.addView(smsButton, topMargin(9));
        smsCard.addView(text("Messages are parsed on this device. Full messages are not stored or uploaded.",
                MUTED_2, 8, MONO, false), topMargin(9));
        footer.addView(smsCard);

        LinearLayout carrierCard = card();
        carrierCard.addView(sectionTitle("Compare with your carrier"));
        carrierCard.addView(text("Enter the mobile data total from your carrier app or dashboard. This is the only way to check for a gap.",
                MUTED, 10, SANS, false), topMargin(7));
        LinearLayout carrierRow = new LinearLayout(this);
        carrierRow.setOrientation(LinearLayout.HORIZONTAL);
        carrierRow.setGravity(Gravity.CENTER_VERTICAL);
        carrierInput = new EditText(this);
        carrierInput.setHint("e.g. 4.2");
        carrierInput.setHintTextColor(MUTED_2);
        carrierInput.setTextColor(INK);
        carrierInput.setTextSize(12);
        carrierInput.setTypeface(Typeface.MONOSPACE);
        carrierInput.setSingleLine(true);
        carrierInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        carrierInput.setBackground(rounded(PANEL_2, LINE));
        carrierInput.setPadding(dp(10), dp(8), dp(10), dp(8));
        carrierRow.addView(carrierInput, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        unitSpinner = new Spinner(this);
        unitSpinner.setBackground(rounded(PANEL_2, LINE));
        ArrayAdapter<String> unitAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, new String[]{"MB", "GB"}) {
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
        unitAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        unitSpinner.setAdapter(unitAdapter);
        unitSpinner.setSelection(1);
        unitSpinner.setPopupBackgroundDrawable(rounded(PANEL, LINE));
        LinearLayout.LayoutParams unitParams = new LinearLayout.LayoutParams(dp(84),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        unitParams.leftMargin = dp(8);
        carrierRow.addView(unitSpinner, unitParams);
        carrierCard.addView(carrierRow, topMargin(10));
        carrierCard.addView(text("Leave this blank if you do not have the carrier total.",
                MUTED_2, 8, MONO, false), topMargin(7));
        footer.addView(carrierCard);

        LinearLayout reportCard = card();
        reportCard.addView(sectionTitle("Plain-English report"));
        reportCard.addView(text("See whether your own app use explains the data, or whether there is a gap worth raising with your carrier.",
                MUTED, 10, SANS, false), topMargin(7));
        reportButton = button("Generate report", true);
        reportButton.setOnClickListener(v -> generateReport());
        reportCard.addView(reportButton, topMargin(11));
        reportCard.addView(text("The report uses Android counters, the hotspot bucket when available, and parsed SMS evidence. It cannot prove carrier overbilling.",
                MUTED_2, 8, MONO, false), topMargin(9));
        footer.addView(reportCard);

        LinearLayout assistantCard = card();
        assistantCard.addView(sectionTitle("Data assistant"));
        assistantCard.addView(text("Ask about this report, carrier access, app spikes, background use, hotspot, or SMS evidence.",
                MUTED, 10, SANS, false), topMargin(7));

        chatScroll = new ScrollView(this);
        LinearLayout.LayoutParams chatScrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(220));
        chatScrollParams.topMargin = dp(10);
        chatScroll.setLayoutParams(chatScrollParams);
        chatMessages = new LinearLayout(this);
        chatMessages.setOrientation(LinearLayout.VERTICAL);
        chatScroll.addView(chatMessages);
        chatScroll.setVerticalScrollBarEnabled(true);
        chatScroll.setFillViewport(false);
        chatScroll.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                if (listView != null) listView.requestDisallowInterceptTouchEvent(true);
                if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (listView != null) listView.requestDisallowInterceptTouchEvent(false);
                if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });
        assistantCard.addView(chatScroll);

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        assistantChips = new LinearLayout(this);
        assistantChips.setOrientation(LinearLayout.HORIZONTAL);
        chipScroll.addView(assistantChips);
        assistantCard.addView(chipScroll, topMargin(8));

        LinearLayout chatRow = new LinearLayout(this);
        chatRow.setOrientation(LinearLayout.HORIZONTAL);
        chatRow.setGravity(Gravity.CENTER_VERTICAL);
        chatInput = new EditText(this);
        chatInput.setHint("Ask about this report…");
        chatInput.setHintTextColor(MUTED_2);
        chatInput.setTextColor(INK);
        chatInput.setTextSize(11);
        chatInput.setTypeface(Typeface.MONOSPACE);
        chatInput.setSingleLine(true);
        chatInput.setInputType(InputType.TYPE_CLASS_TEXT);
        chatInput.setBackground(rounded(PANEL_2, LINE));
        chatInput.setPadding(dp(10), dp(8), dp(10), dp(8));
        chatRow.addView(chatInput, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button askButton = button("Ask", true);
        askButton.setOnClickListener(v -> {
            String question = chatInput.getText().toString();
            chatInput.setText("");
            askAssistant(question);
        });
        LinearLayout.LayoutParams askParams = new LinearLayout.LayoutParams(
                dp(64), ViewGroup.LayoutParams.WRAP_CONTENT);
        askParams.leftMargin = dp(8);
        chatRow.addView(askButton, askParams);
        assistantCard.addView(chatRow, topMargin(8));

        copyLastAnswerButton = button("Copy last answer", false);
        copyLastAnswerButton.setOnClickListener(v -> copyLastAssistantAnswer());
        assistantCard.addView(copyLastAnswerButton, topMargin(7));
        assistantCard.addView(text("Local assistant. It uses this report and Android counters. It cannot see your carrier bill.",
                MUTED_2, 8, MONO, false), topMargin(8));
        footer.addView(assistantCard);
        footer.addView(contactCard());

        listView.addFooterView(footer, null, false);
        adapter = new DataAdapter();
        listView.setAdapter(adapter);
        setContentView(listView);
        addAssistantMessage("Ask me about this report. Try carrier access, copy carrier details, top apps, spikes in an app, background use, hotspot, SMS evidence, or accuracy.");
        buildAssistantChips();
    }

    private Button periodButton(String label, int days) {
        Button button = button(label, false);
        button.setOnClickListener(v -> {
            periodDays = days;
            updatePeriodButtons();
            loadReport();
        });
        return button;
    }

    private void addPeriod(LinearLayout row, Button button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.rightMargin = dp(6);
        row.addView(button, params);
    }

    private void updatePeriodButtons() {
        stylePeriod(todayButton, periodDays == UsageWindow.TODAY);
        stylePeriod(yesterdayButton, periodDays == UsageWindow.YESTERDAY);
        stylePeriod(weekButton, periodDays == 7);
        stylePeriod(monthButton, periodDays == 30);
        stylePeriod(quarterButton, periodDays == 90);
        stylePeriod(customButton, periodDays == CUSTOM_PERIOD);
        if (rangeLabel != null) {
            if (periodDays == CUSTOM_PERIOD && customEndMillis > customStartMillis) {
                rangeLabel.setText("Custom range: " + date(customStartMillis)
                        + " – " + date(customEndMillis - 1));
            } else {
                rangeLabel.setText("");
            }
        }
    }

    private void chooseCustomRange() {
        long now = System.currentTimeMillis();
        long base = customStartMillis > 0 ? customStartMillis : UsageWindow.startOfDay(now, 6);
        int[] startDate = UsageWindow.lagosDate(base);
        DatePickerDialog startPicker = new DatePickerDialog(this,
                (view, year, month, day) -> {
                    final long chosenStart = UsageWindow.atStartOfDay(year, month + 1, day);
                    long endBase = customEndMillis > 0 ? customEndMillis - 1 : now;
                    int[] endDate = UsageWindow.lagosDate(endBase);
                    DatePickerDialog endPicker = new DatePickerDialog(this,
                            (view2, year2, month2, day2) -> {
                                long start = chosenStart;
                                long end = UsageWindow.nextDay(
                                        UsageWindow.atStartOfDay(year2, month2 + 1, day2));
                                if (end <= start) {
                                    long swap = start;
                                    start = UsageWindow.atStartOfDay(year2, month2 + 1, day2);
                                    end = UsageWindow.nextDay(swap);
                                }
                                customStartMillis = start;
                                customEndMillis = end;
                                periodDays = CUSTOM_PERIOD;
                                updatePeriodButtons();
                                loadReport();
                            }, endDate[0], endDate[1] - 1, endDate[2]);
                    endPicker.setTitle("End date");
                    endPicker.show();
                }, startDate[0], startDate[1] - 1, startDate[2]);
        startPicker.setTitle("Start date");
        startPicker.show();
    }

    private void stylePeriod(Button button, boolean active) {
        if (button == null) return;
        button.setTextColor(active ? BG : INK);
        button.setBackground(active ? rounded(LIME, Color.TRANSPARENT) : rounded(Color.TRANSPARENT, LINE));
    }

    private void loadReport() {
        if (loading) return;
        loading = true;
        progressBar.setVisibility(View.VISIBLE);
        statusText.setText("Reading Android counters and carrier messages…");
        new Thread(() -> {
            DataReport loaded = periodDays == CUSTOM_PERIOD
                    ? DataUsageRepository.collectRange(this, customStartMillis, customEndMillis)
                    : DataUsageRepository.collect(this, periodDays);
            runOnUiThread(() -> {
                report = loaded;
                entries.clear();
                entries.addAll(loaded.entries);
                smsVisibleCount = 8;
                smsExpansionStep = 0;
                adapter.notifyDataSetChanged();
                loading = false;
                progressBar.setVisibility(View.GONE);
                lastUsageAccess = loaded.usageGranted;
                lastSmsGranted = loaded.smsGranted;
                updateSummary();
                buildAssistantChips();
            });
        }, "meter-data-tracker").start();
    }

    private void updateSummary() {
        if (report == null) return;
        totalValue.setText(UsageReader.formatBytes(report.deviceTotalBytes));
        if (connectionValue != null) connectionValue.setText(ConnectionInfo.label(this));
        DataUsageEntry top = report.topApp();
        topValue.setText(top == null ? "—" : top.label + "\n" + UsageReader.formatBytes(top.bytes));
        systemValue.setText(UsageReader.formatBytes(report.systemBytes));
        hotspotValue.setText(report.hotspotBytes > 0
                ? UsageReader.formatBytes(report.hotspotBytes) : "None reported");
        unattributedValue.setText(report.unattributedBytes > 0
                ? UsageReader.formatBytes(report.unattributedBytes) : "None");
        smsValue.setText(report.smsGranted
                ? report.smsEvents.size() + " messages" : "SMS not granted");
        usageButton.setVisibility(report.usageGranted ? View.GONE : View.VISIBLE);
        statusText.setText(report.usageGranted
                ? "Counts come from Android's per-app mobile statistics. They can differ from the carrier bill."
                : "Usage access is required to read per-app history.");
        updateSmsSection();
        adapter.notifyDataSetChanged();
    }

    private void updateSmsSection() {
        if (smsEventsContainer == null) return;
        if (report == null) return;
        if (!report.smsGranted) {
            smsStatus.setText("SMS access was not granted. The report will not include data-purchase messages.");
            smsButton.setVisibility(View.VISIBLE);
            showMoreSmsButton.setVisibility(View.GONE);
            hideSmsButton.setVisibility(View.GONE);
            smsEventsContainer.removeAllViews();
            return;
        }
        smsButton.setVisibility(View.GONE);
        if (report.smsEvents.isEmpty()) {
            smsStatus.setText("No data-related messages found in the last 90 days.");
            showMoreSmsButton.setVisibility(View.GONE);
            hideSmsButton.setVisibility(View.GONE);
            smsEventsContainer.removeAllViews();
            return;
        }
        smsStatus.setText("Parsed on this device. Full messages are not stored.");
        renderSmsEvents();
    }

    private void renderSmsEvents() {
        if (smsEventsContainer == null || report == null) return;
        smsEventsContainer.removeAllViews();
        int total = report.smsEvents.size();
        int count = Math.min(total, Math.max(8, smsVisibleCount));
        for (int index = 0; index < count; index++) {
            SmsDataEvent event = report.smsEvents.get(index);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, dp(7), 0, dp(7));
            String kindLabel;
            int headingColor;
            switch (event.kind) {
                case PURCHASE:
                    kindLabel = UsageReader.formatBytes(event.amountMB * 1024L * 1024L) + " · purchase";
                    headingColor = LIME;
                    break;
                case BALANCE:
                    kindLabel = UsageReader.formatBytes(event.amountMB * 1024L * 1024L) + " · balance";
                    headingColor = AMBER;
                    break;
                case PROMO:
                    kindLabel = "promo · not counted";
                    headingColor = MUTED_2;
                    break;
                default:
                    kindLabel = "";
                    headingColor = MUTED;
                    break;
            }
            TextView heading = text(date(event.dateMillis) + " · " + event.carrier + " · " + kindLabel,
                    headingColor, 9, MONO, true);
            TextView snippet = text(event.snippet, MUTED, 9, SANS, false);
            snippet.setMaxLines(2);
            row.addView(heading);
            row.addView(snippet);
            smsEventsContainer.addView(row);
        }
        if (total > count) {
            smsEventsContainer.addView(text("Showing " + count + " of " + total
                    + " messages. The report uses the full parsed set.", MUTED_2, 8, MONO, false));
        }
        if (total <= 8) {
            showMoreSmsButton.setVisibility(View.GONE);
            hideSmsButton.setVisibility(View.GONE);
            return;
        }
        showMoreSmsButton.setVisibility(count < total ? View.VISIBLE : View.GONE);
        hideSmsButton.setVisibility(smsExpansionStep > 0 ? View.VISIBLE : View.GONE);
        hideSmsButton.setText(count >= total ? "Hide all" : "Hide extra");
    }

    private void expandSms() {
        if (report == null || report.smsEvents.isEmpty()) return;
        int total = report.smsEvents.size();
        smsExpansionStep++;
        if (smsExpansionStep == 1) {
            smsVisibleCount = 16;
        } else if (smsExpansionStep == 2) {
            smsVisibleCount = 40;
        } else {
            smsVisibleCount = Math.min(total, smsVisibleCount * 2);
        }
        smsVisibleCount = Math.min(total, smsVisibleCount);
        renderSmsEvents();
    }

    private void collapseSms() {
        smsVisibleCount = 8;
        smsExpansionStep = 0;
        renderSmsEvents();
    }

    private void askAssistant(String question) {
        String trimmed = question == null ? "" : question.trim();
        if (trimmed.isEmpty()) return;
        addChatMessage(true, trimmed);
        if (report == null) {
            addAssistantMessage("Wait for the scan to finish, then ask again.");
            return;
        }
        assistantContext.hasReport = true;
        if (assistantContext.lastCarrier == null) {
            assistantContext.lastCarrier = DataAssistant.detectCarrier(report.smsEvents);
        }
        AssistantRouter.Route route = AssistantRouter.route(trimmed, assistantContext);
        if (route.carrier != null) assistantContext.lastCarrier = route.carrier;
        if (route.appName != null) assistantContext.lastApp = route.appName;
        assistantContext.lastTopic = route.intent.name();
        if (route.intent == AssistantIntent.BUNDLE_FINISHED) {
            assistantContext.lastBundleMB = route.amountMB > 0
                    ? route.amountMB : assistantContext.lastBundleMB;
            assistantContext.lastBundleSocial = route.social || assistantContext.lastBundleSocial;
        }

        switch (route.intent) {
            case INVESTIGATE_PURCHASE:
                investigatePurchase(route);
                break;
            case CUSTOM_RANGE_HELP:
                addAssistantMessage(DataAssistant.customRangeHelp());
                break;
            case BUNDLE_FINISHED: {
                long amount = route.amountMB > 0 ? route.amountMB : assistantContext.lastBundleMB;
                boolean social = route.social || assistantContext.lastBundleSocial;
                addAssistantMessage(DataAssistant.bundleFinished(report, amount, social));
                break;
            }
            case SOCIAL_BUNDLE:
                addAssistantMessage(DataAssistant.socialBundle());
                break;
            case CARRIER_CONTACT: {
                String carrier = route.carrier != null ? route.carrier
                        : DataAssistant.detectCarrier(report.smsEvents);
                if (carrier != null) assistantContext.lastCarrier = carrier;
                addAssistantMessage(DataAssistant.carrierContact(carrier));
                break;
            }
            case TRACKER_DIRECTIONS:
                addAssistantMessage(DataAssistant.trackerDirections(report));
                break;
            case CARRIER_ACCESS: {
                String carrier = route.carrier != null ? route.carrier
                        : DataAssistant.detectCarrier(report.smsEvents);
                if (carrier != null) assistantContext.lastCarrier = carrier;
                addAssistantMessage(DataAssistant.carrierInstructions(carrier));
                break;
            }
            case COPY_STEPS:
                addAssistantMessage(DataAssistant.copySteps());
                break;
            case APP_TIMELINE: {
                DataUsageEntry app = findAppByName(route.appName);
                if (app != null) {
                    loadTimeline(app);
                } else {
                    addAssistantMessage(DataAssistant.backgroundHelp());
                }
                break;
            }
            case BACKGROUND_HELP:
                addAssistantMessage(DataAssistant.backgroundHelp());
                break;
            case APP_SUMMARY: {
                DataUsageEntry app = findAppByName(route.appName);
                addAssistantMessage(app == null
                        ? DataAssistant.unknown()
                        : DataAssistant.appSummary(app, report.deviceTotalBytes));
                break;
            }
            case TOP_APPS:
                addAssistantMessage(topAppsAnswer());
                break;
            case ACCURACY:
                addAssistantMessage(DataAssistant.accuracy());
                break;
            case UNATTRIBUTED:
                addAssistantMessage(DataAssistant.unattributed());
                break;
            case HOTSPOT:
                addAssistantMessage(DataAssistant.hotspot());
                break;
            case SMS_HELP:
                addAssistantMessage(DataAssistant.smsHelp());
                break;
            case REDUCE_DATA:
                addAssistantMessage(DataAssistant.reduceData());
                break;
            case BLOCK_HELP:
                addAssistantMessage(DataAssistant.blockInstructions());
                break;
            case CARRIER_DRAIN:
                addAssistantMessage(DataAssistant.carrierDrain());
                break;
            case REPORT_HELP:
                addAssistantMessage(DataAssistant.reportHelp());
                break;
            case SELF_USE:
                addAssistantMessage(DataAssistant.selfUseAnswer(report));
                break;
            case HELP:
                addAssistantMessage(DataAssistant.help());
                break;
            case UNKNOWN:
            default:
                addAssistantMessage(DataAssistant.unknown());
                break;
        }
    }

    private void investigatePurchase(AssistantRouter.Route route) {
        addAssistantMessage("Checking the purchase message and the phone's data timeline. This runs on this phone.");
        final DataReport current = report;
        final long now = System.currentTimeMillis();
        new Thread(() -> {
            PurchaseInvestigator.Plan plan = PurchaseInvestigator.plan(
                    current == null ? null : current.smsEvents,
                    route.carrier, route.amountNaira, route.amountMB,
                    route.targetDayStartMillis, route.nextMorning, now);
            DataReport window = DataUsageRepository.collectRange(this,
                    plan.startMillis, plan.endMillis);
            String text = PurchaseReportWriter.build(plan, window);
            runOnUiThread(() -> addAssistantMessage(text));
        }, "meter-assistant-purchase").start();
    }

    private DataUsageEntry findAppByName(String label) {
        if (label == null) return null;
        for (DataUsageEntry entry : report.entries) {
            if (label.equalsIgnoreCase(entry.label)) return entry;
        }
        for (DataUsageEntry entry : report.entries) {
            if (entry.packageName != null && label.equalsIgnoreCase(entry.packageName)) return entry;
        }
        return null;
    }

    private String topAppsAnswer() {
        if (report == null || report.entries.isEmpty()) {
            return "I do not have app history yet. Grant Usage Access and run the scan again.";
        }
        StringBuilder out = new StringBuilder("The top apps in this period were:\n");
        int rank = 1;
        for (DataUsageEntry entry : report.entries) {
            if (entry.uid < 0 || entry.bytes <= 0) continue;
            if (rank > 5) break;
            out.append(rank).append(". ").append(entry.label).append(" used ")
                    .append(UsageReader.formatBytes(entry.bytes)).append(" (")
                    .append(percent(entry.bytes, report.deviceTotalBytes)).append("%).\n");
            rank++;
        }
        if (rank == 1) out.append("No app-level mobile data was recorded.\n");
        out.append("Ask about spikes in an app or background use in an app for a timeline.");
        return out.toString();
    }

    private void loadTimeline(DataUsageEntry app) {
        AppTimeline timeline = new AppTimeline(app.label, new ArrayList<>(), 0L, 0L,
                true, false, periodDays, app.bytes);
        addAssistantMessage(DataAssistant.timelineAnswer(timeline));
    }

    private void buildAssistantChips() {
        if (assistantChips == null) return;
        assistantChips.removeAllViews();
        assistantContext.hasReport = report != null;
        assistantContext.appNames.clear();
        if (report != null) {
            for (DataUsageEntry entry : report.entries) {
                if (entry.uid >= 0 && entry.bytes > 0) assistantContext.appNames.add(entry.label);
            }
        }
        addChip("Check a purchase", "Help me track a purchase from yesterday and tell me if it adds up.");
        addChip("Custom range", "How do I get a report for a custom date range?");
        addChip("Carrier access", "How do I check my carrier data balance?");
        addChip("Copy carrier steps", "How do I copy my carrier details?");
        addChip("Top apps", "What apps used the most data?");
        addChip("Accuracy", "How accurate is this report?");
        addChip("Background use", "How do I check background data use?");
        addChip("Hotspot", "How is hotspot data counted?");
        addChip("SMS help", "How does SMS evidence work?");
        addChip("Reduce data", "How can I reduce my data use?");
        addChip("MTN", "How do I check MTN data balance?");
        addChip("Airtel", "How do I check Airtel data balance?");
        addChip("Glo", "How do I check Glo data balance?");
        addChip("9mobile", "How do I check 9mobile data balance?");
        if (report != null) {
            int count = 0;
            for (DataUsageEntry entry : report.entries) {
                if (entry.uid < 0 || entry.bytes <= 0) continue;
                if (count >= 3) break;
                addChip("Spikes in " + entry.label, "What times did " + entry.label + " spike?");
                addChip("Background in " + entry.label, "Did " + entry.label + " use data in the background?");
                count++;
            }
        }
    }

    private void addChip(String label, String question) {
        Button chip = button(label, false);
        chip.setTextSize(8);
        chip.setPadding(dp(8), dp(5), dp(8), dp(5));
        chip.setOnClickListener(v -> askAssistant(question));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.rightMargin = dp(6);
        assistantChips.addView(chip, params);
    }

    private void addAssistantMessage(String message) {
        addChatMessage(false, message);
    }

    private void addChatMessage(boolean user, String message) {
        if (chatMessages == null) return;
        boolean nearBottom = isChatNearBottom();
        LinearLayout bubble = new LinearLayout(this);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setPadding(dp(10), dp(8), dp(10), dp(8));
        bubble.setBackground(rounded(user ? 0x1FC6FF4A : PANEL_2, user ? LIME : LINE));
        TextView who = text(user ? "You" : "Assistant", user ? LIME : MUTED_2, 7, MONO, true);
        TextView body = text(message, INK, 10, SANS, false);
        body.setLineSpacing(dp(1), 1f);
        bubble.addView(who);
        bubble.addView(body);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(6);
        chatMessages.addView(bubble, params);
        if (!user) lastAssistantAnswer = message;
        if (chatScroll != null && (user || nearBottom)) {
            chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
        }
    }

    private boolean isChatNearBottom() {
        if (chatScroll == null) return true;
        View child = chatScroll.getChildAt(0);
        if (child == null) return true;
        int maxScroll = Math.max(0, child.getHeight() - chatScroll.getHeight());
        return chatScroll.getScrollY() >= maxScroll - dp(32);
    }

    private void copyLastAssistantAnswer() {
        if (lastAssistantAnswer == null || lastAssistantAnswer.isEmpty()) {
            toast("Ask the assistant something first.");
            return;
        }
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager != null) {
            manager.setPrimaryClip(ClipData.newPlainText("Meter NG assistant answer", lastAssistantAnswer));
        }
        toast("Last answer copied.");
    }

    private boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle)) return true;
        }
        return false;
    }

    private int percent(long part, long total) {
        if (total <= 0) return 0;
        return Math.round(part * 100f / total);
    }

    private void generateReport() {
        if (report == null) {
            toast("Wait for the scan to finish.");
            return;
        }
        long carrierBytes = parseCarrierBytes();
        if (carrierBytes < 0) return;
        String text = ReportWriter.build(report, carrierBytes);
        showReport(text);
    }

    private long parseCarrierBytes() {
        String raw = carrierInput.getText().toString().trim();
        if (raw.isEmpty()) return 0L;
        try {
            double value = Double.parseDouble(raw.replace(",", ""));
            if (value <= 0) return 0L;
            String unit = String.valueOf(unitSpinner.getSelectedItem());
            if ("GB".equals(unit)) return Math.round(value * 1024d * 1024d * 1024d);
            return Math.round(value * 1024d * 1024d);
        } catch (NumberFormatException error) {
            toast("Enter a valid carrier total, or leave it blank.");
            return -1L;
        }
    }

    private void showReport(String reportText) {
        ScrollView scroll = new ScrollView(this);
        TextView body = text(reportText, INK, 12, SANS, false);
        body.setPadding(dp(18), dp(8), dp(18), dp(20));
        body.setLineSpacing(dp(2), 1f);
        scroll.addView(body);
        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Your data report")
                .setView(scroll)
                .setPositiveButton("Close", null)
                .setNeutralButton("Copy report", (d, which) -> copyReport(reportText))
                .create();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    Math.round(getResources().getDisplayMetrics().widthPixels * 0.94f),
                    Math.round(getResources().getDisplayMetrics().heightPixels * 0.82f)
            );
        }
    }

    private void copyReport(String reportText) {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager != null) manager.setPrimaryClip(ClipData.newPlainText("Meter NG data report", reportText));
        toast("Report copied.");
    }

    private void requestSmsPermission() {
        requestPermissions(new String[]{Manifest.permission.READ_SMS}, REQ_SMS);
    }

    @Override
    protected void onResume() {
        super.onResume();
        UsageLimiter.startSession(this);
        if (UserIdentity.termsAccepted(this) && UsageLimiter.isLocked(this)) {
            showUsageLock();
            return;
        }
        if (connectionValue != null) connectionValue.setText(ConnectionInfo.label(this));
        if (report == null) return;
        boolean usage = UsageReader.hasUsageAccess(this);
        boolean sms = SmsReader.hasSmsPermission(this);
        if (usage != lastUsageAccess || sms != lastSmsGranted) {
            lastUsageAccess = usage;
            lastSmsGranted = sms;
            loadReport();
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
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_SMS) loadReport();
    }

    private void styleSpinner(TextView view) {
        view.setTextColor(INK);
        view.setTextSize(11);
        view.setTypeface(Typeface.MONOSPACE);
        view.setPadding(dp(2), dp(4), dp(2), dp(4));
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

    private TextView chip(String value, int color) {
        TextView chip = text(value, color, 7, MONO, true);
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
        button.setTextSize(10);
        button.setTypeface(Typeface.MONOSPACE);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(40));
        button.setMinWidth(0);
        button.setPadding(dp(8), dp(7), dp(8), dp(7));
        button.setStateListAnimator(null);
        button.setTextColor(primary ? BG : INK);
        button.setBackground(primary ? rounded(LIME, Color.TRANSPARENT) : rounded(Color.TRANSPARENT, LINE));
        return button;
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

    private LinearLayout.LayoutParams weighted(int weight, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        params.leftMargin = dp(margin);
        params.rightMargin = dp(margin);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String date(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("d MMMM yyyy", Locale.UK);
        format.setTimeZone(UsageWindow.LAGOS);
        return format.format(new Date(millis));
    }

    private LinearLayout contactCard() {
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
        final TextView brandLine = text("Phone brand: " + BrandGuide.brandLabel(this) + " · Change",
                LIME, 9, MONO, true);
        brandLine.setOnClickListener(v -> BrandGuide.showBrandPicker(this, () ->
                brandLine.setText("Phone brand: " + BrandGuide.brandLabel(this) + " · Change")));
        card.addView(brandLine, topMargin(8));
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
        return card;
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

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private final class DataAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return entries.size();
        }

        @Override
        public DataUsageEntry getItem(int position) {
            return entries.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Holder holder;
            if (convertView == null) {
                LinearLayout row = new LinearLayout(DataTrackerActivity.this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(dp(16), dp(10), dp(16), dp(10));

                LinearLayout top = new LinearLayout(DataTrackerActivity.this);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);

                TextView rank = text("", MUTED_2, 9, MONO, true);
                rank.setWidth(dp(24));
                ImageView icon = new ImageView(DataTrackerActivity.this);
                LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(34), dp(34));
                icon.setLayoutParams(iconParams);
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);

                LinearLayout texts = new LinearLayout(DataTrackerActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(10), 0, dp(8), 0);
                texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                TextView name = text("", INK, 14, SANS, true);
                TextView meta = text("", MUTED_2, 8, MONO, false);
                meta.setSingleLine(true);
                texts.addView(name);
                texts.addView(meta);

                LinearLayout numbers = new LinearLayout(DataTrackerActivity.this);
                numbers.setOrientation(LinearLayout.VERTICAL);
                numbers.setGravity(Gravity.END);
                TextView amount = text("", LIME, 10, MONO, true);
                amount.setGravity(Gravity.END);
                TextView percent = text("", MUTED, 8, MONO, false);
                percent.setGravity(Gravity.END);
                numbers.addView(amount);
                numbers.addView(percent);

                top.addView(rank);
                top.addView(icon);
                top.addView(texts);
                top.addView(numbers);

                ProgressBar bar = new ProgressBar(DataTrackerActivity.this, null,
                        android.R.attr.progressBarStyleHorizontal);
                bar.setMax(1000);
                bar.setProgressTintList(ColorStateList.valueOf(LIME));
                bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x1AFFFFFF));
                LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
                barParams.topMargin = dp(7);
                barParams.leftMargin = dp(68);
                bar.setLayoutParams(barParams);

                row.addView(top);
                row.addView(bar);
                holder = new Holder(rank, icon, name, meta, amount, percent, bar);
                row.setTag(holder);
                convertView = row;
            } else {
                holder = (Holder) convertView.getTag();
            }

            DataUsageEntry entry = entries.get(position);
            holder.rank.setText(String.valueOf(position + 1));
            holder.name.setText(entry.label);
            holder.meta.setText(entry.category + (entry.packageName != null
                    && !entry.packageName.startsWith("uid:") ? " · " + entry.packageName : ""));
            holder.amount.setText(UsageReader.formatBytes(entry.bytes));
            long total = report == null ? 0 : report.deviceTotalBytes;
            int pct = total <= 0 ? 0 : Math.round(entry.bytes * 100f / total);
            holder.percent.setText(pct + "%");
            holder.bar.setProgress(Math.min(1000, pct * 10));
            if (entry.icon != null) holder.icon.setImageDrawable(entry.icon);
            else if (entry.isHotspot()) holder.icon.setImageResource(android.R.drawable.ic_menu_share);
            else if (entry.isUnattributed()) holder.icon.setImageResource(android.R.drawable.ic_menu_help);
            else if (entry.isRemoved()) holder.icon.setImageResource(android.R.drawable.ic_menu_delete);
            else holder.icon.setImageResource(android.R.drawable.sym_def_app_icon);
            int nameColor = entry.isHotspot() ? AMBER : entry.isUnattributed() ? MUTED : INK;
            holder.name.setTextColor(nameColor);
            return convertView;
        }
    }

    private static final class Holder {
        final TextView rank;
        final ImageView icon;
        final TextView name;
        final TextView meta;
        final TextView amount;
        final TextView percent;
        final ProgressBar bar;

        Holder(TextView rank, ImageView icon, TextView name, TextView meta,
               TextView amount, TextView percent, ProgressBar bar) {
            this.rank = rank;
            this.icon = icon;
            this.name = name;
            this.meta = meta;
            this.amount = amount;
            this.percent = percent;
            this.bar = bar;
        }
    }
}
