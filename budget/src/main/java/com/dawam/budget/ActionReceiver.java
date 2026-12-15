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
    static final String A_SETCAT = "com.dawam.budget.SET_CATEGORY";
    static final String A_PAIDCASH = "com.dawam.budget.PAID_CASH";
    static final String X_IDS = "ids";
    static final String A_CONFIRM = "com.dawam.budget.CONFIRM_EXPENSE";
    static final String A_TRANSFER = "com.dawam.budget.OWN_TRANSFER";
    static final String A_MATCH = "com.dawam.budget.MATCH_BALANCE";
    static final String A_BALANCE_OK = "com.dawam.budget.BALANCE_OK";
    static final String A_BONUS = "com.dawam.budget.DEPOSIT_BONUS";
    static final String A_SALARY_IN = "com.dawam.budget.SALARY_ARRIVED";
    static final String X_GOAL = "goal";
    static final String A_SURPLUS = "com.dawam.budget.DEPOSIT_SURPLUS";
    static final String A_FAV = "com.dawam.budget.ADD_FAVORITE";
    static final String X_FAV = "fav";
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
            case A_CONFIRM:
            case A_TRANSFER: {
                Data d = Store.get(c);
                Txn t = d.txn(i.getLongExtra(AddActivity.EXTRA_ID, 0));
                boolean tr = A_TRANSFER.equals(i.getAction());
                if (Review.quick(d, t, tr)) {
                    Store.save(c);
                    Toast.makeText(c, tr ? "تحويل لحسابك: لا يُحسب مصروفاً" : "سُجّل مصروفاً", Toast.LENGTH_SHORT).show();
                }
                if (t != null) Notifier.cancelTxn(c, t.id);
                break;
            }
            case A_MATCH: {
                Data d = Store.get(c);
                d.adjustTo(i.getDoubleExtra(X_AMOUNT, 0), LocalDate.now());
                d.settings.weeklyCheckedAt = LocalDate.now();
                Store.save(c);
                Toast.makeText(c, "طابقت المتبقي مع رصيد البنك", Toast.LENGTH_SHORT).show();
                Notifier.cancel(c, Notifier.ID_BALANCE);
                break;
            }
            case A_BALANCE_OK: {
                Data d = Store.get(c);
                d.settings.weeklyCheckedAt = LocalDate.now();
                Store.save(c);
                Notifier.cancel(c, Notifier.ID_BALANCE);
                break;
            }
            case A_BONUS: {
                Data d = Store.get(c);
                Goal g = null;
                for (Goal x : d.goals) if (x.id == i.getLongExtra(X_GOAL, 0)) g = x;
                double a = i.getDoubleExtra(X_AMOUNT, 0);
                if (g != null && a > 0) {
                    d.deposit(g, a, LocalDate.now());
                    Store.save(c);
                    Toast.makeText(c, "أُودع " + Money.sar(a) + " في «" + g.name + "»", Toast.LENGTH_LONG).show();
                }
                Notifier.cancel(c, Notifier.ID_BONUS);
                break;
            }
            case A_SALARY_IN: {
                Data d = Store.get(c);
                LocalDate today = LocalDate.now();
                java.time.YearMonth m = d.salaryArrived(d.settings.salary, today);
                Notifier.cancel(c, Notifier.ID_SALARY_WAIT);
                if (m != null) {
                    Store.save(c);
                    Cycle cy = d.cycle(m);
                    if (cy.contains(today)) newCycle(c, d, cy);
                }
                break;
            }
            case A_DELETE:
                long id = i.getLongExtra(AddActivity.EXTRA_ID, 0);
                if (Store.get(c).deleteTxn(id, System.currentTimeMillis())) {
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
            case A_PAIDCASH: {
                Data d = Store.get(c);
                int n = d.markCash(i.getLongArrayExtra(X_IDS) == null ? new long[0] : i.getLongArrayExtra(X_IDS));
                if (n > 0) {
                    Store.save(c);
                    Toast.makeText(c, "سُجّلت كمدفوعة من الكاش، ولن تُخصم مرتين", Toast.LENGTH_LONG).show();
                }
                Notifier.cancel(c, Notifier.ID_DUE);
                break;
            }
            case A_SETCAT: {
                Data d = Store.get(c);
                Txn t = d.txn(i.getLongExtra(AddActivity.EXTRA_ID, 0));
                if (t != null) {
                    long before = t.category;
                    int same = 0;
                    for (Txn x : d.txns) {
                        if (x != t && x.category == before && x.source == Txn.SMS && !t.note.isEmpty()
                                && Data.merchantKey(x.note).equals(Data.merchantKey(t.note))) same++;
                    }
                    d.recategorize(t, i.getLongExtra(X_CATEGORY, Category.OTHER));
                    Store.save(c);
                    Toast.makeText(c, "صارت «" + d.category(t.category).name + "»، وسيتذكرها التطبيق لهذا المتجر"
                            + (same > 0 ? " (وصُححت مشترياته السابقة)" : ""), Toast.LENGTH_SHORT).show();
                    Notifier.cancelTxn(c, t.id);
                    Alerts.afterExpense(c, t);
                }
                break;
            }
            case A_SURPLUS: {
                Data d = Store.get(c);
                Goal g = d.surplusGoal();
                double a = Math.min(i.getDoubleExtra(X_AMOUNT, 0), Math.max(0, d.surplus(LocalDate.now())));
                if (g != null && a > 0) {
                    d.deposit(g, a, LocalDate.now());
                    Store.save(c);
                    Toast.makeText(c, "أُودع " + Money.sar(a) + " في «" + g.name + "»", Toast.LENGTH_LONG).show();
                }
                Notifier.cancel(c, Notifier.ID_SURPLUS);
                break;
            }
            case A_FAV: {
                Data d = Store.get(c);
                int k = i.getIntExtra(X_FAV, -1);
                if (k >= 0 && k < d.favorites.size()) {
                    Txn t = d.addFavorite(d.favorites.get(k), System.currentTimeMillis());
                    Store.save(c);
                    Budget b = Alerts.afterExpense(c, t);
                    Toast.makeText(c, "سُجّل " + t.note + " " + Money.sar(t.amount) + " • المسموح اليوم "
                            + Money.sar(b.leftToday(d.txns, LocalDate.now())), Toast.LENGTH_LONG).show();
                }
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
            List<Txn> made = d.autoPay(today);
            Store.save(c);
            Notifier.duesPaid(c, paid, made);
        }
        Budget b = d.budget(d.cycle(today));
        if (today.equals(b.cycle.start)) newCycle(c, d, b.cycle);
        // الراتب تأخر: تنبيه في أول يوم انتظار
        java.time.YearMonth wait = d.waitingSalary(today);
        if (wait != null && today.equals(Cycle.payday(wait, d.settings.payday))) Notifier.salaryWait(c, wait);
        // مراجعة الرصيد مرة في الأسبوع
        LocalDate checked = d.settings.weeklyCheckedAt;
        if (d.settings.weeklyCheck && (checked == null || !today.isBefore(checked.plusDays(7)))) {
            if (checked == null) {
                d.settings.weeklyCheckedAt = today; // أول مراجعة بعد أسبوع
            } else {
                boolean fresh = d.settings.bankBalance >= 0
                        && System.currentTimeMillis() - d.settings.bankBalanceAt < 3L * 24 * 3600_000L;
                Notifier.balanceCheck(c, d.expectedBalance(today), fresh ? d.settings.bankBalance : -1);
                d.settings.weeklyCheckedAt = today;
            }
            Store.save(c);
        }
        // فائض قبل الراتب بيوم أو يومين
        if (d.settings.surplusPrompt && !b.cycle.month.equals(d.settings.surplusNotified)) {
            double s = d.surplus(today);
            Goal g = d.surplusGoal();
            if (s > 0 && g != null) {
                d.settings.surplusNotified = b.cycle.month;
                Store.save(c);
                Notifier.surplus(c, s, g, b.cycle.daysLeft(today));
            }
        }
        // تذكير شهري بالنسخ الاحتياطي خارج الجوال
        LocalDate lastBackup = d.settings.backupRemindedAt;
        if (d.settings.backupReminder && (lastBackup == null || !today.isBefore(lastBackup.plusDays(30)))) {
            if (lastBackup == null) {
                d.settings.backupRemindedAt = today.minusDays(23); // أول تذكير بعد أسبوع من التثبيت
            } else {
                d.settings.backupRemindedAt = today;
                Notifier.backup(c);
            }
            Store.save(c);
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

    /** بداية دورة جديدة (يوم الراتب أو نزوله مبكراً): إشعار الخطة وملخص الدورة السابقة، مرة واحدة */
    static void newCycle(Context c, Data d, Cycle cy) {
        if (cy.month.equals(d.settings.paydayNotified)) return;
        d.settings.paydayNotified = cy.month;
        Store.save(c);
        Notifier.payday(c, d.budget(cy));
        Cycle prev = cy.prev(d.settings.payday);
        if (d.settings.cycleSummary && !d.txnsIn(prev).isEmpty()) {
            Notifier.summary(c, "ملخص " + prev.label(), Insights.summary(d, prev));
        }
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
        if (!d.settings.setupDone || !(d.settings.dailyReminder || d.settings.digest)) return;
        LocalDate today = LocalDate.now();
        Budget b = d.budget(d.cycle(today));
        if (d.settings.digest) {
            List<Txn> list = new ArrayList<>();
            for (Txn t : d.txns) if (t.type == Txn.EXPENSE && t.date().equals(today) && t.source != Txn.ADJUST) list.add(t);
            list.sort((x, y) -> Double.compare(y.amount, x.amount));
            Notifier.digest(c, list, Budget.spentOn(d.txns, today), b.dayBudget(d.txns, today), d.reviewQueue().size());
            return;
        }
        Notifier.daily(c, Budget.spentOn(d.txns, today), b.dayBudget(d.txns, today));
    }

    /** جدولة المنبهين القادمين (غير دقيقة التوقيت لتوفير البطارية) */
    static void schedule(Context c) {
        Data d = Store.get(c);
        set(c, A_MORNING, 50, MORNING_MINUTE);
        if (d.settings.dailyReminder || d.settings.digest) {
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
