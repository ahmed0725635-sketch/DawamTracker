package com.dawam.tracker;

import android.content.Context;
import android.content.SharedPreferences;

/** حفظ وقراءة الإعدادات */
public final class SettingsStore {
    private static final String FILE = "settings";

    private SettingsStore() {
    }

    public static Config load(Context c) {
        SharedPreferences p = c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        Config d = new Config();
        Config cfg = new Config();
        cfg.autoEnabled = p.getBoolean("autoEnabled", d.autoEnabled);
        cfg.ssid = p.getString("ssid", d.ssid);
        cfg.workMinutes = p.getInt("workMinutes", d.workMinutes);
        cfg.inStart = p.getInt("inStart", d.inStart);
        cfg.inEnd = p.getInt("inEnd", d.inEnd);
        cfg.outStart = p.getInt("outStart", d.outStart);
        cfg.outEnd = p.getInt("outEnd", d.outEnd);
        cfg.graceMinutes = p.getInt("graceMinutes", d.graceMinutes);
        cfg.breakMinutes = p.getInt("breakMinutes", d.breakMinutes);
        cfg.reminderAt = p.getInt("reminderAt", d.reminderAt);
        cfg.resetAt = p.getInt("resetAt", d.resetAt);
        cfg.workDaysMask = p.getInt("workDaysMask", d.workDaysMask);
        cfg.lateCheckIn = p.getBoolean("lateCheckIn", d.lateCheckIn);
        cfg.lateAfter = p.getInt("lateAfter", d.lateAfter);
        cfg.detectMode = p.getInt("detectMode", d.detectMode);
        cfg.workLat = p.contains("workLat") ? Double.longBitsToDouble(p.getLong("workLat", 0)) : Double.NaN;
        cfg.workLon = p.contains("workLon") ? Double.longBitsToDouble(p.getLong("workLon", 0)) : Double.NaN;
        cfg.workRadius = p.getInt("workRadius", d.workRadius);
        cfg.salary = getDouble(p, "salary", d.salary);
        cfg.salaryDivisorDays = p.getInt("salaryDivisorDays", d.salaryDivisorDays);
        cfg.otRate = getDouble(p, "otRate", d.otRate);
        cfg.holidayRate = getDouble(p, "holidayRate", d.holidayRate);
        cfg.wholeHours = p.getBoolean("wholeHours", d.wholeHours);
        cfg.employeeName = p.getString("employeeName", d.employeeName);
        return cfg;
    }

    public static void save(Context c, Config cfg) {
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                .putBoolean("autoEnabled", cfg.autoEnabled)
                .putString("ssid", cfg.ssid)
                .putInt("workMinutes", cfg.workMinutes)
                .putInt("inStart", cfg.inStart)
                .putInt("inEnd", cfg.inEnd)
                .putInt("outStart", cfg.outStart)
                .putInt("outEnd", cfg.outEnd)
                .putInt("graceMinutes", cfg.graceMinutes)
                .putInt("breakMinutes", cfg.breakMinutes)
                .putInt("reminderAt", cfg.reminderAt)
                .putInt("resetAt", cfg.resetAt)
                .putInt("workDaysMask", cfg.workDaysMask)
                .putBoolean("lateCheckIn", cfg.lateCheckIn)
                .putInt("lateAfter", cfg.lateAfter)
                .putInt("detectMode", cfg.detectMode)
                .putInt("workRadius", cfg.workRadius)
                .putLong("salary", Double.doubleToRawLongBits(cfg.salary))
                .putInt("salaryDivisorDays", cfg.salaryDivisorDays)
                .putLong("otRate", Double.doubleToRawLongBits(cfg.otRate))
                .putLong("holidayRate", Double.doubleToRawLongBits(cfg.holidayRate))
                .putBoolean("wholeHours", cfg.wholeHours)
                .putString("employeeName", cfg.employeeName)
                .apply();
        SharedPreferences.Editor e = c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit();
        if (cfg.hasWorkLocation()) {
            e.putLong("workLat", Double.doubleToRawLongBits(cfg.workLat))
                    .putLong("workLon", Double.doubleToRawLongBits(cfg.workLon));
        } else {
            e.remove("workLat").remove("workLon");
        }
        e.apply();
    }

    private static double getDouble(SharedPreferences p, String key, double def) {
        try {
            return p.contains(key) ? Double.longBitsToDouble(p.getLong(key, 0)) : def;
        } catch (ClassCastException e) {
            return def;
        }
    }
}
