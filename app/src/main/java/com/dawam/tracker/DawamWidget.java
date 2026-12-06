package com.dawam.tracker;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** ويدجت الشاشة الرئيسية: حالة اليوم ومدة البقاء الحية وزرّا الحضور والانصراف */
public class DawamWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) mgr.updateAppWidget(id, build(c));
    }

    public static void updateAll(Context c) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(c);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(c, DawamWidget.class));
            if (ids.length == 0) return;
            RemoteViews v = build(c);
            for (int id : ids) mgr.updateAppWidget(id, v);
        } catch (RuntimeException ignored) {
        }
    }

    private static RemoteViews build(Context c) {
        Config cfg = SettingsStore.load(c);
        LocalDate today = LocalDate.now();
        Record r = Db.get(c).find(today);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);

        v.setTextViewText(R.id.wStatus, AttendanceEngine.statusText(c));
        v.setTextViewText(R.id.wIn, r != null && r.hasIn() ? Calc.time(r.in) : "--:--");
        v.setTextViewText(R.id.wOut, r != null && r.hasOut() ? Calc.time(r.out) : "--:--");

        if (r != null && r.isOpen()) {
            // عدّاد حي لمدة البقاء دون الحاجة لتحديث الويدجت
            int elapsedMin = Calc.stay(r.in, Calc.minuteOfDay(LocalDateTime.now()));
            long base = SystemClock.elapsedRealtime() - elapsedMin * 60_000L;
            v.setChronometer(R.id.wTimer, base, null, true);
            v.setViewVisibility(R.id.wTimer, View.VISIBLE);
            v.setViewVisibility(R.id.wStay, View.GONE);
        } else {
            v.setChronometer(R.id.wTimer, SystemClock.elapsedRealtime(), null, false);
            v.setViewVisibility(R.id.wTimer, View.GONE);
            v.setViewVisibility(R.id.wStay, View.VISIBLE);
            v.setTextViewText(R.id.wStay, r != null && r.stay() >= 0 ? Calc.dur(r.stay()) : "--");
        }
        int ot = r != null ? r.overtime(cfg) : 0;
        v.setTextViewText(R.id.wOt, ot > 0 ? "أوفر تايم " + Calc.dur(ot) : "");

        boolean canIn = r == null || !r.hasIn();
        v.setViewVisibility(R.id.wBtnIn, canIn ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.wBtnOut, canIn ? View.GONE : View.VISIBLE);
        v.setOnClickPendingIntent(R.id.wBtnIn, broadcast(c, Alarms.A_MANUAL_IN, 30));
        v.setOnClickPendingIntent(R.id.wBtnOut, broadcast(c, Alarms.A_MANUAL_OUT, 31));
        v.setOnClickPendingIntent(R.id.wRoot, Notifier.openApp(c, null));
        return v;
    }

    private static PendingIntent broadcast(Context c, String action, int requestCode) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(c, requestCode, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
