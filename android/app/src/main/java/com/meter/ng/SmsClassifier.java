package com.meter.ng;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Classifies a carrier SMS into PURCHASE, BALANCE, PROMO or OTHER, and parses the data size (MB)
 * and the naira price.
 *
 * <p>Only PURCHASE messages may count as "data bought". A BALANCE message is a snapshot of what
 * is left and is never added to purchases. PROMO messages are marketing and are ignored in totals.
 * The order matters: a balance snapshot that ends with a "dial *312#" promo line is still BALANCE.
 *
 * <p>Airtel sometimes confirms a data purchase with only a naira price ("You have bought a data
 * bundle of N2,499") and no size. Such a message is still a PURCHASE, but with amountMB 0, so it
 * never adds to the "data bought" total. The app can then correlate it with balance messages.
 */
public final class SmsClassifier {
    public enum Kind {PURCHASE, BALANCE, PROMO, OTHER}

    private static final Pattern AMOUNT_PATTERN = Pattern.compile(
            "(?i)(\\d{1,3}(?:,\\d{3})+|\\d+(?:\\.\\d+)?)\\s*(TB|GB|MB)"
    );
    private static final String MONEY_NUMBER = "(\\d{1,3}(?:,\\d{3})+|\\d+(?:\\.\\d{1,2})?)";
    private static final Pattern NAIRA_SYMBOL = Pattern.compile(
            "(?i)(?:₦|ngn)\\s?" + MONEY_NUMBER);
    private static final Pattern NAIRA_N = Pattern.compile(
            "(?i)(?<![a-z])n\\s?" + MONEY_NUMBER);

    private SmsClassifier() {
    }

    public static Kind classify(String body) {
        if (body == null || body.isEmpty()) return Kind.OTHER;
        String lower = body.toLowerCase(Locale.ROOT);
        long amountMB = parseAmountMB(body);
        long naira = parseNaira(body);
        boolean hasAmount = amountMB > 0;
        boolean mentionsData = lower.contains("data") || lower.contains("bundle") || hasAmount;
        boolean mentionsPlan = lower.contains("data") || lower.contains("bundle")
                || lower.contains("plan") || lower.contains("internet");

        boolean success = lower.contains("successful") || lower.contains("successfully");
        boolean bought = lower.contains("you have bought") || lower.contains("you bought")
                || lower.contains("you have purchased") || lower.contains("you purchased")
                || lower.contains("purchase successful") || lower.contains("bought a")
                || (lower.contains("bought") && mentionsPlan);
        boolean activation = lower.contains("activation of")
                || lower.contains("successfully activated")
                || lower.contains("was activated")
                || lower.contains("has been activated")
                || lower.contains("you have activated")
                || lower.contains("you activated")
                || lower.contains("purchase successful")
                || lower.contains("you have bought")
                || lower.contains("you bought")
                || lower.contains("successfully subscribed")
                || lower.contains("subscription successful")
                || bought
                || (lower.contains("purchase") && success)
                || (lower.contains("recharge") && success && mentionsData);
        if (activation && (success || lower.contains("expires") || bought)
                && mentionsData && (hasAmount || naira > 0)) {
            return Kind.PURCHASE;
        }
        // Strong purchase signal even when the wording is unusual.
        if (success && lower.contains("expires on") && hasAmount
                && !lower.contains("balance") && !lower.contains("remaining")) {
            return Kind.PURCHASE;
        }

        boolean balanceCue = lower.contains("your balances are")
                || lower.contains("your data balances")
                || lower.contains("data balance")
                || lower.contains("balance:")
                || lower.contains("balances:")
                || lower.contains("remaining")
                || (lower.contains("you have") && lower.contains("left"))
                || lower.contains("valid until")
                || lower.contains("till ");
        if (balanceCue && hasAmount) {
            return Kind.BALANCE;
        }

        boolean promo = lower.contains("dial")
                || lower.contains("join")
                || lower.contains("win ")
                || lower.contains(" to win")
                || lower.contains("chance to win")
                || lower.contains("enjoy")
                || lower.contains("promo")
                || lower.contains("offer")
                || lower.contains("subscribe now")
                || lower.contains("click")
                || (lower.contains("send ") && lower.contains(" to "));
        if (promo) {
            return Kind.PROMO;
        }

        return Kind.OTHER;
    }

    public static long parseAmountMB(String body) {
        if (body == null || body.isEmpty()) return 0L;
        Matcher matcher = AMOUNT_PATTERN.matcher(body);
        Set<Long> amounts = new LinkedHashSet<>();
        while (matcher.find()) {
            String number = matcher.group(1).replace(",", "");
            String unit = matcher.group(2).toUpperCase(Locale.ROOT);
            try {
                double value = Double.parseDouble(number);
                long mb;
                if ("TB".equals(unit)) mb = Math.round(value * 1024 * 1024);
                else if ("GB".equals(unit)) mb = Math.round(value * 1024);
                else mb = Math.round(value);
                if (mb > 0) amounts.add(mb);
            } catch (NumberFormatException ignored) {
                // Ignore malformed amounts.
            }
        }
        long total = 0L;
        for (long amount : amounts) total += amount;
        return total;
    }

    /** Returns the largest naira figure in the message, or 0. Used for the headline price. */
    public static long parseNaira(String body) {
        if (body == null || body.isEmpty()) return 0L;
        long best = 0L;
        best = Math.max(best, largest(NAIRA_SYMBOL.matcher(body)));
        best = Math.max(best, largest(NAIRA_N.matcher(body)));
        return best;
    }

    private static long largest(Matcher matcher) {
        long best = 0L;
        while (matcher.find()) {
            try {
                double value = Double.parseDouble(matcher.group(1).replace(",", ""));
                long naira = Math.round(value);
                if (naira > best) best = naira;
            } catch (NumberFormatException ignored) {
                // Ignore malformed prices.
            }
        }
        return best;
    }
}
