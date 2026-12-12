package com.meter.ng;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Builds the plain-English purchase report the assistant returns. It is deliberately careful:
 * a price does not reveal the plan size, and the phone cannot prove carrier billing.
 */
public final class PurchaseReportWriter {
    private static final long MB = 1024L * 1024L;

    private PurchaseReportWriter() {
    }

    public static String build(PurchaseInvestigator.Plan plan, DataReport window) {
        StringBuilder out = new StringBuilder();
        String carrier = plan.carrier != null ? plan.carrier
                : (plan.purchase != null ? plan.purchase.carrier : "your carrier");
        out.append(carrier).append(" purchase check\n");
        out.append("Window: ").append(dateTime(plan.startMillis)).append(" to ")
                .append(dateTime(plan.endMillis)).append("\n\n");

        out.append("What the purchase message says\n");
        if (plan.purchase == null) {
            out.append("I could not find a purchase message near this date");
            if (plan.amountNaira > 0) out.append(" for about N").append(naira(plan.amountNaira));
            out.append(". I can still show what the phone recorded in the window. ")
                    .append("Tip: open Data tracker and tap Custom to pick the exact dates.\n\n");
        } else {
            out.append("- Date: ").append(dateTime(plan.purchase.dateMillis)).append("\n");
            if (plan.purchase.amountNaira > 0) {
                out.append("- Price in the SMS: N").append(naira(plan.purchase.amountNaira)).append("\n");
            }
            if (plan.purchase.amountMB > 0) {
                out.append("- Data size in the SMS: ").append(mb(plan.purchase.amountMB)).append("\n");
            }
            out.append("- Message: \"").append(plan.purchase.snippet).append("\"\n");
            if (plan.purchase.hasUnknownBundleSize()) {
                out.append("The SMS gives a price but no data size. A phone cannot tell from this message alone "
                        + "whether it was data or airtime.\n");
            }
            out.append("\n");
        }

        out.append("The bundle size\n");
        if (plan.claimedMB > 0) {
            out.append("You said the bundle was ").append(mb(plan.claimedMB))
                    .append(". I treat that as your claim, not as a carrier fact. ");
        } else if (plan.purchase != null && plan.purchase.amountMB > 0) {
            out.append("The SMS states ").append(mb(plan.purchase.amountMB)).append(". ");
        } else {
            out.append("I do not have a bundle size and the SMS does not state one. ")
                    .append("Tell me the size (for example 8GB) and I will compare. ");
        }
        out.append("The phone cannot read the carrier's plan size from a price.\n\n");

        out.append("What the phone recorded in this window\n");
        long total = window == null ? 0L : window.deviceTotalBytes;
        if (total <= 0) {
            out.append("The phone recorded no mobile data in this window. ")
                    .append("It may be a future date, or Usage Access may be off.\n\n");
        } else {
            out.append("Total mobile data: ").append(bytes(total)).append(".\n");
            appendTopApps(out, window, total);
            appendDays(out, window);
        }

        out.append("Balance messages after the purchase\n");
        if (plan.balancesAfter.isEmpty()) {
            out.append("No balance message was found after the purchase in this window.\n\n");
        } else {
            int shown = 0;
            for (SmsDataEvent balance : plan.balancesAfter) {
                if (shown >= 3) break;
                out.append("- ").append(dateTime(balance.dateMillis)).append(": ")
                        .append(mb(balance.amountMB)).append(" remaining.\n");
                shown++;
            }
            out.append("\n");
        }

        appendVerdict(out, plan, total);
        out.append("This is evidence from the phone, not a bill. ")
                .append("A phone cannot prove carrier overbilling or the true plan size.\n");
        return out.toString();
    }

    private static void appendTopApps(StringBuilder out, DataReport window, long total) {
        out.append("Top apps:\n");
        int rank = 1;
        for (DataUsageEntry entry : window.entries) {
            if (entry.uid < 0 || entry.bytes <= 0) continue;
            if (rank > 5) break;
            out.append(rank).append(". ").append(entry.label).append(": ")
                    .append(bytes(entry.bytes)).append(" (")
                    .append(percent(entry.bytes, total)).append("%).\n");
            rank++;
        }
        if (rank == 1) out.append("No app-level mobile data was recorded.\n");
        out.append("\n");
    }

    private static void appendDays(StringBuilder out, DataReport window) {
        boolean any = false;
        for (DailyShare share : window.dailyShares) {
            if (!share.hasData()) continue;
            if (!any) out.append("Day by day (top app share):\n");
            any = true;
            out.append("- ").append(day(share.dayStartMillis)).append(": ")
                    .append(share.topLabel).append(" used ").append(bytes(share.topBytes))
                    .append(", ").append(share.topPercent()).append("% of that day's ")
                    .append(bytes(share.deviceTotalBytes)).append(".\n");
        }
        if (any) out.append("\n");
    }

    private static void appendVerdict(StringBuilder out, PurchaseInvestigator.Plan plan, long total) {
        out.append("Does it add up?\n");
        if (total <= 0) {
            out.append("There is no phone data in this window to compare.\n\n");
            return;
        }
        long bundleMB = plan.claimedMB > 0 ? plan.claimedMB
                : (plan.purchase != null ? plan.purchase.amountMB : 0L);
        if (bundleMB <= 0) {
            out.append("The phone recorded ").append(bytes(total))
                    .append(". Without a bundle size I cannot say whether that matches a full bundle. ")
                    .append("Give me the size and I will compare.\n\n");
            return;
        }
        long bundleBytes = bundleMB * MB;
        if (total <= bundleBytes) {
            out.append("The phone recorded ").append(bytes(total)).append(", within the ")
                    .append(mb(bundleMB)).append(" bundle you gave. ")
                    .append("The phone's own counters do not show a full bundle used in this window.\n");
        } else {
            out.append("The phone recorded ").append(bytes(total)).append(", more than the ")
                    .append(mb(bundleMB)).append(" bundle you gave. ")
                    .append("That is worth checking, but the bundle size may be wrong, ")
                    .append("or the window may include other data.\n");
        }
        if (!plan.balancesAfter.isEmpty()) {
            SmsDataEvent last = plan.balancesAfter.get(plan.balancesAfter.size() - 1);
            long dropMB = bundleMB - last.amountMB;
            if (dropMB > 0) {
                long phoneMB = total / MB;
                out.append("The last balance in the window showed ").append(mb(last.amountMB))
                        .append(", a drop of about ").append(mb(dropMB))
                        .append(" from the bundle you gave. ");
                if (phoneMB * 100L >= dropMB * 80L) {
                    out.append("The phone's counters explain most of that drop.\n");
                } else {
                    out.append("The phone recorded ").append(bytes(total))
                            .append(", less than that drop. The rest could be carrier overhead, ")
                            .append("other devices on hotspot, shared UIDs, or delayed reporting. ")
                            .append("That is not proof of overbilling.\n");
                }
            }
        }
        out.append("\n");
    }

    private static String bytes(long value) {
        return UsageReader.formatBytes(value);
    }

    private static String mb(long value) {
        return UsageReader.formatBytes(value * MB);
    }

    private static String naira(long value) {
        return String.format(Locale.UK, "%,d", value);
    }

    private static int percent(long part, long total) {
        if (total <= 0) return 0;
        return Math.round(part * 100f / total);
    }

    private static String dateTime(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("d MMM yyyy, h:mm a", Locale.UK);
        format.setTimeZone(UsageWindow.LAGOS);
        return format.format(new Date(millis));
    }

    private static String day(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("EEE d MMM", Locale.UK);
        format.setTimeZone(UsageWindow.LAGOS);
        return format.format(new Date(millis));
    }
}
