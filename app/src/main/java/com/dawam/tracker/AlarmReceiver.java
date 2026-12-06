package com.dawam.tracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** يستقبل المنبّهات وزر "تسجيل الحضور الآن" من الإشعار */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        long now = System.currentTimeMillis();
        switch (action) {
            case Alarms.A_GRACE:
                AttendanceEngine.onGraceAlarm(c, now);
                break;
            case Alarms.A_IN_START:
                AttendanceEngine.onCheckInWindowStart(c, now);
                Alarms.scheduleAll(c);
                break;
            case Alarms.A_REMIND:
                AttendanceEngine.onReminder(c, now);
                Alarms.scheduleAll(c);
                break;
            case Alarms.A_RESET:
                AttendanceEngine.onReset(c, now);
                Alarms.scheduleAll(c);
                break;
            case Alarms.A_MANUAL_IN:
                Notifier.cancel(c, Notifier.ID_REMIND);
                if (AttendanceEngine.manualCheckIn(c)) {
                    Notifier.event(c, "تم تسجيل الحضور", "سُجّل الحضور يدوياً من الإشعار.");
                }
                break;
            default:
                return;
        }
        WifiMonitorService.sync(c, false);
    }
}
