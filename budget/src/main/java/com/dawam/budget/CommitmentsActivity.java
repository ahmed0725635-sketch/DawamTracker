package com.dawam.budget;

import android.app.Activity;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** الالتزامات الشهرية الثابتة (إيجار، أقساط، فواتير، اشتراكات) والجمعيات */
public class CommitmentsActivity extends Activity {
    private Ui ui;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("الالتزامات والجمعيات");
        ui = new Ui(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        Data d = Store.get(this);
        LocalDate today = LocalDate.now();
        Budget b = d.budget(d.cycle(today));
        LinearLayout col = ui.page();

        LinearLayout stats = ui.tileRow(col);
        ((LinearLayout.LayoutParams) stats.getLayoutParams()).topMargin = 0;
        ui.mini(stats, Money.fmt(b.commitments), "التزامات هذه الدورة", R.color.t_indigo);
        ui.mini(stats, Money.fmt(b.reserved), "لم تُدفع بعد", R.color.t_orange);
        ui.mini(stats, Money.fmt(b.commitments - b.reserved), "دُفعت", R.color.t_green);

        LinearLayout info = ui.card(col);
        ((LinearLayout.LayoutParams) info.getLayoutParams()).topMargin = ui.dp(12);
        ui.hint(info, "تُحجز الالتزامات من المتبقي من أول يوم في الدورة، وتُسجَّل تلقائياً كمصروف في يوم "
                + "استحقاقها مع إشعار، ويصلك تذكير قبلها بيوم.");
        LinearLayout btns = ui.tileRow(info);
        ui.action(btns, R.drawable.ic_add, R.color.t_indigo, "التزام", v -> edit(null, Commitment.NORMAL));
        ui.action(btns, R.drawable.ic_coins, R.color.t_amber, "جمعية", v -> edit(null, Commitment.JAMIYA));

        LinearLayout list = ui.section(col, "هذه الدورة (" + b.cycle.range() + ")", R.drawable.ic_calendar,
                R.color.t_blue);
        if (b.dues.isEmpty()) ui.hint(list, "لا التزامات بعد.");
        for (Budget.Due due : b.dues) row(list, d, due.commitment, due, b.cycle.month);

        List<Commitment> others = new java.util.ArrayList<>();
        for (Commitment c : d.commitments) if (!c.appliesTo(b.cycle.month)) others.add(c);
        if (!others.isEmpty()) {
            LinearLayout o = ui.section(col, "متوقفة أو منتهية أو لم تبدأ", R.drawable.ic_repeat, R.color.t_slate);
            for (Commitment c : others) row(o, d, c, null, b.cycle.month);
        }
    }

    private void row(LinearLayout p, Data d, Commitment c, Budget.Due due, YearMonth m) {
        StringBuilder sub = new StringBuilder();
        if (due != null) {
            sub.append(due.paid ? "✓ دُفع" : "يُستحق " + Ui.dateText(due.date)).append(" • ");
        } else {
            sub.append(c.active ? "" : "متوقف • ");
        }
        if (c.kind == Commitment.JAMIYA) {
            YearMonth pm = c.payoutMonth();
            sub.append("جمعية ").append(c.members).append(" أعضاء");
            if (pm != null) {
                sub.append(" • تستلم ").append(Money.fmt(c.amount * c.members)).append(" في ").append(Ar.monthName(pm));
            }
        } else {
            sub.append(d.category(c.category).name);
            int left = c.monthsLeft(m);
            if (left >= 0) sub.append(" • باقي ").append(Ar.months(left + 1));
        }
        int icon = c.kind == Commitment.JAMIYA ? R.drawable.ic_coins : Icons.icon(d.category(c.category).icon);
        int color = c.kind == Commitment.JAMIYA ? R.color.t_amber
                : due != null && due.paid ? R.color.t_green : Icons.color(d.category(c.category).color);
        ui.listRow(p, icon, color, c.name, sub.toString(), Money.fmt(c.amount),
                getColor(due != null && due.paid ? R.color.ok : R.color.text), v -> edit(c, c.kind));
    }

    private void edit(Commitment existing, int kind) {
        Data d = Store.get(this);
        boolean jam = kind == Commitment.JAMIYA;
        Commitment c = existing != null ? existing : new Commitment();
        Form f = new Form(this, existing != null ? "تعديل " + c.name : jam ? "جمعية جديدة" : "التزام جديد");
        Ui u = f.ui;
        u.label(f.body, "الاسم");
        EditText name = u.field(f.body, c.name, jam ? "مثلاً: جمعية الزملاء" : "مثلاً: الإيجار، قسط السيارة، الجوال");
        u.label(f.body, jam ? "القسط الشهري للعضو (ريال)" : "المبلغ الشهري (ريال)");
        EditText amount = u.money(f.body, c.amount);
        u.label(f.body, "يوم الدفع من الشهر (1–31)");
        EditText day = u.number(f.body, existing != null ? String.valueOf(c.day) : "", false);

        int[] cat = {0};
        List<Category> cats = d.visibleCategories();
        String[] names = new String[cats.size()];
        for (int i = 0; i < cats.size(); i++) {
            names[i] = cats.get(i).name;
            if (cats.get(i).id == (existing != null ? c.category : Category.BILLS)) cat[0] = i;
        }
        EditText members = null, turn = null;
        YearMonth[] start = {c.start != null ? c.start : YearMonth.now()};
        YearMonth[] end = {c.end};
        if (jam) {
            u.label(f.body, "عدد الأعضاء (= عدد الأشهر)");
            members = u.number(f.body, c.members > 0 ? String.valueOf(c.members) : "", false);
            u.label(f.body, "ترتيب دورك في الاستلام");
            turn = u.number(f.body, c.myTurn > 0 ? String.valueOf(c.myTurn) : "", false);
            u.monthRow(f.body, "أول شهر للجمعية", start, null);
            u.hint(f.body, "في شهر دورك يُضاف مبلغ الاستلام (القسط × عدد الأعضاء) إلى دخل تلك الدورة.");
        } else {
            u.choiceRow(f.body, "الفئة", names, cat, null);
            YearMonth[] st = {c.start};
            start = st;
            u.monthRow(f.body, "يبدأ من", start, "الآن");
            u.monthRow(f.body, "آخر شهر (للأقساط)", end, "مستمر");
        }
        Switch remind = u.toggle(f.body, "ذكّرني قبل الموعد بيوم", c.remind);
        Switch active = u.toggle(f.body, "فعّال", existing == null || c.active);
        Cycle cy = d.cycle(LocalDate.now());
        Txn paidTxn = null;
        for (Txn t : d.txns) {
            if (existing != null && t.source == Txn.COMMITMENT && t.ref == c.id && cy.contains(t.date())) paidTxn = t;
        }
        Txn fPaid = paidTxn;
        Switch paid = u.toggle(f.body, "دُفع في هذه الدورة", paidTxn != null);
        u.hint(f.body, "يُسجَّل الدفع تلقائياً يوم الاستحقاق؛ فعّله إذا دفعت مبكراً.");

        YearMonth[] fStart = start;
        EditText fMembers = members, fTurn = turn;
        if (existing != null) {
            f.extra("حذف", () -> Form.confirm(this, "حذف «" + c.name + "»؟ الدفعات المسجلة سابقاً تبقى في الحركات.",
                    "حذف", () -> {
                        d.commitments.remove(c);
                        Store.save(this);
                        render();
                    }));
        }
        f.show("حفظ", () -> {
            String n = name.getText().toString().trim();
            double a = Ui.read(amount, -1);
            int dd = Ui.readInt(day, -1);
            if (n.isEmpty()) {
                name.setError("أدخل الاسم");
                return false;
            }
            if (a <= 0) {
                amount.setError("أدخل المبلغ");
                return false;
            }
            if (dd < 1 || dd > 31) {
                day.setError("من 1 إلى 31");
                return false;
            }
            if (jam) {
                int mem = Ui.readInt(fMembers, -1);
                int t = Ui.readInt(fTurn, -1);
                if (mem < 2 || mem > 60) {
                    fMembers.setError("من 2 إلى 60");
                    return false;
                }
                if (t < 1 || t > mem) {
                    fTurn.setError("من 1 إلى " + mem);
                    return false;
                }
                c.members = mem;
                c.myTurn = t;
                c.category = Category.FAMILY;
            } else {
                c.category = cats.get(cat[0]).id;
                c.end = end[0];
            }
            c.start = fStart[0];
            c.kind = kind;
            c.name = n;
            c.amount = Math.round(a * 100) / 100.0;
            c.day = dd;
            c.remind = remind.isChecked();
            c.active = active.isChecked();
            if (existing == null) {
                c.id = d.nextId();
                d.commitments.add(c);
            }
            if (paid.isChecked() && fPaid == null && c.appliesTo(cy.month)) {
                LocalDate due = cy.dateOfDay(c.day);
                d.payCommitment(c, due.isAfter(LocalDate.now()) ? LocalDate.now() : due);
            } else if (!paid.isChecked() && fPaid != null) {
                d.removeTxn(fPaid.id);
            }
            Store.save(this);
            render();
            return true;
        });
    }

}
