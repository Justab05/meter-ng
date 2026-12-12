package com.meter.ng;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class ReportWriter {
    private ReportWriter() {
    }

    public static String build(DataReport report, long carrierBytes) {
        StringBuilder out = new StringBuilder();
        out.append("Data tracker report\n");
        long inclusiveEnd = report.endMillis > report.startMillis
                ? report.endMillis - 1 : report.endMillis;
        out.append("Period: ").append(date(report.startMillis)).append(" to ")
                .append(date(inclusiveEnd)).append("\n\n");

        long now = System.currentTimeMillis();
        if (report.endMillis <= report.startMillis) {
            out.append("The short answer\n");
            out.append("The chosen period is empty. Pick a start date that is before the end date.\n\n");
            return out.toString();
        }
        if (UsageWindow.isFuture(report.startMillis, now)) {
            out.append("The short answer\n");
            out.append("This period is in the future. No data has been used during this period.\n\n");
            return out.toString();
        }
        if (report.endMillis > now) {
            out.append("Note: this range includes future dates. The phone has no data for dates after today.\n\n");
        }

        if (!report.usageGranted) {
            out.append("The short answer\n");
            out.append("Usage access was not granted. Meter NG cannot read per-app mobile history on this device. ");
            out.append("Grant Usage Access, then run the tracker again.\n\n");
            appendSmsSection(out, report);
            return out.toString();
        }

        long total = report.deviceTotalBytes;
        if (total <= 0) {
            out.append("The short answer\n");
            out.append("The phone did not record mobile data in this period. ");
            out.append("If you used data, check the date range and make sure Usage Access is still granted.\n\n");
            appendSmsSection(out, report);
            return out.toString();
        }

        DataUsageEntry top = report.topApp();
        long topFiveBytes = 0L;
        int counted = 0;
        for (DataUsageEntry entry : report.entries) {
            if (entry.uid >= 0 && entry.bytes > 0 && counted < 5) {
                topFiveBytes += entry.bytes;
                counted++;
            }
        }

        out.append("The short answer\n");
        out.append("The phone recorded ").append(bytes(total)).append(" of mobile data in this period. ");
        if (top != null) {
            out.append(top.label).append(" used the most: ").append(bytes(top.bytes))
                    .append(", or ").append(percent(top.bytes, total)).append("% of the total. ");
        }
        out.append("Apps and system services account for ").append(bytes(report.attributedBytes))
                .append(" (").append(percent(report.attributedBytes, total)).append("%). ");
        if (report.hotspotBytes > 0) {
            out.append("Hotspot or tethering accounts for ").append(bytes(report.hotspotBytes)).append(". ");
        }
        if (report.unattributedBytes > 0) {
            out.append("The phone could not attribute ").append(bytes(report.unattributedBytes))
                    .append(" to a specific app or hotspot. ");
        }
        out.append("\n\n");

        out.append("What ate your data\n");
        int rank = 1;
        for (DataUsageEntry entry : report.entries) {
            if (entry.uid < 0 || entry.bytes <= 0) continue;
            if (rank > 8) break;
            out.append(rank).append(". ").append(entry.label).append(" used ")
                    .append(bytes(entry.bytes)).append(", or ")
                    .append(percent(entry.bytes, total)).append("% of the total.\n");
            rank++;
        }
        if (report.systemBytes > 0) {
            out.append("System apps and services used ").append(bytes(report.systemBytes))
                    .append(" (").append(percent(report.systemBytes, total)).append("%).\n");
        }
        if (report.hotspotBytes > 0) {
            out.append("Hotspot or tethering used ").append(bytes(report.hotspotBytes))
                    .append(" (").append(percent(report.hotspotBytes, total)).append("%).\n");
        }
        if (report.unattributedBytes > 0) {
            out.append("Unattributed traffic was ").append(bytes(report.unattributedBytes))
                    .append(" (").append(percent(report.unattributedBytes, total)).append("%).\n");
        }
        out.append("\n");

        appendDailySection(out, report);

        out.append("Did you spend this data yourself?\n");
        if (topFiveBytes > 0) {
            out.append("Most of it has a visible source. The top five apps account for ")
                    .append(percent(topFiveBytes, total)).append("% of the mobile data. ");
            if (topFiveBytes * 100L >= total * 60L) {
                out.append("That pattern usually means your own app use explains most of the total. ");
            } else {
                out.append("Usage is spread across many apps and system services, so no single app explains the total. ");
            }
        }
        out.append("The phone can show what transferred data. It cannot show what you intended or what the carrier counted.\n\n");

        out.append("Could your provider be draining data?\n");
        if (carrierBytes > 0) {
            long difference = carrierBytes - total;
            long absolute = Math.abs(difference);
            long tolerance = Math.max(5L * 1024L * 1024L, total / 20L);
            if (absolute <= tolerance) {
                out.append("Your carrier total is ").append(bytes(carrierBytes))
                        .append(". That is close to the phone total. There is no large gap to explain. ");
                out.append("This does not prove the bill is correct, but it does not show a carrier-side drain.\n");
            } else if (difference > 0) {
                out.append("Your carrier total is ").append(bytes(carrierBytes))
                        .append(". That is ").append(bytes(difference))
                        .append(" more than the phone total (").append(percent(difference, total))
                        .append("% higher). ");
                out.append("That gap is worth checking. It does not prove overbilling. ");
                out.append("Ask the carrier for an itemized data record for these dates.\n");
            } else {
                out.append("Your phone total is higher than the carrier total by ")
                        .append(bytes(absolute)).append(" (").append(percent(absolute, total))
                        .append("%). ");
                out.append("That can happen with plan accounting, rounding, or delayed reporting. ");
                out.append("It does not prove a problem.\n");
            }
        } else {
            out.append("Meter NG cannot compare without a carrier total. ");
            out.append("Enter the total from your carrier app or dashboard in the field above. ");
            out.append("A gap of more than 5% is worth asking about.\n");
        }
        out.append("A phone cannot prove carrier overbilling. It can only show what the phone recorded. ");
        out.append("The carrier can see network overhead, billing rules, and plan rounding that the phone cannot.\n\n");

        appendSmsSection(out, report);

        out.append("How accurate is this?\n");
        out.append("The counts come from Android's own per-app network statistics. ");
        out.append("They can differ from the carrier bill because of shared UIDs, rounding, background overhead, and delayed reporting. ");
        out.append("Treat this as evidence, not a bill.\n\n");

        out.append("What to do next\n");
        out.append("1. Compare the phone total with your carrier dashboard.\n");
        out.append("2. If the gap is more than 5%, ask the carrier for an itemized data record for these dates.\n");
        out.append("3. Check hotspot use if you tether other devices.\n");
        out.append("4. Restrict background data for the top apps you do not need.\n");
        out.append("5. Run the tracker again after a day to see the trend.\n");
        return out.toString();
    }

    private static void appendDailySection(StringBuilder out, DataReport report) {
        out.append("Day by day (top app share, most recent first)\n");
        int shown = 0;
        for (DailyShare share : report.dailyShares) {
            if (!share.hasData()) continue;
            out.append("- ").append(day(share.dayStartMillis)).append(": ")
                    .append(share.topLabel).append(" used ").append(bytes(share.topBytes))
                    .append(", ").append(share.topPercent()).append("% of that day's ")
                    .append(bytes(share.deviceTotalBytes)).append(".\n");
            shown++;
        }
        if (shown == 0) {
            out.append("No per-day breakdown was available for this period.\n");
        } else {
            out.append("Top-app share moves from day to day. One busy app can explain almost all of one day ");
            out.append("(for example, a long video stream) and much less of another. That swing is normal ");
            out.append("and is not by itself a sign of a problem.\n");
        }
        out.append("\n");
    }

    private static void appendSmsSection(StringBuilder out, DataReport report) {
        out.append("SMS evidence\n");
        if (!report.smsGranted) {
            out.append("SMS access was not granted. This report cannot include data-purchase messages.\n\n");
            return;
        }
        if (report.smsEvents.isEmpty()) {
            out.append("No data-related messages were found in the last 90 days.\n\n");
            return;
        }
        long purchaseTotal = 0L;
        int purchaseCount = 0;
        int unknownSizeCount = 0;
        int promoCount = 0;
        SmsDataEvent latestPurchase = null;
        SmsDataEvent latestBalance = null;
        for (SmsDataEvent event : report.smsEvents) {
            if (event.isBalance()) {
                if (latestBalance == null) latestBalance = event;
            } else if (event.isPurchase()) {
                if (event.amountMB > 0) {
                    purchaseCount++;
                    purchaseTotal += event.amountMB;
                    if (latestPurchase == null) latestPurchase = event;
                } else {
                    unknownSizeCount++;
                }
            } else if (event.isPromo()) {
                promoCount++;
            }
        }
        out.append("Meter NG found ").append(report.smsEvents.size())
                .append(" data-related messages in the last 90 days. ");
        if (purchaseCount > 0) {
            out.append("Purchase messages confirm ").append(mb(purchaseTotal)).append(" of data. ");
            if (latestPurchase != null) {
                out.append("The latest purchase was on ").append(date(latestPurchase.dateMillis))
                        .append(" from ").append(latestPurchase.carrier).append(". ");
            }
            out.append("Only confirmed purchases are counted here; balances and promotions are not added. ");
        } else {
            out.append("No confirmed purchase messages stated a data size. ");
        }
        if (unknownSizeCount > 0) {
            out.append(unknownSizeCount).append(unknownSizeCount == 1
                    ? " purchase message gave a price but no data size"
                    : " purchase messages gave a price but no data size")
                    .append("; these are shown but not added to the data total. ");
        }
        if (latestBalance != null) {
            out.append("The latest balance message mentions ").append(mb(latestBalance.amountMB))
                    .append(" and is dated ").append(date(latestBalance.dateMillis))
                    .append(" from ").append(latestBalance.carrier).append(". ");
        }
        if (promoCount > 0) {
            out.append(promoCount).append(promoCount == 1
                    ? " promotional message was ignored and not counted as a purchase. "
                    : " promotional messages were ignored and not counted as purchases. ");
        }
        out.append("Full messages stay on this phone. Meter NG uses only the parsed amount, date, and message type.\n\n");
    }

    private static String bytes(long value) {
        return UsageReader.formatBytes(value);
    }

    private static String mb(long value) {
        return UsageReader.formatBytes(value * 1024L * 1024L);
    }

    private static int percent(long part, long total) {
        if (total <= 0) return 0;
        return Math.round(part * 100f / total);
    }

    private static String date(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("d MMMM yyyy", Locale.UK);
        format.setTimeZone(UsageWindow.LAGOS);
        return format.format(new Date(millis));
    }

    private static String day(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("EEE d MMM", Locale.UK);
        format.setTimeZone(UsageWindow.LAGOS);
        return format.format(new Date(millis));
    }
}
