package com.dawam.tracker;

import android.annotation.TargetApi;
import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.TransportInfo;
import android.net.wifi.WifiInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.HashSet;
import java.util.Set;

/** خدمة تعمل في الخلفية وتراقب الاتصال بشبكة وايفاي العمل */
public class WifiMonitorService extends Service {
    private static volatile boolean running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<Network> workNets = new HashSet<>();
    private ConnectivityManager cm;
    private ConnectivityManager.NetworkCallback callback;

    public static boolean isRunning() {
        return running;
    }

    /**
     * يشغّل الخدمة أو يوقفها حسب الإعدادات.
     *
     * @param refresh true لإعادة قراءة الشبكات بعد تغيير الإعدادات
     */
    public static void sync(Context c, boolean refresh) {
        Config cfg = SettingsStore.load(c);
        Intent i = new Intent(c, WifiMonitorService.class);
        boolean wanted = cfg.autoEnabled && !cfg.ssid.trim().isEmpty() && WifiUtil.hasFineLocation(c);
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
        // التسجيل لمراقبة الشبكة يتم في onStartCommand
        // إذا قُتلت الخدمة أثناء الاتصال ثم انقطعت الشبكة، نكتشف ذلك هنا
        handler.postDelayed(this::checkMissedDisconnect, 15_000);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        // إعادة التسجيل لقراءة الشبكات من جديد (مثلاً بعد تغيير اسم الشبكة)
        unregister();
        workNets.clear();
        register();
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

    private void register() {
        if (cm == null || callback != null) return;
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

    private void unregister() {
        if (cm == null || callback == null) return;
        try {
            cm.unregisterNetworkCallback(callback);
        } catch (RuntimeException ignored) {
        }
        callback = null;
    }

    private void update(Network n, boolean isWork) {
        boolean was = !workNets.isEmpty();
        if (isWork) workNets.add(n);
        else workNets.remove(n);
        boolean now = !workNets.isEmpty();
        if (was == now) return;
        long t = System.currentTimeMillis();
        if (now) AttendanceEngine.onWorkConnected(this, t);
        else AttendanceEngine.onWorkDisconnected(this, t);
    }

    private void checkMissedDisconnect() {
        // لا نعتمد على النتيجة السلبية إلا إذا كان بالإمكان قراءة اسم الشبكة في الخلفية
        if (!workNets.isEmpty() || !new State(this).onWork()) return;
        if (!WifiUtil.hasBackgroundLocation(this) || !WifiUtil.isLocationEnabled(this)) return;
        if (!WifiUtil.isOnWorkWifi(this, SettingsStore.load(this))) {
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
            update(network, SettingsStore.load(WifiMonitorService.this).matchesSsid(ssid));
        }

        @Override
        public void onLost(Network network) {
            if (this != callback) return;
            update(network, false);
        }
    }
}
