package com.meter.ng;

import android.content.Context;
import android.os.Build;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Sends a new-user notification to the developer through ntfy.sh.
 * The body contains only a random user ID, signup time, phone brand, and optional referral code.
 * Subscribe to the topic below in the ntfy app to receive it.
 */
public final class SignupNotifier {
    public static final String TOPIC = "meterng-signups-7c1f4a9e2b6d8f30";

    private SignupNotifier() {
    }

    public static void notifySignup(Context context, String userId, long signupTime,
                                    String referralCode) {
        final String brand = BrandGuide.brandLabel(context);
        final String body = "New Meter NG user\n"
                + "ID: " + userId + "\n"
                + "Signed up: " + format(signupTime) + "\n"
                + "Referral: " + (referralCode == null || referralCode.isEmpty() ? "none" : referralCode) + "\n"
                + "Brand: " + brand + "\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "App: Meter NG 0.1.0-field";
        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL("https://ntfy.sh/" + TOPIC);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Title", "New Meter NG user");
                connection.setRequestProperty("Tags", "bust_in_silhouette");
                connection.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                }
                connection.getResponseCode();
            } catch (Exception ignored) {
                // Offline or ntfy is unreachable; signup still works locally.
            } finally {
                if (connection != null) connection.disconnect();
            }
        }, "meter-signup").start();
    }

    private static String format(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("d MMM yyyy, h:mm a", Locale.UK);
        format.setTimeZone(UsageWindow.LAGOS);
        return format.format(new Date(millis));
    }
}
