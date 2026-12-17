package com.meter.ng;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Stable random user ID, signup time, terms acceptance, and referral code. */
public final class UserIdentity {
    private static final String PREFS = "meter_user";
    private static final String KEY_ID = "user_id";
    private static final String KEY_SIGNUP = "signup_time";
    private static final String KEY_TERMS = "terms_accepted";
    private static final String KEY_REFERRAL = "referral_code";

    private UserIdentity() {
    }

    @SuppressLint("HardwareIds")
    public static String id(Context context) {
        SharedPreferences prefs = prefs(context);
        String id = prefs.getString(KEY_ID, null);
        if (id != null && !id.isEmpty()) return id;
        try {
            String androidId = Settings.Secure.getString(context.getContentResolver(),
                    Settings.Secure.ANDROID_ID);
            if (androidId != null && !androidId.isEmpty()) {
                String raw = "meter-ng|" + androidId + "|" + context.getPackageName();
                id = UUID.nameUUIDFromBytes(raw.getBytes(StandardCharsets.UTF_8)).toString();
            }
        } catch (Exception ignored) {
            // Fall back to a random ID.
        }
        if (id == null || id.isEmpty()) id = UUID.randomUUID().toString();
        prefs.edit().putString(KEY_ID, id).apply();
        return id;
    }

    public static boolean termsAccepted(Context context) {
        return prefs(context).getBoolean(KEY_TERMS, false);
    }

    public static void acceptTerms(Context context, String referralCode) {
        SharedPreferences prefs = prefs(context);
        String id = id(context);
        long signup = prefs.getLong(KEY_SIGNUP, 0L);
        if (signup <= 0L) signup = System.currentTimeMillis();
        String referral = referralCode == null ? "" : referralCode.trim();
        prefs.edit()
                .putBoolean(KEY_TERMS, true)
                .putLong(KEY_SIGNUP, signup)
                .putString(KEY_REFERRAL, referral)
                .apply();
        SignupNotifier.notifySignup(context, id, signup, referral);
    }

    public static long signupTime(Context context) {
        return prefs(context).getLong(KEY_SIGNUP, 0L);
    }

    public static String referralCode(Context context) {
        return prefs(context).getString(KEY_REFERRAL, "");
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
