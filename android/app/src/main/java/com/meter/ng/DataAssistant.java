package com.meter.ng;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class DataAssistant {
    private DataAssistant() {
    }

    public static String bundleFinished(DataReport report, long amountMB, boolean social) {
        StringBuilder out = new StringBuilder();
        if (amountMB > 0) {
            out.append("You mentioned ").append(UsageReader.formatBytes(amountMB * 1024L * 1024L))
                    .append(" of data");
            if (social) out.append(", including a social bundle");
            out.append(". ");
        }
        out.append("Let's check where it went.\n\n");
        out.append("1. Open Data tracker and choose Today. If the bundle finished within 24 hours, Today is the right view.\n");
        out.append("2. Read the Summary: total, top app, system apps, hotspot, and unattributed traffic.\n");
        out.append("3. Scroll the app list. Every app with mobile data is ranked.\n");
        if (social) {
            out.append("4. A social bundle usually covers only the social apps listed in the bundle terms. "
                    + "Links, video calls, status media, and other apps can use your main data. "
                    + "Check the bundle SMS and compare the social app usage with the main data usage.\n");
        } else {
            out.append("4. Open SMS evidence for the bundle rules and the latest balance message.\n");
        }
        out.append("5. Enter the carrier total in Compare with your carrier. Choose MB or GB.\n");
        out.append("6. Tap Generate report. If the phone total is much lower than the bundle total, ask the carrier for an itemized data record.\n");
        DataUsageEntry top = report == null ? null : report.topApp();
        if (top != null) {
            out.append("\nThe top app in the current report is ").append(top.label)
                    .append(" at ").append(UsageReader.formatBytes(top.bytes)).append(". ")
                    .append("Ask me about spikes in ").append(top.label)
                    .append(" or background use in ").append(top.label).append(".");
        }
        return out.toString();
    }

    public static String carrierContact(String carrier) {
        String name = carrier == null ? "your carrier" : carrier;
        String app;
        if ("MTN".equalsIgnoreCase(carrier)) app = "MyMTN NG";
        else if ("Airtel".equalsIgnoreCase(carrier)) app = "Airtel Thanks";
        else if ("Glo".equalsIgnoreCase(carrier)) app = "Glo Café";
        else if ("9mobile".equalsIgnoreCase(carrier)) app = "the 9mobile self-service app";
        else app = "the carrier app";
        return "For " + name + ", dial 300 from your line. "
                + "This is the NCC unified customer care code for MTN, Airtel, Glo, and 9mobile. "
                + "If 300 fails, use " + app + " or the legacy number: MTN 180, Airtel 111, Glo 121, 9mobile 200. "
                + "Numbers can change, so check the carrier app if a number fails.\n\n"
                + "Ask for an itemized data usage record for the dates. "
                + "Give your phone number, the bundle amount, and the dates. Ask for a reference number. "
                + "If you do not know your SIM, tell me MTN, Airtel, Glo, or 9mobile and I will narrow it down.";
    }

    public static String trackerDirections(DataReport report) {
        StringBuilder out = new StringBuilder("Use the Data tracker in this order:\n\n");
        out.append("1. Choose Today for a bundle that finished within 24 hours. Use 7, 30, or 90 days for a longer view.\n");
        out.append("2. Read the Summary: total mobile data, top app, system apps, hotspot, and unattributed traffic.\n");
        out.append("3. Scroll the app list. Every app with mobile data is ranked by amount.\n");
        out.append("4. Open SMS evidence. Use Show more SMS to expand the list.\n");
        out.append("5. Enter the carrier total in Compare with your carrier. Choose MB or GB.\n");
        out.append("6. Tap Generate report.\n");
        out.append("7. Ask me about a specific app for spike times and background use.\n");
        DataUsageEntry top = report == null ? null : report.topApp();
        if (top != null) {
            out.append("\nIn this report, the top app is ").append(top.label)
                    .append(" at ").append(UsageReader.formatBytes(top.bytes)).append(".");
        }
        return out.toString();
    }

    public static String socialBundle() {
        return "A social bundle usually covers only the social apps listed in the bundle terms. "
                + "WhatsApp text may be covered, but links, video calls, status media, and other apps can use your main data. "
                + "Check the bundle SMS or the carrier app for the exact rules. "
                + "Then use Data tracker to compare the social app usage with the main data usage. "
                + "If the social bundle finished fast, ask me about background use in the social app.";
    }

    public static String backgroundHelp() {
        return "Android can give a rough foreground/background estimate from app-use events, "
                + "but it is not reliable: network buckets are wide and data arrives in bursts. "
                + "Meter NG will not label an app as background-heavy from that. "
                + "Use the app total and the day-by-day top-app share in the report.";
    }

    public static String selfUseAnswer(DataReport report) {
        StringBuilder out = new StringBuilder("Your phone shows what transferred data, not what you intended. ");
        if (report != null) {
            out.append("The phone recorded ").append(UsageReader.formatBytes(report.deviceTotalBytes))
                    .append(" in this period. ");
            DataUsageEntry top = report.topApp();
            if (top != null) {
                out.append("The top app is ").append(top.label).append(" at ")
                        .append(UsageReader.formatBytes(top.bytes)).append(". ");
            }
        }
        out.append("If the top apps match your normal habits, your own app use explains most of the total. ");
        out.append("If the phone total is much lower than the carrier total, ask for an itemized record. ");
        out.append("Generate the report to see both totals side by side.");
        return out.toString();
    }

    public static String unknown() {
        return "I’m not sure I understood. I can help with using the Data tracker, carrier access, "
                + "contacting the carrier, social bundles, top apps, app totals, background-use limits, hotspot, "
                + "SMS evidence, accuracy, blocking, reducing data, checking a purchase "
                + "(give the date, carrier, and price or bundle), and custom date ranges. "
                + "Tell me the app name or carrier, or tap a quick question. I won’t guess.";
    }

    public static String carrierInstructions(String carrier) {
        String app;
        if ("MTN".equalsIgnoreCase(carrier)) {
            app = "Open the MyMTN NG app, or dial *323#.";
        } else if ("Airtel".equalsIgnoreCase(carrier)) {
            app = "Open the Airtel Thanks app, or dial *323#.";
        } else if ("Glo".equalsIgnoreCase(carrier)) {
            app = "Open the Glo Café app, or dial *323#.";
        } else if ("9mobile".equalsIgnoreCase(carrier)) {
            app = "Open the 9mobile self-service app, or dial *323#.";
        } else {
            app = "The NCC unified data balance code is *323# on MTN, Airtel, Glo, and 9mobile. "
                    + "The carrier apps are MyMTN NG, Airtel Thanks, Glo Café, and the 9mobile self-service app.";
        }
        return app + " " + copySteps()
                + " USSD codes can change. If *323# fails, use the carrier app or call customer care.";
    }

    public static String copySteps() {
        return "To copy the carrier details: open the carrier app or dial *323#. "
                + "Copy the data balance or usage figure. Return to Meter NG. "
                + "Paste the number into Compare with your carrier. Choose MB or GB. Tap Generate report.";
    }

    public static String carrierList() {
        return "MTN uses MyMTN NG. Airtel uses Airtel Thanks. Glo uses Glo Café. "
                + "9mobile uses its self-service app. The unified data balance code is *323# on all four networks.";
    }

    public static String accuracy() {
        return "The tracker uses Android's own per-app network counters. "
                + "They can differ from the carrier bill because of shared UIDs, rounding, background overhead, and delayed reporting. "
                + "Treat the report as evidence, not a bill.";
    }

    public static String unattributed() {
        return "Unattributed traffic is the gap between the phone total and the sum of app and hotspot buckets. "
                + "It can be system traffic, carrier overhead, shared UIDs, or data Android could not assign to an app.";
    }

    public static String hotspot() {
        return "Hotspot or tethering data appears when Android exposes a tethering bucket. "
                + "Some devices include tethering under system or unattributed traffic instead. "
                + "If you tether often, compare the phone total with your carrier total.";
    }

    public static String smsHelp() {
        return "SMS evidence is parsed on this phone. I look for messages with data keywords and amounts. "
                + "Messages may be offers, bonuses, or purchases. "
                + "Some devices restrict SMS reads to the default messaging app. "
                + "Meter NG does not upload or store full messages.";
    }

    public static String reduceData() {
        return "To reduce data: restrict background data for the top apps, lower video quality, use Wi-Fi when you can, "
                + "and use Saver lane to allow only the apps you need. "
                + "Check the Data tracker after a day to see which apps grew.";
    }

    public static String blockInstructions() {
        return "Use Focus one app to allow only one app. Use Saver lane to allow a list. "
                + "Use Block selected apps to cut specific apps. Seal all blocks every app. Restore normal stops the VPN. "
                + "Opening another app during focus seals everything.";
    }

    public static String carrierDrain() {
        return "A phone cannot prove carrier overbilling. Compare the phone total with the carrier total. "
                + "If the gap is more than 5%, ask the carrier for an itemized data record for the dates. "
                + "The gap may be rounding, network overhead, or delayed reporting.";
    }

    public static String reportHelp() {
        return "Open the report card above. Enter the carrier total if you have it. Tap Generate report. "
                + "The report lists top apps, system apps, hotspot, SMS evidence, and whether there is a gap worth checking.";
    }

    public static String customRangeHelp() {
        return "In Data tracker, tap Custom right after 90 days. "
                + "Pick a start date, then an end date. Meter NG reads the phone counters for exactly that window "
                + "and builds the report from those dates. "
                + "You can choose any past date or a range of dates. For one day, pick the same start and end date. "
                + "If you choose a future date, the report says no data was used during that period.";
    }

    public static String help() {
        return "I can answer questions about carrier access, copying carrier details, top apps, app totals, "
                + "why I do not show hourly spike windows, hotspot, SMS evidence, accuracy, blocking, and reducing data. "
                + "I can also check a data purchase: tell me the date, the carrier, and the price or bundle size, "
                + "for example: on the 10th I bought a 2499 Airtel bundle, track it and tell me if it adds up. "
                + "For any date range, tap Custom in the Data tracker. "
                + "Ask about one app by name, for example: total for YouTube or background use in Chrome.";
    }

    public static String appSummary(DataUsageEntry entry, long totalBytes) {
        if (entry == null) return "I could not find that app in this report. Try another app name.";
        int share = percent(entry.bytes, totalBytes);
        return entry.label + " used " + UsageReader.formatBytes(entry.bytes)
                + ", or " + share + "% of the mobile data in this period. "
                + "Ask about " + entry.label + "'s total or background use.";
    }

    public static String timelineAnswer(AppTimeline timeline) {
        if (timeline == null) {
            return "I could not find that app in this report.";
        }
        long reported = timeline.reportedTotalBytes;
        return "The tracker's total for " + timeline.appLabel + " is "
                + UsageReader.formatBytes(reported) + ". "
                + "I am not going to show spike windows or a foreground/background split for this app. "
                + "Android's network buckets are wide, data arrives in bursts, and app-use events do not line up with them. "
                + "That makes those numbers vague and easy to misread. "
                + "Use the app total above and the day-by-day top-app share in the report.";
    }

    public static String detectCarrier(List<SmsDataEvent> events) {
        if (events == null || events.isEmpty()) return null;
        Map<String, Integer> counts = new HashMap<>();
        for (SmsDataEvent event : events) {
            String carrier = event.carrier;
            if ("MTN".equalsIgnoreCase(carrier) || "Airtel".equalsIgnoreCase(carrier)
                    || "Glo".equalsIgnoreCase(carrier) || "9mobile".equalsIgnoreCase(carrier)) {
                counts.merge(carrier, 1, Integer::sum);
            }
        }
        String best = null;
        int bestCount = 0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > bestCount) {
                best = entry.getKey();
                bestCount = entry.getValue();
            }
        }
        return best;
    }

    private static int percent(long part, long total) {
        if (total <= 0) return 0;
        return Math.round(part * 100f / total);
    }
}
