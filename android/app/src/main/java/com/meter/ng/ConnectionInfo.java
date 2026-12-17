package com.meter.ng;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

/** Tells the app whether the phone is currently on Wi-Fi, mobile data, Ethernet, or a VPN. */
public final class ConnectionInfo {
    private ConnectionInfo() {
    }

    public static String label(Context context) {
        ConnectivityManager manager =
                (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return "Unknown";
        Network active = manager.getActiveNetwork();
        NetworkCapabilities caps = active == null ? null : manager.getNetworkCapabilities(active);
        if (caps == null) return "No network";
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return labelFor(caps);
        boolean wifi = false;
        boolean cell = false;
        boolean ethernet = false;
        for (Network network : manager.getAllNetworks()) {
            NetworkCapabilities underlying = manager.getNetworkCapabilities(network);
            if (underlying == null || underlying.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                continue;
            }
            if (underlying.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) wifi = true;
            if (underlying.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) cell = true;
            if (underlying.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) ethernet = true;
        }
        String base = wifi ? "Wi-Fi" : cell ? "Mobile data" : ethernet ? "Ethernet" : "VPN";
        return base + " (VPN)";
    }

    /** Short, bold header label: WI-FI, DATA, ETHERNET, VPN, or NO NET. */
    public static String chipLabel(Context context) {
        String value = label(context);
        if (value.startsWith("Wi-Fi")) return "WI-FI";
        if (value.startsWith("Mobile")) return "DATA";
        if (value.startsWith("Ethernet")) return "ETHERNET";
        if (value.startsWith("VPN")) return "VPN";
        return "NO NET";
    }

    public static boolean isWifi(Context context) {
        ConnectivityManager manager =
                (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return false;
        Network active = manager.getActiveNetwork();
        NetworkCapabilities caps = active == null ? null : manager.getNetworkCapabilities(active);
        if (caps == null) return false;
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true;
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return false;
        for (Network network : manager.getAllNetworks()) {
            NetworkCapabilities underlying = manager.getNetworkCapabilities(network);
            if (underlying != null
                    && !underlying.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    && underlying.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isMobile(Context context) {
        ConnectivityManager manager =
                (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return false;
        Network active = manager.getActiveNetwork();
        NetworkCapabilities caps = active == null ? null : manager.getNetworkCapabilities(active);
        if (caps == null) return false;
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return true;
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return false;
        for (Network network : manager.getAllNetworks()) {
            NetworkCapabilities underlying = manager.getNetworkCapabilities(network);
            if (underlying != null
                    && !underlying.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    && underlying.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                return true;
            }
        }
        return false;
    }

    private static String labelFor(NetworkCapabilities caps) {
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "Mobile data";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
        return "Other";
    }
}
