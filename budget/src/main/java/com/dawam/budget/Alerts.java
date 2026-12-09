package com.dawam.budget;

import android.content.Context;

import java.time.LocalDate;

/** فحص تجاوز الميزانيات بعد كل مصروف */
final class Alerts {
    private Alerts() {
    }

    /** تنبيه مرة في اليوم عند تجاوز المسموح اليوم */
    private static void dayAlert(Context c, Data d, Budget b, Txn t) {
        LocalDate today = LocalDate.now();
        if (!d.settings.dailyAlert || !Budget.counts(t) || !t.date().equals(today) || !b.cycle.contains(today)) return;
        if (today.equals(d.settings.dailyAlerted)) return;
        double spent = Budget.spentOn(d.txns, today);
        double allowed = b.dayBudget(d.txns, today);
        if (spent <= allowed + 0.5 || allowed <= 0) return;
        d.settings.dailyAlerted = today;
        Store.save(c);
        int rest = b.cycle.daysLeft(today) - 1;
        double next = rest <= 0 ? 0 : Math.max(0, b.remaining()) / rest;
        Notifier.overDay(c, spent, allowed, next);
    }

    /** @return ملخص الدورة بعد المصروف */
    static Budget afterExpense(Context c, Txn t) {
        Data d = Store.get(c);
        Budget b = d.budget(d.cycle(t.date()));
        if (t.type == Txn.EXPENSE) dayAlert(c, d, b, t);
        if (!d.settings.budgetAlerts || t.type != Txn.EXPENSE) return b;
        Budget.CatState s = b.categories.get(t.category);
        if (s != null && s.budget() > 0) {
            int now = s.level(d.settings.alertPercent);
            s.spent -= t.amount;
            int before = s.level(d.settings.alertPercent);
            s.spent += t.amount;
            if (now > before) Notifier.budgetAlert(c, s, now);
        }
        if (b.cycle.contains(LocalDate.now()) && b.remaining() < 0 && b.remaining() + t.amount >= 0) {
            Notifier.overspent(c, b);
        }
        return b;
    }
}
