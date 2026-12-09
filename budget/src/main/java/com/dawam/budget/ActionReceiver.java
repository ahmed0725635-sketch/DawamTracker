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
    static final String A_PLAN = "com.dawam.budget.DEPOSIT_PLAN";
    /** رسالة بنك رُبطت خطأً بالتزام أو إيداع بنفس المبلغ: تُسجَّل مصروفاً مستقلاً */
    static final String A_UNLINK = "com.dawam.budget.UNLINK";
    static final String X_LINKED = "linked", X_AMOUNT = "amount", X_NOTE = "note", X_CATEGORY = "category",
            X_TIME = "time";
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
            case A_PLAN: {
                Data d = Store.get(c);
                double total = d.depositPlan(d.cycle(LocalDate.now()), LocalDate.now());
                if (total > 0) {
                    Store.save(c);
                    Toast.makeText(c, "أُودع " + Money.sar(total) + " في أهدافك", Toast.LENGTH_LONG).show();
                }
                Notifier.cancel(c, Notifier.ID_PAYDAY);
                break;
            }
            case A_UNLINK: {
                Data d = Store.get(c);
                Txn t = d.unlinkSms(i.getLongExtra(X_LINKED, 0), i.getDoubleExtra(X_AMOUNT, 0),
                        i.getStringExtra(X_NOTE), i.getLongExtra(X_CATEGORY, Category.OTHER),
                        i.getLongExtra(X_TIME, System.currentTimeMillis()));
                Notifier.cancel(c, Notifier.ID_LINKED);
                if (t != null) {
                    Store.save(c);
                    Notifier.captured(c, t, Alerts.afterExpense(c, t));
                }
                break;
            }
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
        if (today.equals(b.cycle.start)) {
            Notifier.payday(c, b);
            Cycle prev = b.cycle.prev(d.settings.payday);
            if (d.settings.cycleSummary && !d.txnsIn(prev).isEmpty()) {
                Notifier.summary(c, "ملخص " + prev.label(), Insights.summary(d, prev));
            }
        }
        // الزكاة: تنبيه عند حولان الحول، مرة كل أسبوع حتى يُسجَّل الدفع
        LocalDate hawl = d.settings.zakatStart;
        boolean changed = d.zakatDue(today) && remindZakat(c, d, today);
        if (changed || !java.util.Objects.equals(hawl, d.settings.zakatStart)) Store.save(c);
        // ما يستحق غداً (قد يقع في الدورة التالية إن كان الغد يوم الراتب)
        LocalDate tomorrow = today.plusDays(1);
        Budget nb = d.budget(d.cycle(tomorrow));
        List<Commitment> soon = new ArrayList<>();
        for (Budget.Due due : nb.dues) {
            if (!due.paid && due.date.equals(tomorrow) && due.commitment.remind) soon.add(due.commitment);
        }
        if (!soon.isEmpty()) Notifier.dues(c, "التزامات تُستحق غداً", soon);
    }

    private static boolean remindZakat(Context c, Data d, LocalDate today) {
        LocalDate last = d.settings.zakatNotified;
        if (last != null && today.isBefore(last.plusDays(7))) return false;
        d.settings.zakatNotified = today;
        Notifier.zakat(c, d.zakatAmount(), d.totalSaved());
        return true;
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
