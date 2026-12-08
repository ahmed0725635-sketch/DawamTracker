package com.dawam.budget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * المنبهات اليومية وأزرار الإشعارات:
 * صباحاً: تسجيل الالتزامات المستحقة، تنبيه بما يستحق غداً، وإشعار نزول الراتب.
 * مساءً: تذكير بتسجيل مصاريف اليوم.
 */
public class ActionReceiver extends BroadcastReceiver {
    static final String A_MORNING = "com.dawam.budget.MORNING";
    static final String A_EVENING = "com.dawam.budget.EVENING";
    static final String A_DELETE = "com.dawam.budget.DELETE";
    static final int MORNING_MINUTE = 9 * 60;

    @Override
    public void onReceive(Context c, Intent i) {
        String action = i.getAction();
        if (action == null) return;
        switch (action) {
            case A_MORNING:
                morning(c);
                break;
            case A_EVENING:
                evening(c);
                break;
            case A_DELETE:
                long id = i.getLongExtra(AddActivity.EXTRA_ID, 0);
                if (Store.get(c).removeTxn(id)) {
                    Store.save(c);
                    Toast.makeText(c, "تم حذف المصروف", Toast.LENGTH_SHORT).show();
                }
                Notifier.cancelTxn(c, id);
                break;
            default:
        }
        schedule(c);
    }

    static void morning(Context c) {
        Overtime.refresh(c);
        Data d = Store.get(c);
        if (!d.settings.setupDone) return;
        LocalDate today = LocalDate.now();
        Budget before = d.budget(d.cycle(today));
        List<Commitment> paid = before.dueUnpaid(today);
        if (!paid.isEmpty()) {
            d.autoPayDue(today);
            Store.save(c);
            Notifier.dues(c, "تم خصم التزامات اليوم", paid);
        }
        Budget b = d.budget(d.cycle(today));
        if (today.equals(b.cycle.start)) Notifier.payday(c, b);
        // ما يستحق غداً (قد يقع في الدورة التالية إن كان الغد يوم الراتب)
        LocalDate tomorrow = today.plusDays(1);
        Budget nb = d.budget(d.cycle(tomorrow));
        List<Commitment> soon = new ArrayList<>();
        for (Budget.Due due : nb.dues) {
            if (!due.paid && due.date.equals(tomorrow) && due.commitment.remind) soon.add(due.commitment);
        }
        if (!soon.isEmpty()) Notifier.dues(c, "التزامات تُستحق غداً", soon);
    }

    static void evening(Context c) {
        Data d = Store.get(c);
        if (!d.settings.setupDone || !d.settings.dailyReminder) return;
        LocalDate today = LocalDate.now();
        Budget b = d.budget(d.cycle(today));
        Notifier.daily(c, Budget.spentOn(d.txns, today), b.dailyAllowance(today));
    }

    /** جدولة المنبهين القادمين (غير دقيقة التوقيت لتوفير البطارية) */
    static void schedule(Context c) {
        Data d = Store.get(c);
        set(c, A_MORNING, 50, MORNING_MINUTE);
        if (d.settings.dailyReminder) {
            set(c, A_EVENING, 51, d.settings.reminderMinute);
        } else {
            AlarmManager am = c.getSystemService(AlarmManager.class);
            am.cancel(pending(c, A_EVENING, 51));
        }
    }

    private static PendingIntent pending(Context c, String action, int req) {
        return PendingIntent.getBroadcast(c, req, new Intent(c, ActionReceiver.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static void set(Context c, String action, int req, int minuteOfDay) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime at = now.toLocalDate().atTime(LocalTime.of(minuteOfDay / 60, minuteOfDay % 60));
        if (!at.isAfter(now.plusSeconds(30))) at = at.plusDays(1);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, Txn.millis(at), pending(c, action, req));
    }
}
