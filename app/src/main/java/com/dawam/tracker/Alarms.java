package com.dawam.tracker;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** المنبّهات اليومية ومنبّه مهلة الانصراف */
public final class Alarms {
    static final String A_IN_START = "com.dawam.tracker.IN_START";
    static final String A_REMIND = "com.dawam.tracker.REMIND";
    static final String A_RESET = "com.dawam.tracker.RESET";
    static final String A_GRACE = "com.dawam.tracker.GRACE";
    static final String A_MANUAL_IN = "com.dawam.tracker.MANUAL_IN";
    static final String A_MANUAL_OUT = "com.dawam.tracker.MANUAL_OUT";
    static final String A_LEFT_NOW = "com.dawam.tracker.LEFT_NOW";
    static final String A_STILL_HERE = "com.dawam.tracker.STILL_HERE";
    static final String A_SET_OUT = "com.dawam.tracker.SET_OUT";

    private Alarms() {
    }

    /** يجدول المنبّهات اليومية: بداية نافذة الحضور، التذكير، إعادة الضبط */
    static void scheduleAll(Context c) {
        Config cfg = SettingsStore.load(c);
        daily(c, A_IN_START, cfg.inStart, 10);
        daily(c, A_REMIND, cfg.reminderAt, 11);
        daily(c, A_RESET, cfg.resetAt, 12);
    }

    static void scheduleGrace(Context c, long at) {
        set(c, at, pi(c, A_GRACE, 13));
    }

    static void cancelGrace(Context c) {
        c.getSystemService(AlarmManager.class).cancel(pi(c, A_GRACE, 13));
    }

    private static void daily(Context c, String action, int minute, int requestCode) {
        LocalDateTime now = LocalDateTime.now();
        LocalDate day = now.toLocalDate();
        if (Calc.minuteOfDay(now) >= minute) day = day.plusDays(1);
        set(c, Calc.toMillis(day, minute), pi(c, action, requestCode));
    }

    private static void set(Context c, long at, PendingIntent pi) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        boolean exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms();
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private static PendingIntent pi(Context c, String action, int requestCode) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(c, requestCode, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
