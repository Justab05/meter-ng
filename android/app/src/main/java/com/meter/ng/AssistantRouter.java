package com.meter.ng;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AssistantRouter {
    private static final Pattern AMOUNT = Pattern.compile(
            "(?i)(\\d{1,5}(?:\\.\\d+)?)\\s*(TB|GB|MB)"
    );
    private static final Pattern IT_WORD = Pattern.compile("\\bit\\b");
    private static final Pattern DATE_DMY = Pattern.compile(
            "\\b(\\d{1,2})[/-](\\d{1,2})(?:[/-](\\d{2,4}))?\\b");
    private static final Pattern DATE_ORDINAL = Pattern.compile(
            "\\b(\\d{1,2})(?:st|nd|rd|th)\\b");
    private static final Pattern DATE_DAY_MONTH = Pattern.compile(
            "\\b(\\d{1,2})\\s*(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\b");
    private static final Pattern DATE_MONTH_DAY = Pattern.compile(
            "\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\s*(\\d{1,2})\\b");
    private static final Pattern BARE_MONEY = Pattern.compile("\\b(\\d{3,5})\\b");

    private AssistantRouter() {
    }

    public static Route route(String question, AssistantContext context) {
        return route(question, context, System.currentTimeMillis());
    }

    public static Route route(String question, AssistantContext context, long now) {
        String lower = question == null ? "" : question.toLowerCase(Locale.ROOT).trim();
        String app = findApp(lower, context);
        String carrier = findCarrier(lower, context);
        Amount amount = findAmount(lower);
        boolean social = lower.contains("social");
        long targetDay = parseTargetDay(lower, now);
        long naira = findNaira(question, lower);

        if (containsAny(lower, "contact", "customer care", "complain", "dispute",
                "itemized record", "itemised record", "speak to", "reach them", "reach the",
                "what do i say", "what should i tell", "report this", "report them", "lodge",
                "call customer", "call them", "call the", "phone them")) {
            return new Route(AssistantIntent.CARRIER_CONTACT, app, carrier,
                    amount.mb, social);
        }

        boolean purchaseCue = containsAny(lower, "purchase", "bought", "buy", "recharge",
                "subscribed", "activated", "data bundle", "i did", "i got");
        boolean trackCue = containsAny(lower, "track", "confirm", "add up", "adds up",
                "what consumed", "consumed", "breakdown", "timeline", "give me a report",
                "generate a report", "report on", "verify", "check to confirm",
                "explain what", "what ate", "help me track", "where my data went",
                "how did my data");
        if (purchaseCue && trackCue && (targetDay > 0 || naira > 0 || amount.mb > 0)) {
            boolean nextMorning = containsAny(lower, "next day", "next morning",
                    "following day", "the next day", "overnight");
            long claimed = findFirstAmount(lower);
            if (claimed <= 0) claimed = amount.mb;
            return new Route(AssistantIntent.INVESTIGATE_PURCHASE, app, carrier,
                    claimed, social, targetDay, naira, nextMorning);
        }

        if (containsAny(lower, "finish", "ran out", "run out", "exhausted", "used up",
                "already gone", "gone", "disappeared", "drained fast", "lasted less",
                "less than 24", "within 24", "in 24 hours", "data gone", "data disappear",
                "why did my data", "bundle lasted")) {
            return new Route(AssistantIntent.BUNDLE_FINISHED, app, carrier,
                    amount.mb, social);
        }
        if (!lower.contains("saver")
                && containsAny(lower, "reduce", "save", "stop", "lower", "less data",
                "use less", "less usage")) {
            return new Route(AssistantIntent.REDUCE_DATA, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "spend", "myself", "my own", "did i use",
                "my data use", "was this my")) {
            return new Route(AssistantIntent.SELF_USE, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "accurate", "accuracy", "trust", "differ", "difference", "exact")) {
            return new Route(AssistantIntent.ACCURACY, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "hotspot", "tether")) {
            return new Route(AssistantIntent.HOTSPOT, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "block", "focus", "saver", "seal", "lane", "restore")) {
            return new Route(AssistantIntent.BLOCK_HELP, app, carrier,
                    amount.mb, social);
        }
        if (app != null && containsAny(lower, "spike", "times", "when", "background",
                "foreground", "openly", "at night", "while i slept", "biggest",
                "largest", "data windows")) {
            return new Route(AssistantIntent.APP_TIMELINE, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "tracker", "data tracker", "use this", "use the app",
                "where do i start", "guide me", "walk me", "what do i tap",
                "steps", "track my data", "track the data")) {
            return new Route(AssistantIntent.TRACKER_DIRECTIONS, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "background", "foreground", "openly")) {
            return new Route(AssistantIntent.BACKGROUND_HELP, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "social")) {
            return new Route(AssistantIntent.SOCIAL_BUNDLE, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "copy", "paste")) {
            return new Route(AssistantIntent.COPY_STEPS, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "custom range", "custom date", "custom period", "choose dates",
                "pick dates", "date range", "any date", "string of dates", "select dates",
                "specific dates", "between two dates", "choose a date", "pick a date")) {
            return new Route(AssistantIntent.CUSTOM_RANGE_HELP, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "report", "generate", "compare")) {
            return new Route(AssistantIntent.REPORT_HELP, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "drain", "steal", "overbill", "over bill", "provider",
                "gap", "mismatch", "total higher", "bill higher", "carrier total higher")) {
            return new Route(AssistantIntent.CARRIER_DRAIN, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "carrier", "sim", "balance", "mtn", "airtel", "glo",
                "9mobile", "323")) {
            return new Route(AssistantIntent.CARRIER_ACCESS, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "top", "most", "ate", "biggest", "largest")) {
            return new Route(AssistantIntent.TOP_APPS, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "unattributed", "unknown", "system", "not assigned",
                "not attributed", "no app")) {
            return new Route(AssistantIntent.UNATTRIBUTED, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "sms", "message", "text")) {
            return new Route(AssistantIntent.SMS_HELP, app, carrier,
                    amount.mb, social);
        }
        if (app != null) {
            return new Route(AssistantIntent.APP_SUMMARY, app, carrier,
                    amount.mb, social);
        }
        if (containsAny(lower, "help", "what can", "questions")) {
            return new Route(AssistantIntent.HELP, app, carrier,
                    amount.mb, social);
        }
        return new Route(AssistantIntent.UNKNOWN, null, carrier, amount.mb, social);
    }

    private static long parseTargetDay(String lower, long now) {
        if (containsAny(lower, "yesterday", "last night", "last nite")) {
            return UsageWindow.startOfDay(now, 1);
        }
        if (containsAny(lower, "today", "this morning", "tonight")) {
            return UsageWindow.startOfDay(now, 0);
        }
        Matcher matcher = DATE_DMY.matcher(lower);
        if (matcher.find()) {
            int day = parseInt(matcher.group(1));
            int month = parseInt(matcher.group(2));
            int year = matcher.group(3) != null ? normalizeYear(matcher.group(3)) : 0;
            long resolved = resolveDate(day, month, year, now);
            if (resolved > 0) return resolved;
        }
        matcher = DATE_DAY_MONTH.matcher(lower);
        if (matcher.find()) {
            int day = parseInt(matcher.group(1));
            int month = monthIndex(matcher.group(2));
            long resolved = resolveDate(day, month, 0, now);
            if (resolved > 0) return resolved;
        }
        matcher = DATE_MONTH_DAY.matcher(lower);
        if (matcher.find()) {
            int month = monthIndex(matcher.group(1));
            int day = parseInt(matcher.group(2));
            long resolved = resolveDate(day, month, 0, now);
            if (resolved > 0) return resolved;
        }
        matcher = DATE_ORDINAL.matcher(lower);
        if (matcher.find()) {
            int day = parseInt(matcher.group(1));
            int[] today = UsageWindow.lagosDate(now);
            long resolved = resolveDate(day, today[1], today[0], now);
            if (resolved > 0) return resolved;
        }
        return -1L;
    }

    private static long resolveDate(int day, int month, int year, long now) {
        if (day < 1 || day > 31 || month < 1 || month > 12) return -1L;
        int resolvedYear = year > 0 ? year : UsageWindow.lagosDate(now)[0];
        long candidate = UsageWindow.atStartOfDay(resolvedYear, month, day);
        int guard = 0;
        while (candidate > now && guard < 24) {
            month--;
            if (month < 1) {
                month = 12;
                resolvedYear--;
            }
            candidate = UsageWindow.atStartOfDay(resolvedYear, month, day);
            guard++;
        }
        return candidate;
    }

    private static long findNaira(String question, String lower) {
        long parsed = SmsClassifier.parseNaira(question);
        if (parsed > 0) return parsed;
        String stripped = lower
                .replaceAll("\\d+(?:\\.\\d+)?\\s*(?:tb|gb|mb)", " ")
                .replaceAll("\\b\\d{1,2}(?:st|nd|rd|th)\\b", " ")
                .replaceAll("\\b\\d{1,2}[/-]\\d{1,2}(?:[/-]\\d{2,4})?\\b", " ");
        Matcher matcher = BARE_MONEY.matcher(stripped);
        long best = 0L;
        while (matcher.find()) {
            try {
                long value = Long.parseLong(matcher.group(1));
                if (value >= 100 && value <= 1_000_000L && value > best) best = value;
            } catch (NumberFormatException ignored) {
                // Ignore malformed numbers.
            }
        }
        return best;
    }

    private static int normalizeYear(String raw) {
        int year = parseInt(raw);
        if (year < 100) year += 2000;
        return year;
    }

    private static int monthIndex(String raw) {
        String value = raw.toLowerCase(Locale.ROOT);
        if (value.startsWith("jan")) return 1;
        if (value.startsWith("feb")) return 2;
        if (value.startsWith("mar")) return 3;
        if (value.startsWith("apr")) return 4;
        if (value.startsWith("may")) return 5;
        if (value.startsWith("jun")) return 6;
        if (value.startsWith("jul")) return 7;
        if (value.startsWith("aug")) return 8;
        if (value.startsWith("sep")) return 9;
        if (value.startsWith("oct")) return 10;
        if (value.startsWith("nov")) return 11;
        if (value.startsWith("dec")) return 12;
        return -1;
    }

    private static int parseInt(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException error) {
            return -1;
        }
    }

    private static String findApp(String lower, AssistantContext context) {
        String best = null;
        for (String name : context.appNames) {
            if (name == null || name.length() < 2) continue;
            String normalized = name.toLowerCase(Locale.ROOT);
            if (lower.contains(normalized) && (best == null || name.length() > best.length())) {
                best = name;
            }
        }
        if (best == null && context.lastApp != null
                && (IT_WORD.matcher(lower).find()
                || lower.contains("that app") || lower.contains("same app"))) {
            best = context.lastApp;
        }
        return best;
    }

    private static String findCarrier(String lower, AssistantContext context) {
        if (lower.contains("mtn")) return "MTN";
        if (lower.contains("airtel")) return "Airtel";
        if (lower.contains("9mobile") || lower.contains("etisalat")) return "9mobile";
        if (lower.contains("glo")) return "Glo";
        if (context.lastCarrier != null
                && containsAny(lower, "them", "they", "their", "carrier", "network", "same sim",
                "report this", "this issue", "this problem", "this bill", "this charge")) {
            return context.lastCarrier;
        }
        return null;
    }

    private static long findFirstAmount(String lower) {
        Matcher matcher = AMOUNT.matcher(lower);
        if (matcher.find()) {
            try {
                double value = Double.parseDouble(matcher.group(1));
                String unit = matcher.group(2).toUpperCase(Locale.ROOT);
                long mb = "TB".equals(unit) ? Math.round(value * 1024 * 1024)
                        : "GB".equals(unit) ? Math.round(value * 1024)
                        : Math.round(value);
                return Math.max(0L, mb);
            } catch (NumberFormatException ignored) {
                return 0L;
            }
        }
        return 0L;
    }

    private static Amount findAmount(String lower) {
        Matcher matcher = AMOUNT.matcher(lower);
        Set<Long> unique = new LinkedHashSet<>();
        while (matcher.find()) {
            try {
                double value = Double.parseDouble(matcher.group(1));
                String unit = matcher.group(2).toUpperCase(Locale.ROOT);
                long mb = "TB".equals(unit) ? Math.round(value * 1024 * 1024)
                        : "GB".equals(unit) ? Math.round(value * 1024)
                        : Math.round(value);
                if (mb > 0) unique.add(mb);
            } catch (NumberFormatException ignored) {
                // Ignore malformed numbers.
            }
        }
        long total = 0;
        for (long value : unique) total += value;
        return new Amount(total);
    }

    private static boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle)) return true;
        }
        return false;
    }

    private static final class Amount {
        final long mb;

        Amount(long mb) {
            this.mb = mb;
        }
    }

    public static final class Route {
        public final AssistantIntent intent;
        public final String appName;
        public final String carrier;
        public final long amountMB;
        public final boolean social;
        public final long targetDayStartMillis;
        public final long amountNaira;
        public final boolean nextMorning;

        Route(AssistantIntent intent, String appName, String carrier, long amountMB, boolean social) {
            this(intent, appName, carrier, amountMB, social, -1L, 0L, false);
        }

        Route(AssistantIntent intent, String appName, String carrier, long amountMB, boolean social,
              long targetDayStartMillis, long amountNaira, boolean nextMorning) {
            this.intent = intent;
            this.appName = appName;
            this.carrier = carrier;
            this.amountMB = amountMB;
            this.social = social;
            this.targetDayStartMillis = targetDayStartMillis;
            this.amountNaira = amountNaira;
            this.nextMorning = nextMorning;
        }
    }
}
