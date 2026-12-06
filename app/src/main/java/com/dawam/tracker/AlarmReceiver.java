package com.dawam.tracker;

import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import java.time.LocalDate;

/** يستقبل المنبّهات وأزرار الإشعارات والويدجت */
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
                toast(c, AttendanceEngine.manualCheckIn(c)
                        ? "تم تسجيل الحضور" : "الحضور مسجّل مسبقاً اليوم");
                break;
            case Alarms.A_MANUAL_OUT:
                toast(c, AttendanceEngine.manualCheckOut(c)
                        ? "تم تسجيل الانصراف" : "سجّل الحضور أولاً");
                break;
            case Alarms.A_LEFT_NOW:
                AttendanceEngine.confirmLeft(c);
                break;
            case Alarms.A_STILL_HERE:
                AttendanceEngine.stillAtWork(c);
                toast(c, "تم إلغاء الانصراف التلقائي");
                break;
            case Alarms.A_SET_OUT:
                onTypedCheckout(c, intent);
                break;
            default:
                return;
        }
        WifiMonitorService.sync(c, false);
    }

    /** وقت الانصراف المكتوب في الإشعار */
    private static void onTypedCheckout(Context c, Intent intent) {
        Bundle results = RemoteInput.getResultsFromIntent(intent);
        String date = intent.getStringExtra(Notifier.EXTRA_DATE);
        if (results == null || date == null) return;
        CharSequence text = results.getCharSequence(Notifier.KEY_OUT_TIME);
        int minute = Rules.parseTime(text == null ? null : text.toString());
        LocalDate d = LocalDate.parse(date);
        if (minute < 0) {
            Notifier.forgotCheckout(c, d, "الوقت \"" + text + "\" غير صحيح. اكتبه مثل 16:30");
        } else if (AttendanceEngine.setCheckout(c, d, minute)) {
            Notifier.replyResult(c, "تم تسجيل الانصراف",
                    "انصراف يوم " + date + " الساعة " + Calc.time(minute));
        } else {
            Notifier.replyResult(c, "تعذّر التسجيل", "لا يوجد حضور مسجّل يوم " + date);
        }
    }

    private static void toast(Context c, String text) {
        Toast.makeText(c.getApplicationContext(), text, Toast.LENGTH_SHORT).show();
    }
}
