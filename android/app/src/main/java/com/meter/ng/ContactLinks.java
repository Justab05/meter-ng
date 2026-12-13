package com.meter.ng;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;

/** Developer contact details and intents used by the in-app contact cards. */
public final class ContactLinks {
    public static final String EMAIL = "miraclemosesabraham1@gmail.com";
    public static final String WHATSAPP_URL =
            "https://wa.me/2349018484149?text=Hello%2C%20i%20got%20your%20contact%20from%20meter%20ng";
    public static final String PHONE_1 = "07085523261";
    public static final String PHONE_2 = "07040523079";
    public static final String PHONE_1_LABEL = "0708 552 3261";
    public static final String PHONE_2_LABEL = "0704 052 3079";

    private ContactLinks() {
    }

    public static void openEmail(Activity activity) {
        open(activity, new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + EMAIL)));
    }

    public static void openWhatsApp(Activity activity) {
        open(activity, new Intent(Intent.ACTION_VIEW, Uri.parse(WHATSAPP_URL)));
    }

    public static void openPhone(Activity activity, String number) {
        open(activity, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number)));
    }

    private static void open(Activity activity, Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException ignored) {
            // No mail, dialer, or browser app available.
        }
    }
}
