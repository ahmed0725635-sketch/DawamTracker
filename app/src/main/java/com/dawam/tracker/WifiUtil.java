package com.dawam.tracker;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

/** قراءة شبكة الوايفاي الحالية */
public final class WifiUtil {
    private WifiUtil() {
    }

    public static boolean hasFineLocation(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasBackgroundLocation(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isLocationEnabled(Context c) {
        LocationManager lm = c.getSystemService(LocationManager.class);
        return lm != null && lm.isLocationEnabled();
    }

    @SuppressWarnings("deprecation")
    public static boolean isWifiConnected(Context c) {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        if (cm == null) return false;
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(n);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true;
        }
        return false;
    }

    /** اسم الشبكة الحالية أو "" إذا لم يكن متصلاً أو لم تُمنح صلاحية الموقع */
    @SuppressWarnings("deprecation")
    public static String currentSsid(Context c) {
        if (!hasFineLocation(c) || !isWifiConnected(c)) return "";
        WifiManager wm = c.getApplicationContext().getSystemService(WifiManager.class);
        if (wm == null) return "";
        WifiInfo info = wm.getConnectionInfo();
        return info == null ? "" : Config.normalizeSsid(info.getSSID());
    }

    public static boolean isOnWorkWifi(Context c, Config cfg) {
        return cfg.matchesSsid(currentSsid(c));
    }
}
