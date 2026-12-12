package com.meter.ng;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.Telephony;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class SmsReader {
    private SmsReader() {
    }

    public static boolean hasSmsPermission(Context context) {
        return context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    public static List<SmsDataEvent> readDataMessages(Context context, int days) {
        List<SmsDataEvent> events = new ArrayList<>();
        if (!hasSmsPermission(context)) return events;
        long since = System.currentTimeMillis() - days * 86_400_000L;
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(
                    Telephony.Sms.CONTENT_URI,
                    new String[]{
                            Telephony.Sms.ADDRESS,
                            Telephony.Sms.DATE,
                            Telephony.Sms.BODY,
                            Telephony.Sms.TYPE
                    },
                    Telephony.Sms.DATE + " >= ?",
                    new String[]{String.valueOf(since)},
                    Telephony.Sms.DATE + " DESC"
            );
            if (cursor == null) return events;
            int addressIndex = cursor.getColumnIndex(Telephony.Sms.ADDRESS);
            int dateIndex = cursor.getColumnIndex(Telephony.Sms.DATE);
            int bodyIndex = cursor.getColumnIndex(Telephony.Sms.BODY);
            if (addressIndex < 0 || dateIndex < 0 || bodyIndex < 0) return events;
            Set<String> seen = new HashSet<>();
            int inspected = 0;
            while (cursor.moveToNext() && inspected < 500) {
                inspected++;
                String body = cursor.getString(bodyIndex);
                if (body == null || body.isEmpty()) continue;
                SmsClassifier.Kind kind = SmsClassifier.classify(body);
                if (kind == SmsClassifier.Kind.OTHER) continue;
                long amountMB = SmsClassifier.parseAmountMB(body);
                long amountNaira = SmsClassifier.parseNaira(body);
                if (kind == SmsClassifier.Kind.PURCHASE) {
                    if (amountMB <= 0 && amountNaira <= 0) continue;
                } else if (amountMB <= 0) {
                    continue;
                }
                long date = cursor.getLong(dateIndex);
                if (date <= 0) continue;
                String address = cursor.getString(addressIndex);
                String carrier = carrierFor(address, body.toLowerCase(Locale.ROOT));
                String key = carrier + "|" + amountMB + "|" + amountNaira + "|"
                        + (date / 600_000L) + "|" + kind;
                if (!seen.add(key)) continue;
                String snippet = body.replace('\n', ' ').replace('\r', ' ').trim();
                if (snippet.length() > 180) snippet = snippet.substring(0, 180) + "…";
                events.add(new SmsDataEvent(date, address == null ? "Unknown" : address,
                        carrier, snippet, amountMB, amountNaira, kind));
            }
        } catch (Exception ignored) {
            // READ_SMS can be revoked or restricted by the OEM.
        } finally {
            if (cursor != null) cursor.close();
        }
        events.sort((left, right) -> Long.compare(right.dateMillis, left.dateMillis));
        return events;
    }

    private static String carrierFor(String address, String lowerBody) {
        String lowerAddress = address == null ? "" : address.toLowerCase(Locale.ROOT);
        String combined = lowerAddress + " " + lowerBody;
        if (combined.contains("mtn")) return "MTN";
        if (combined.contains("airtel")) return "Airtel";
        if (combined.contains("9mobile") || combined.contains("etisalat")) return "9mobile";
        if (combined.contains("glo")) return "Glo";
        if (address == null || address.isEmpty()) return "Carrier SMS";
        return address;
    }
}
