package com.dawam.budget;

import android.content.Context;

import java.time.LocalDate;

/** فحص تجاوز الميزانيات بعد كل مصروف */
final class Alerts {
    private Alerts() {
    }

    /** @return ملخص الدورة بعد المصروف */
    static Budget afterExpense(Context c, Txn t) {
        Data d = Store.get(c);
        Budget b = d.budget(d.cycle(t.date()));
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
