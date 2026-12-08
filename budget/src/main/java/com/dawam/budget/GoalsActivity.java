package com.dawam.budget;

import android.app.Activity;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.time.LocalDate;
import java.time.YearMonth;

/** أهداف الادخار: الإيداع يُخصم من ميزانية الدورة، والسحب يعود دخلاً لها */
public class GoalsActivity extends Activity {
    private Ui ui;

    private static final String[] ICON_NAMES = {"goal", "plane", "car", "home", "gift", "book", "phone", "heart",
            "wallet", "family"};
    private static final String[] ICON_LABELS = {"هدف", "سفر", "سيارة", "منزل", "هدية", "تعليم", "جوال", "صحة",
            "طوارئ", "عائلة"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("أهداف الادخار");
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
        double target = 0;
        for (Goal g : d.goals) target += g.target;
        ui.mini(stats, Money.fmt(d.totalSaved()), "المدّخر", R.color.t_teal);
        ui.mini(stats, Money.fmt(target), "المستهدف", R.color.t_indigo);
        ui.mini(stats, Money.fmt(d.budget(d.cycle(LocalDate.now())).saved), "هذه الدورة", R.color.t_green);
        LinearLayout add = ui.tileRow(col);
        ((LinearLayout.LayoutParams) add.getLayoutParams()).bottomMargin = ui.dp(12);
        ui.action(add, R.drawable.ic_add, R.color.t_teal, "هدف جديد", v -> edit(null));

        if (d.goals.isEmpty()) {
            LinearLayout c = ui.card(col);
            ui.title(c, "ابدأ بهدف");
            ui.body(c, "مثل: صندوق طوارئ، سفر الصيف، دفعة سيارة. حدّد المبلغ والموعد، وسيحسب التطبيق كم تدّخر كل شهر.");
        }
        for (Goal g : d.goals) goalCard(col, d, g);
    }

    private void goalCard(LinearLayout col, Data d, Goal g) {
        double saved = d.savedIn(g);
        LinearLayout c = ui.card(col);
        LinearLayout row = ui.listRow(c, Icons.icon(g.icon), Icons.color(g.color), g.name,
                Money.fmt(saved) + " من " + Money.fmt(g.target) + " ريال",
                Math.round(g.progress(saved) * 100) + "%", getColor(R.color.ok), v -> edit(g));
        row.setPadding(0, 0, 0, ui.dp(4));
        ui.progress(c, g.progress(saved), Icons.color(g.color), R.color.divider);
        String plan;
        if (saved >= g.target && g.target > 0) {
            plan = "🎉 تم الوصول للهدف";
        } else if (g.deadline != null) {
            plan = "ادّخر " + Money.sar(Math.ceil(g.monthlyNeeded(saved, YearMonth.now()))) + " شهرياً للوصول في "
                    + Ar.monthName(g.deadline);
        } else {
            plan = "باقي " + Money.sar(Math.max(0, g.target - saved));
        }
        ui.hint(c, plan);
        LinearLayout btns = ui.tileRow(c);
        ui.action(btns, R.drawable.ic_add, R.color.t_green, "إيداع", v -> move(g, true));
        LinearLayout w = ui.action(btns, R.drawable.ic_expense, R.color.t_slate, "سحب", v -> move(g, false));
        w.setEnabled(saved > 0);
        w.setAlpha(saved > 0 ? 1f : 0.5f);
    }

    private void move(Goal g, boolean deposit) {
        Data d = Store.get(this);
        double saved = d.savedIn(g);
        Form f = new Form(this, (deposit ? "إيداع في " : "سحب من ") + g.name);
        f.ui.label(f.body, "المبلغ (ريال)");
        EditText amount = f.ui.money(f.body, 0);
        if (!deposit) f.ui.hint(f.body, "المتاح للسحب: " + Money.sar(saved) + ". يُضاف المبلغ إلى دخل هذه الدورة.");
        else f.ui.hint(f.body, "يُخصم من المتبقي في هذه الدورة.");
        amount.requestFocus();
        f.show(deposit ? "إيداع" : "سحب", () -> {
            double a = Ui.read(amount, -1);
            if (a <= 0 || (!deposit && a > saved + 0.004)) {
                amount.setError(a <= 0 ? "أدخل المبلغ" : "أكثر من المدّخر");
                return false;
            }
            if (deposit) d.deposit(g, a, LocalDate.now());
            else d.withdraw(g, a, LocalDate.now());
            Store.save(this);
            render();
            return true;
        });
    }

    private void edit(Goal existing) {
        Data d = Store.get(this);
        Goal g = existing != null ? existing : new Goal();
        Form f = new Form(this, existing != null ? "تعديل الهدف" : "هدف جديد");
        Ui u = f.ui;
        u.label(f.body, "اسم الهدف");
        EditText name = u.field(f.body, g.name, "مثلاً: صندوق الطوارئ");
        u.label(f.body, "المبلغ المستهدف (ريال)");
        EditText target = u.money(f.body, g.target);
        u.label(f.body, "مدّخر مسبقاً قبل استخدام التطبيق (اختياري)");
        EditText initial = u.money(f.body, g.initial);
        YearMonth[] deadline = {g.deadline};
        u.monthRow(f.body, "الموعد المستهدف", deadline, "بلا موعد");
        int[] icon = {0};
        for (int i = 0; i < ICON_NAMES.length; i++) if (ICON_NAMES[i].equals(g.icon)) icon[0] = i;
        u.choiceRow(f.body, "الأيقونة", ICON_LABELS, icon, null);
        if (existing != null) {
            f.extra("حذف", () -> Form.confirm(this, "حذف الهدف «" + g.name + "»؟ حركات الإيداع تبقى في السجل.",
                    "حذف", () -> {
                        d.goals.remove(g);
                        Store.save(this);
                        render();
                    }));
        }
        f.show("حفظ", () -> {
            String n = name.getText().toString().trim();
            double t = Ui.read(target, -1);
            if (n.isEmpty()) {
                name.setError("أدخل الاسم");
                return false;
            }
            if (t <= 0) {
                target.setError("أدخل المبلغ");
                return false;
            }
            g.name = n;
            g.target = t;
            g.initial = Math.max(0, Ui.read(initial, 0));
            g.deadline = deadline[0];
            g.icon = ICON_NAMES[icon[0]];
            if (existing == null) {
                g.id = d.nextId();
                g.color = (d.goals.size() * 2 + 6) % Category.COLORS;
                d.goals.add(g);
            }
            Store.save(this);
            render();
            return true;
        });
    }

}
