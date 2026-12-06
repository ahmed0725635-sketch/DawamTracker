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
        cfg.reminderAt = p.getInt("reminderAt", d.reminderAt);
        cfg.resetAt = p.getInt("resetAt", d.resetAt);
        cfg.workDaysMask = p.getInt("workDaysMask", d.workDaysMask);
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
                .putInt("reminderAt", cfg.reminderAt)
                .putInt("resetAt", cfg.resetAt)
                .putInt("workDaysMask", cfg.workDaysMask)
                .apply();
    }
}
