package com.dawam.tracker;

import android.annotation.TargetApi;
import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.TransportInfo;
import android.net.wifi.WifiInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.HashSet;
import java.util.Set;

/**
 * خدمة تعمل في الخلفية وتراقب الوجود في العمل:
 * الاتصال بشبكة وايفاي العمل و/أو الوجود داخل منطقة موقع العمل.
 */
public class WifiMonitorService extends Service {
    /** تحديث الموقع كل دقيقتين أو عند التحرك 25 متراً */
    private static final long LOCATION_INTERVAL_MS = 120_000;
    private static final float LOCATION_MIN_DISTANCE_M = 25;

    private static volatile boolean running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<Network> workNets = new HashSet<>();
    private ConnectivityManager cm;
    private ConnectivityManager.NetworkCallback callback;
    private LocationManager lm;
    private LocationListener locationListener;
    private Config cfg;
    private boolean geoInside;
    private boolean atWork;
    /** إذا قُتلت الخدمة أثناء الوجود في العمل ثم غادر المستخدم، نكتشف ذلك بعد إعادة التشغيل */
    private final Runnable missedCheck = this::checkMissedDeparture;

    public static boolean isRunning() {
        return running;
    }

    /**
     * يشغّل الخدمة أو يوقفها حسب الإعدادات.
     *
     * @param refresh true لإعادة قراءة الشبكات والموقع بعد تغيير الإعدادات
     */
    public static void sync(Context c, boolean refresh) {
        Config cfg = SettingsStore.load(c);
        Intent i = new Intent(c, WifiMonitorService.class);
        boolean wanted = cfg.autoEnabled && cfg.detectionConfigured() && WifiUtil.hasFineLocation(c);
        if (!wanted) {
            c.stopService(i);
            return;
        }
        if (running && !refresh) return;
        try {
            c.startForegroundService(i);
        } catch (RuntimeException e) {
            // لا يُسمح بتشغيل الخدمة من الخلفية الآن؛ ستُشغَّل عند فتح التطبيق
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        goForeground();
        cm = getSystemService(ConnectivityManager.class);
        lm = getSystemService(LocationManager.class);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        // إعادة التسجيل لقراءة الشبكات والموقع من جديد (مثلاً بعد تغيير الإعدادات)
        unregister();
        cfg = SettingsStore.load(this);
        workNets.clear();
        geoInside = false;
        atWork = false;
        register();
        handler.removeCallbacks(missedCheck);
        handler.postDelayed(missedCheck, 20_000);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        unregister();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void goForeground() {
        Notification n = Notifier.status(this);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(Notifier.ID_STATUS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(Notifier.ID_STATUS, n);
        }
    }

    /* ------------------------- التسجيل ------------------------- */

    private void register() {
        if (cfg.usesWifi() && cfg.hasSsid() && cm != null) {
            NetworkRequest req = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build();
            callback = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    ? new Callback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO)
                    : new Callback();
            try {
                cm.registerNetworkCallback(req, callback, handler);
            } catch (RuntimeException e) {
                callback = null;
            }
        }
        if (cfg.usesLocation() && cfg.hasWorkLocation() && lm != null) {
            // البداية من آخر موقع معروف إن كان حديثاً
            Location last = Presence.lastKnown(this);
            if (last != null && System.currentTimeMillis() - last.getTime() < 10 * 60_000L) {
                geoInside = Presence.insideWork(cfg, last, false);
            }
            locationListener = new GeoListener();
            try {
                lm.requestLocationUpdates(Presence.trackingProvider(lm), LOCATION_INTERVAL_MS,
                        LOCATION_MIN_DISTANCE_M, locationListener, Looper.getMainLooper());
            } catch (SecurityException | IllegalArgumentException e) {
                locationListener = null;
            }
            evaluate();
        }
    }

    private void unregister() {
        if (cm != null && callback != null) {
            try {
                cm.unregisterNetworkCallback(callback);
            } catch (RuntimeException ignored) {
            }
        }
        callback = null;
        if (lm != null && locationListener != null) {
            try {
                lm.removeUpdates(locationListener);
            } catch (RuntimeException ignored) {
            }
        }
        locationListener = null;
    }

    /* ------------------------- تقييم الحالة ------------------------- */

    private void evaluate() {
        boolean wifi = cfg.usesWifi() && !workNets.isEmpty();
        boolean geo = cfg.usesLocation() && geoInside;
        boolean now = wifi || geo;
        if (now == atWork) return;
        atWork = now;
        long t = System.currentTimeMillis();
        if (now) AttendanceEngine.onWorkConnected(this, t);
        else AttendanceEngine.onWorkDisconnected(this, t);
    }

    private void checkMissedDeparture() {
        // لا نعتمد على النتيجة السلبية إلا إذا كان بالإمكان قراءة الشبكة/الموقع في الخلفية
        if (atWork || !new State(this).onWork() || !Presence.canTrustNegative(this)) return;
        if (!Presence.atWorkNow(this, cfg != null ? cfg : SettingsStore.load(this))) {
            AttendanceEngine.onWorkDisconnected(this, System.currentTimeMillis());
        }
    }

    private String ssidOf(NetworkCapabilities caps) {
        TransportInfo ti = caps.getTransportInfo();
        if (ti instanceof WifiInfo) {
            String s = Config.normalizeSsid(((WifiInfo) ti).getSSID());
            if (!s.isEmpty()) return s;
        }
        return WifiUtil.currentSsid(this);
    }

    private final class Callback extends ConnectivityManager.NetworkCallback {
        Callback() {
            super();
        }

        @TargetApi(Build.VERSION_CODES.S)
        Callback(int flags) {
            super(flags);
        }

        @Override
        public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
            if (this != callback) return; // حدث متأخر من تسجيل سابق
            String ssid = ssidOf(caps);
            // اسم غير معروف (الموقع مغلق مثلاً): لا نغيّر الحالة
            if (ssid.isEmpty()) return;
            if (cfg.matchesSsid(ssid)) workNets.add(network);
            else workNets.remove(network);
            evaluate();
        }

        @Override
        public void onLost(Network network) {
            if (this != callback) return;
            workNets.remove(network);
            evaluate();
        }
    }

    private final class GeoListener implements LocationListener {
        @Override
        public void onLocationChanged(Location location) {
            if (this != locationListener) return;
            geoInside = Presence.insideWork(cfg, location, geoInside);
            evaluate();
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onProviderDisabled(String provider) {
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }
    }
}
