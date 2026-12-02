package com.armory.downloadmanager;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;

/** Network state, written to work from Android 5. */
@SuppressWarnings("deprecation")
final class Net {
    private Net() {}

    private static ConnectivityManager manager(Context context) {
        return (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    static boolean online(Context context) {
        NetworkInfo info = manager(context).getActiveNetworkInfo();
        return info != null && info.isConnected();
    }

    static boolean unmetered(Context context) {
        ConnectivityManager cm = manager(context);
        if (!online(context)) return false;
        if (Build.VERSION.SDK_INT < 23) return !cm.isActiveNetworkMetered();
        Network active = cm.getActiveNetwork();
        NetworkCapabilities c = active == null ? null : cm.getNetworkCapabilities(active);
        if (c == null) return false;
        if (!c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return !cm.isActiveNetworkMetered();
        // A VPN can report itself as unmetered, so look at the network underneath.
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities u = cm.getNetworkCapabilities(n);
            if (u == null || u.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
            boolean local = u.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || u.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
            if (local && u.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && u.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
                return true;
            }
        }
        return false;
    }
}
