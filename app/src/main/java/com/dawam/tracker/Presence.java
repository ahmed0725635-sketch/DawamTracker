package com.dawam.tracker;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.util.function.Consumer;

/** التعرف على وجود المستخدم في العمل: عبر الوايفاي و/أو الموقع */
public final class Presence {
    /** عمر أقصى لآخر موقع معروف حتى نعتمد عليه (15 دقيقة) */
    private static final long MAX_AGE_MS = 15 * 60_000L;

    private Presence() {
    }

    public static float distanceToWork(Config cfg, Location l) {
        float[] out = new float[1];
        Location.distanceBetween(l.getLatitude(), l.getLongitude(), cfg.workLat, cfg.workLon, out);
        return out[0];
    }

    public static boolean insideWork(Config cfg, Location l, boolean wasInside) {
        if (l == null || !cfg.hasWorkLocation()) return wasInside;
        return cfg.geoInside(distanceToWork(cfg, l), l.hasAccuracy() ? l.getAccuracy() : 0, wasInside);
    }

    /** أحدث موقع معروف من أي مزوّد */
    public static Location lastKnown(Context c) {
        if (!WifiUtil.hasFineLocation(c)) return null;
        LocationManager lm = c.getSystemService(LocationManager.class);
        if (lm == null) return null;
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) {
        }
        return best;
    }

    /** فحص فوري (للمنبّهات): هل المستخدم في العمل الآن؟ */
    public static boolean atWorkNow(Context c, Config cfg) {
        if (cfg.usesWifi() && WifiUtil.isOnWorkWifi(c, cfg)) return true;
        if (cfg.usesLocation() && cfg.hasWorkLocation()) {
            Location l = lastKnown(c);
            if (l != null && System.currentTimeMillis() - l.getTime() < MAX_AGE_MS) {
                return insideWork(cfg, l, false);
            }
        }
        return false;
    }

    /** هل يمكن الوثوق بنتيجة "ليس في العمل" وهو في الخلفية؟ */
    public static boolean canTrustNegative(Context c) {
        return WifiUtil.hasBackgroundLocation(c) && WifiUtil.isLocationEnabled(c);
    }

    /** المزوّد المناسب للمتابعة المستمرة (موفّر للبطارية) */
    public static String trackingProvider(LocationManager lm) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.hasProvider(LocationManager.FUSED_PROVIDER)) {
            return LocationManager.FUSED_PROVIDER;
        }
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return LocationManager.NETWORK_PROVIDER;
        return LocationManager.GPS_PROVIDER;
    }

    /** قراءة الموقع الحالي مرة واحدة (لحفظ موقع العمل). يعيد null عند الفشل */
    @SuppressWarnings("deprecation")
    public static void currentLocation(Context c, Consumer<Location> cb) {
        LocationManager lm = c.getSystemService(LocationManager.class);
        if (lm == null || !WifiUtil.hasFineLocation(c)) {
            cb.accept(null);
            return;
        }
        String provider = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                ? LocationManager.GPS_PROVIDER : LocationManager.NETWORK_PROVIDER;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm.getCurrentLocation(provider, null, c.getMainExecutor(),
                        l -> cb.accept(l != null ? l : lastKnown(c)));
            } else {
                Handler h = new Handler(Looper.getMainLooper());
                final boolean[] done = {false};
                LocationListener listener = new LocationListener() {
                    @Override
                    public void onLocationChanged(Location l) {
                        if (done[0]) return;
                        done[0] = true;
                        h.removeCallbacksAndMessages(null);
                        cb.accept(l);
                    }

                    // في أندرويد 10 هذه الدوال ليست افتراضية ويجب تنفيذها
                    @Override
                    public void onProviderEnabled(String p) {
                    }

                    @Override
                    public void onProviderDisabled(String p) {
                    }

                    @Override
                    public void onStatusChanged(String p, int status, android.os.Bundle extras) {
                    }
                };
                lm.requestSingleUpdate(provider, listener, Looper.getMainLooper());
                h.postDelayed(() -> {
                    if (done[0]) return;
                    done[0] = true;
                    lm.removeUpdates(listener);
                    cb.accept(lastKnown(c));
                }, 30_000);
            }
        } catch (SecurityException | IllegalArgumentException e) {
            cb.accept(null);
        }
    }

    /** وصف الحالة للشاشة الرئيسية */
    public static String describe(Context c, Config cfg) {
        if (!cfg.autoEnabled) return "التسجيل التلقائي متوقف (من الإعدادات)";
        if (!cfg.detectionConfigured()) return "لم يُحدَّد مكان العمل بعد (الإعدادات)";
        StringBuilder sb = new StringBuilder();
        if (cfg.usesWifi() && cfg.hasSsid()) {
            if (!WifiUtil.isWifiConnected(c)) {
                sb.append("الوايفاي: غير متصل");
            } else {
                String ssid = WifiUtil.currentSsid(c);
                if (ssid.isEmpty()) sb.append("الوايفاي: متصل (فعّل الموقع لقراءة اسم الشبكة)");
                else if (cfg.matchesSsid(ssid)) sb.append("✓ متصل بشبكة العمل (").append(ssid).append(")");
                else sb.append("الوايفاي: شبكة أخرى (").append(ssid).append(")");
            }
        }
        if (cfg.usesLocation() && cfg.hasWorkLocation()) {
            if (sb.length() > 0) sb.append("\n");
            Location l = lastKnown(c);
            if (l == null) {
                sb.append("الموقع: غير معروف بعد");
            } else {
                int d = Math.round(distanceToWork(cfg, l));
                boolean in = cfg.geoInside(d, l.hasAccuracy() ? l.getAccuracy() : 0, false);
                sb.append(in ? "✓ داخل منطقة العمل" : "الموقع: خارج منطقة العمل")
                        .append(" (").append(d < 1000 ? d + " م" : String.format(java.util.Locale.US, "%.1f كم", d / 1000.0))
                        .append(")");
            }
        }
        return sb.toString();
    }
}
