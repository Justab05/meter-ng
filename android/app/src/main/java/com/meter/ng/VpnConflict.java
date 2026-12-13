package com.meter.ng;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Process;

/** Detects whether another app's VPN is the active network, so Meter NG can yield. */
public final class VpnConflict {
    private VpnConflict() {
    }

    public static boolean hasOtherVpn(Context context) {
        if (Build.VERSION.SDK_INT < 30) return false;
        ConnectivityManager manager =
                (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return false;
        Network active = manager.getActiveNetwork();
        if (active == null) return false;
        NetworkCapabilities caps = manager.getNetworkCapabilities(active);
        if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return false;
        int owner = caps.getOwnerUid();
        return owner != -1 && owner != Process.myUid();
    }
}
