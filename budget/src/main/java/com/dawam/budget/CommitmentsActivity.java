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
public class CommitmentsActivity extends BaseActivity {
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

        yearly(col, d, today);
        subscriptions(col, d, today);

        List<Commitment> others = new java.util.ArrayList<>();
        for (Commitment c : d.commitments) if (!c.appliesTo(b.cycle.month)) others.add(c);
        if (!others.isEmpty()) {
            LinearLayout o = ui.section(col, "متوقفة أو منتهية أو لم تبدأ", R.drawable.ic_repeat, R.color.t_slate);
            for (Commitment c : others) row(o, d, c, null, b.cycle.month);
        }
    }

    /** الالتزامات السنوية: موعدها القادم وما يُدّخر لها كل شهر في «صندوق المصاريف السنوية» */
    private void yearly(LinearLayout col, Data d, LocalDate today) {
        List<Commitment> ys = new java.util.ArrayList<>();
        for (Commitment c : d.commitments) if (c.yearly && c.active) ys.add(c);
        if (ys.isEmpty()) return;
        ys.sort((x, y) -> x.nextYearlyDue(today).compareTo(y.nextYearlyDue(today)));
        LinearLayout c = ui.section(col, "التزامات سنوية", R.drawable.ic_repeat, R.color.t_purple);
        for (Commitment y : ys) {
            LocalDate due = y.nextYearlyDue(today);
            long days = java.time.temporal.ChronoUnit.DAYS.between(today, due);
            ui.listRow(c, Icons.icon(d.category(y.category).icon), Icons.color(d.category(y.category).color), y.name,
                    "القادم " + Ar.shortDate(due) + " " + due.getYear() + " (" + Ar.afterDays((int) days) + ")",
                    Money.fmt(y.amount), getColor(R.color.text), v -> edit(y, y.kind));
        }
        Goal fund = d.yearlyFund(false);
        double saved = fund == null ? 0 : d.savedIn(fund);
        ui.hint(c, "المجموع " + Money.sar(d.yearlyTotal()) + " في السنة. ادّخر "
                + Money.sar(Math.ceil(d.yearlyTotal() / 12.0)) + " شهرياً في «" + (fund == null ? "صندوق المصاريف السنوية" : fund.name)
                + "» (فيه الآن " + Money.fmt(saved) + ")، ويُسحب منه تلقائياً عند موعد كل التزام فلا يُثقل راتب ذلك الشهر.");
    }

    /** مدفوعات تتكرر كل شهر بنفس المبلغ ولم تُضف كالتزام */
    private void subscriptions(LinearLayout col, Data d, LocalDate today) {
        List<Data.Subscription> subs = d.subscriptions(today);
        if (subs.isEmpty()) return;
        LinearLayout c = ui.section(col, "اشتراكات مقترحة", R.drawable.ic_bolt, R.color.t_teal);
        ui.hint(c, "دفعات تكررت بنفس المبلغ في آخر الدورات. أضفها كالتزام لتُحجز من الراتب مسبقاً.");
        for (Data.Subscription sub : subs) {
            LinearLayout r = ui.listRow(c, Icons.icon(d.category(sub.category).icon),
                    Icons.color(d.category(sub.category).color), sub.name,
                    "تكرر في " + sub.cycles + " دورات • يوم " + sub.day, Money.fmt(sub.amount), getColor(R.color.text),
                    v -> Form.confirm(this, "إضافة «" + sub.name + "» كالتزام شهري بمبلغ " + Money.sar(sub.amount)
                            + " يوم " + sub.day + "؟", "إضافة", () -> {
                        Commitment cm = new Commitment();
                        cm.id = d.nextId();
                        cm.name = sub.name;
                        cm.amount = sub.amount;
                        cm.day = sub.day;
                        cm.category = sub.category;
                        cm.start = d.cycle(today).next(d.settings.payday).month;
                        d.commitments.add(cm);
                        Store.save(this);
                        render();
                    }));
            r.setOnLongClickListener(v -> {
                dismiss(d, sub);
                return true;
            });
        }
        ui.secondary(c, "ليست اشتراكات، إخفاء الاقتراحات", v -> {
            for (Data.Subscription sub : subs) d.dismissedSubs.add(Data.merchantKey(sub.name));
            Store.save(this);
            render();
        });
    }

    private void dismiss(Data d, Data.Subscription sub) {
        Form.confirm(this, "إخفاء اقتراح «" + sub.name + "»؟", "إخفاء", () -> {
            d.dismissedSubs.add(Data.merchantKey(sub.name));
            Store.save(this);
            render();
        });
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
            if (c.yearly) sub.append(" • سنوي في ").append(Ar.monthOnly(c.dueMonth));
            int left = c.monthsLeft(m);
            if (left >= 0 && !c.yearly) {
                sub.append(" • باقي ").append(Ar.months(left + 1)).append(" (").append(Money.fmt(c.remainingTotal(m)))
                        .append(")");
            }
        }
        int icon = c.kind == Commitment.JAMIYA ? R.drawable.ic_coins : Icons.icon(d.category(c.category).icon);
        int color = c.kind == Commitment.JAMIYA ? R.color.t_amber
                : due != null && due.paid ? R.color.t_green : Icons.color(d.category(c.category).color);
        ui.listRow(p, icon, color, c.name, sub.toString(), Money.fmt(c.amount),
                getColor(due != null && due.paid ? R.color.ok : R.color.text), v -> edit(c, c.kind));
    }

    /** حاسبة السداد المبكر للأقساط: كم شهراً توفّر إذا زدت القسط (تقريبية، دون حساب الأرباح) */
    private void loanCalc(LinearLayout p, Commitment c, EditText amount) {
        YearMonth now = YearMonth.now();
        int left = c.monthsLeft(now);
        if (left < 0 || c.kind == Commitment.JAMIYA) return;
        Ui u = new Ui(this);
        double total = c.remainingTotal(now);
        u.hint(p, "المتبقي " + Money.sar(total) + " على " + Ar.months(left + 1) + "، وينتهي في " + Ar.monthName(c.end) + ".");
        u.label(p, "لو زدت شهرياً (ريال)");
        EditText extra = u.money(p, 0);
        android.widget.TextView out = u.hint(p, "اكتب مبلغاً لترى متى ينتهي القسط.");
        extra.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int x) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int x) {
            }

            public void afterTextChanged(android.text.Editable s) {
                double x = Ui.read(extra, 0), a = Ui.read(amount, c.amount);
                if (x <= 0 || a <= 0) {
                    out.setText("اكتب مبلغاً لترى متى ينتهي القسط.");
                    return;
                }
                int months = (int) Math.ceil(total / (a + x) - 1e-9);
                int saved = left + 1 - months;
                out.setText(saved <= 0 ? "لن يقصّر المدة شهراً كاملاً."
                        : "ينتهي في " + Ar.monthName(now.plusMonths(months - 1)) + " بدلاً من " + Ar.monthName(c.end)
                        + " (أبكر بـ " + Ar.months(saved) + "). تقريبي: اسأل البنك عن مبلغ السداد المبكر، فقد تُخصم أرباح الأشهر المتبقية.");
            }
        });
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
        }
        android.widget.RadioGroup freq = null;
        int[] dueMonth = {Math.max(0, c.dueMonth - 1)};
        if (!jam) {
            u.label(f.body, "التكرار");
            freq = u.segments(f.body, new String[]{"شهري", "سنوي"}, c.yearly ? 1 : 0);
            LinearLayout monthly = u.column(f.body), yearlyBox = u.column(f.body);
            u.monthRow(monthly, "آخر شهر (للأقساط)", end, "مستمر");
            loanCalc(monthly, c, amount);
            String[] months = new String[12];
            for (int i = 0; i < 12; i++) months[i] = Ar.monthOnly(i + 1);
            u.choiceRow(yearlyBox, "شهر الاستحقاق", months, dueMonth, null);
            u.hint(yearlyBox, "مثل تجديد الاستمارة أو التأمين. يُقسَّم على 12 شهراً ويُدّخر في «صندوق المصاريف السنوية»، "
                    + "ثم يُدفع منه في موعده.");
            android.widget.RadioGroup fFreq = freq;
            Runnable sync = () -> {
                boolean y = Ui.selectedIndex(fFreq) == 1;
                monthly.setVisibility(y ? android.view.View.GONE : android.view.View.VISIBLE);
                yearlyBox.setVisibility(y ? android.view.View.VISIBLE : android.view.View.GONE);
            };
            freq.setOnCheckedChangeListener((g, id) -> sync.run());
            sync.run();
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
        android.widget.LinearLayout howBox = u.column(f.body);
        int[] method = {Data.PAY_ACCOUNT};
        Txn[] bank = {null};
        Switch cashSw = null;
        if (paidTxn == null) {
            u.payMethod(howBox, d, c.amount, false, method, bank, null);
        } else if (paidTxn.smsKey.isEmpty()) {
            cashSw = u.toggle(howBox, "دُفع نقداً من الكاش (لا يُخصم مرة ثانية)", paidTxn.cash);
        } else {
            u.hint(howBox, "مربوط برسالة البنك، ولن يُحسب مرتين.");
        }
        Switch fCash = cashSw;
        howBox.setVisibility(paid.isChecked() ? android.view.View.VISIBLE : android.view.View.GONE);
        Ui.onToggle(paid, () -> howBox.setVisibility(paid.isChecked() ? android.view.View.VISIBLE : android.view.View.GONE));

        YearMonth[] fStart = start;
        EditText fMembers = members, fTurn = turn;
        android.widget.RadioGroup fFreq = freq;
        if (existing != null) {
            f.extra("حذف", () -> Form.confirm(this, "حذف «" + c.name + "»؟ الدفعات المسجلة سابقاً تبقى في الحركات.",
                    "حذف", () -> {
                        d.commitments.remove(c);
                        d.syncYearlyFund();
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
                c.yearly = Ui.selectedIndex(fFreq) == 1;
                c.dueMonth = dueMonth[0] + 1;
                c.end = c.yearly ? null : end[0];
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
            d.syncYearlyFund();
            if (paid.isChecked() && fPaid == null && c.appliesIn(cy)) {
                LocalDate due = cy.dateOfDay(c.day);
                d.payCommitmentWith(c, cy, due.isAfter(LocalDate.now()) ? LocalDate.now() : due, method[0], bank[0]);
            } else if (paid.isChecked() && fPaid != null && fCash != null) {
                fPaid.cash = fCash.isChecked();
            } else if (!paid.isChecked() && fPaid != null) {
                d.unpayCommitment(c, cy);
            }
            Store.save(this);
            render();
            return true;
        });
    }

}
