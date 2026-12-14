package com.dawam.budget;

import android.app.Activity;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Switch;

import java.time.LocalDate;

/** الديون والسلف: ما عليّ للآخرين وما لي عندهم */
public class DebtsActivity extends BaseActivity {
    private Ui ui;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("الديون والسلف");
        ui = new Ui(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        Data d = Store.get(this);
        LinearLayout col = ui.page();
        LinearLayout stats = ui.tileRow(col);
        ((LinearLayout.LayoutParams) stats.getLayoutParams()).topMargin = 0;
        ui.mini(stats, Money.fmt(d.debtsTotal(Debt.I_OWE)), "عليّ", R.color.t_red);
        ui.mini(stats, Money.fmt(d.debtsTotal(Debt.OWED_TO_ME)), "لي عند الآخرين", R.color.t_green);
        LinearLayout add = ui.tileRow(col);
        ((LinearLayout.LayoutParams) add.getLayoutParams()).bottomMargin = ui.dp(12);
        ui.action(add, R.drawable.ic_add, R.color.t_red, "دين عليّ", v -> edit(null, Debt.I_OWE));
        ui.action(add, R.drawable.ic_add, R.color.t_green, "سلفة لي", v -> edit(null, Debt.OWED_TO_ME));

        section(col, d, Debt.I_OWE, "ديون عليّ", R.color.t_red);
        section(col, d, Debt.OWED_TO_ME, "سلف لي عند الآخرين", R.color.t_green);
        boolean anySettled = false;
        for (Debt db : d.debts) anySettled |= db.settled();
        if (anySettled) {
            LinearLayout c = ui.section(col, "مسددة", R.drawable.ic_check, R.color.t_slate);
            for (Debt db : d.debts) if (db.settled()) row(c, db);
        }
        if (d.debts.isEmpty()) {
            LinearLayout c = ui.card(col);
            ui.body(c, "سجّل الديون والسلف لتتذكر المواعيد وتتابع المسدد والباقي. دفعات السداد تُسجَّل في ميزانية الدورة.");
        }
    }

    private void section(LinearLayout col, Data d, int dir, String title, int color) {
        LinearLayout c = null;
        for (Debt db : d.debts) {
            if (db.direction != dir || db.settled()) continue;
            if (c == null) c = ui.section(col, title, R.drawable.ic_receipt, color);
            row(c, db);
        }
    }

    private void row(LinearLayout p, Debt db) {
        StringBuilder sub = new StringBuilder("من " + Money.fmt(db.amount));
        if (db.paid > 0) sub.append(" • سُدّد ").append(Money.fmt(db.paid));
        if (db.due != null && !db.settled()) sub.append(" • الموعد ").append(Ui.dateText(db.due));
        if (!db.note.isEmpty()) sub.append(" • ").append(db.note);
        boolean owe = db.direction == Debt.I_OWE;
        ui.listRow(p, R.drawable.ic_receipt, db.settled() ? R.color.t_slate : owe ? R.color.t_red : R.color.t_green,
                db.person, sub.toString(), Money.fmt(db.rest()),
                getColor(db.settled() ? R.color.muted : owe ? R.color.bad : R.color.ok), v -> open(db));
    }

    private void open(Debt db) {
        new android.app.AlertDialog.Builder(this)
                .setTitle(db.person)
                .setItems(db.settled() ? new String[]{"تعديل"}
                        : new String[]{db.direction == Debt.I_OWE ? "تسجيل سداد" : "تسجيل استلام", "تعديل"},
                        (dlg, w) -> {
                            if (!db.settled() && w == 0) pay(db);
                            else edit(db, db.direction);
                        })
                .show();
    }

    private void pay(Debt db) {
        Data d = Store.get(this);
        boolean owe = db.direction == Debt.I_OWE;
        Form f = new Form(this, (owe ? "سداد لـ " : "استلام من ") + db.person);
        f.ui.label(f.body, "المبلغ (الباقي " + Money.fmt(db.rest()) + ")");
        EditText amount = f.ui.money(f.body, db.rest());
        int[] method = {Data.PAY_ACCOUNT};
        Txn[] bank = {null};
        Switch rec = null;
        if (owe) {
            f.ui.payMethod(f.body, d, db.rest(), true, method, bank,
                    v -> amount.setText(Ui.plain(Math.min(v, db.rest()))));
        } else {
            rec = f.ui.toggle(f.body, "سجّله دخلاً في هذه الدورة", true);
        }
        Switch fRec = rec;
        f.show("حفظ", () -> {
            double a = Ui.read(amount, -1);
            if (a <= 0) {
                amount.setError("أدخل المبلغ");
                return false;
            }
            if (owe) d.payDebtWith(db, a, LocalDate.now(), method[0], bank[0]);
            else d.payDebt(db, a, LocalDate.now(), fRec.isChecked());
            Store.save(this);
            render();
            return true;
        });
    }

    private void edit(Debt existing, int dir) {
        Data d = Store.get(this);
        Debt db = existing != null ? existing : new Debt();
        Form f = new Form(this, existing != null ? "تعديل" : dir == Debt.I_OWE ? "دين عليّ" : "سلفة لي");
        Ui u = f.ui;
        RadioGroup type = u.segments(f.body, new String[]{"عليّ", "لي"}, existing != null ? db.direction : dir);
        u.label(f.body, "الشخص أو الجهة");
        EditText person = u.field(f.body, db.person, "الاسم");
        u.label(f.body, "المبلغ الكلي (ريال)");
        EditText amount = u.money(f.body, db.amount);
        LocalDate[] due = {db.due != null ? db.due : LocalDate.now().plusMonths(1)};
        Switch hasDue = u.toggle(f.body, "له موعد سداد", db.due != null);
        u.dateRow(f.body, "الموعد", due, () -> hasDue.setChecked(true));
        u.label(f.body, "ملاحظة (اختياري)");
        EditText note = u.field(f.body, db.note, "");
        Switch record = null;
        if (existing == null) {
            record = u.toggle(f.body, "سجّل المبلغ في ميزانية هذه الدورة", false);
            u.hint(f.body, "عند الاستلاف يُضاف دخلاً، وعند إقراض غيرك يُسجَّل مصروفاً.");
        }
        Switch fRecord = record;
        if (existing != null) {
            f.extra("حذف", () -> Form.confirm(this, "حذف «" + db.person + "»؟", "حذف", () -> {
                d.debts.remove(db);
                Store.save(this);
                render();
            }));
        }
        f.show("حفظ", () -> {
            String n = person.getText().toString().trim();
            double a = Ui.read(amount, -1);
            if (n.isEmpty()) {
                person.setError("أدخل الاسم");
                return false;
            }
            if (a <= 0) {
                amount.setError("أدخل المبلغ");
                return false;
            }
            db.direction = Ui.selectedIndex(type) == 0 ? Debt.I_OWE : Debt.OWED_TO_ME;
            db.person = n;
            db.amount = a;
            db.due = hasDue.isChecked() ? due[0] : null;
            db.note = note.getText().toString().trim();
            if (existing == null) {
                db.id = d.nextId();
                d.debts.add(db);
                if (fRecord != null && fRecord.isChecked()) {
                    boolean borrowed = db.direction == Debt.I_OWE;
                    Txn t = new Txn(a, borrowed ? Txn.INCOME : Txn.EXPENSE, borrowed ? Category.INCOME : Category.DEBTS,
                            (borrowed ? "استلاف من " : "سلفة لـ ") + n, Txn.millis(java.time.LocalDateTime.now()));
                    t.source = Txn.DEBT;
                    t.ref = db.id;
                    d.add(t);
                }
            }
            Store.save(this);
            render();
            return true;
        });
    }
}
