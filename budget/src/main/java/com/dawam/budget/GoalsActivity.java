package com.dawam.budget;

import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** أهداف الادخار: الإيداع يُخصم من ميزانية الدورة، والسحب يعود دخلاً لها */
public class GoalsActivity extends BaseActivity {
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
        Data d = Store.get(this);
        java.time.LocalDate hawl = d.settings.zakatStart;
        d.zakatDue(LocalDate.now());
        if (!java.util.Objects.equals(hawl, d.settings.zakatStart)) Store.save(this);
        render();
    }

    private void render() {
        Data d = Store.get(this);
        LocalDate today = LocalDate.now();
        Cycle cy = d.cycle(today);
        LinearLayout col = ui.page();
        LinearLayout stats = ui.tileRow(col);
        ((LinearLayout.LayoutParams) stats.getLayoutParams()).topMargin = 0;
        double target = 0;
        for (Goal g : d.goals) target += g.target;
        ui.mini(stats, Money.fmt(d.totalSaved()), "المدّخر", R.color.t_teal);
        ui.mini(stats, Money.fmt(target), "المستهدف", R.color.t_indigo);
        ui.mini(stats, Money.fmt(d.budget(cy).saved), "هذه الدورة", R.color.t_green);
        LinearLayout add = ui.tileRow(col);
        ((LinearLayout.LayoutParams) add.getLayoutParams()).bottomMargin = ui.dp(12);
        ui.action(add, R.drawable.ic_add, R.color.t_teal, "هدف جديد", v -> edit(null));

        if (d.goals.isEmpty()) {
            LinearLayout c = ui.card(col);
            ui.title(c, "ابدأ بهدف");
            ui.body(c, "مثل: صندوق طوارئ، سفر الصيف، دفعة سيارة. حدّد المبلغ والموعد، وسيحسب التطبيق كم تدّخر كل شهر.");
        } else {
            planCard(col, d, cy);
        }
        zakatCard(col, d, today);
        for (Goal g : d.goals) goalCard(col, d, g);
    }

    /** خطة الإيداع يوم الراتب: لكل هدف مبلغه الشهري، والأوفر تايم للهدف المختار */
    private void planCard(LinearLayout col, Data d, Cycle cy) {
        LinearLayout c = ui.section(col, "خطة الادخار الشهرية", R.drawable.ic_calendar, R.color.t_green);
        List<Data.PlanLine> plan = d.plan(cy);
        if (plan.isEmpty()) {
            ui.hint(c, "حدّد «الإيداع الشهري» لكل هدف (اضغط على الهدف)، فيذكّرك التطبيق يوم الراتب ويودعها بضغطة.");
        }
        for (Data.PlanLine p : plan) {
            String sub = p.rest() <= 0 ? "✓ أُودع هذا الشهر"
                    : p.done > 0 ? "أُودع " + Money.fmt(p.done) + " • باقي " + Money.fmt(p.rest()) : "لم يُودع بعد";
            if (p.overtime > 0) sub += " • منها أوفر تايم " + Money.fmt(p.overtime);
            ui.listRow(c, Icons.icon(p.goal.icon), Icons.color(p.goal.color), p.goal.name, sub,
                    Money.fmt(p.planned), getColor(p.rest() <= 0 ? R.color.ok : R.color.text), v -> edit(p.goal));
        }
        double rest = Data.planRest(plan);
        if (rest > 0) {
            ui.primary(c, "إيداع خطة هذا الشهر (" + Money.sar(rest) + ")", v -> {
                double t = d.depositPlan(cy, LocalDate.now());
                Store.save(this);
                Toast.makeText(this, "أُودع " + Money.sar(t), Toast.LENGTH_SHORT).show();
                render();
            });
        }
        // أين يذهب الأوفر تايم
        String[] names = new String[d.goals.size() + 1];
        int[] sel = {0};
        names[0] = "لا شيء (يبقى في المصروف)";
        for (int i = 0; i < d.goals.size(); i++) {
            names[i + 1] = d.goals.get(i).name;
            if (d.goals.get(i).id == d.settings.overtimeGoal) sel[0] = i + 1;
        }
        ui.choiceRow(c, "الأوفر تايم يُودَع في", names, sel, () -> {
            d.settings.overtimeGoal = sel[0] == 0 ? 0 : d.goals.get(sel[0] - 1).id;
            Store.save(this);
            render();
        });
        Budget b = d.budget(cy);
        if (b.overtime > 0) {
            ui.hint(c, "أوفر تايم " + Ar.monthName(b.overtimeMonth) + " نزل مع هذا الراتب: " + Money.sar(b.overtime));
        }
    }

    private void zakatCard(LinearLayout col, Data d, LocalDate today) {
        Settings s = d.settings;
        if (s.goldGram <= 0 || s.zakatStart == null) return;
        boolean due = !today.isBefore(Data.hawlEnd(s.zakatStart));
        LinearLayout c = ui.section(col, "الزكاة", R.drawable.ic_coins, R.color.t_amber);
        LocalDate end = Data.hawlEnd(s.zakatStart);
        if (due) {
            ui.listRow(c, R.drawable.ic_coins, R.color.t_amber, "حال الحول على مدخراتك",
                    "الزكاة 2.5% من " + Money.fmt(d.totalSaved()), Money.fmt(d.zakatAmount()), getColor(R.color.warn), null);
            ui.primary(c, "سجّلت دفع الزكاة", v -> payZakat(d));
        } else {
            long days = java.time.temporal.ChronoUnit.DAYS.between(today, end);
            ui.listRow(c, R.drawable.ic_coins, R.color.t_amber, "مدخراتك بلغت النصاب",
                    "يتم الحول " + Ar.shortDate(end) + " " + end.getYear() + " (" + Ar.afterDays((int) days) + ")",
                    Money.fmt(d.zakatAmount()), getColor(R.color.text), null);
        }
        ui.hint(c, "النصاب " + Money.sar(s.nisab()) + " حسب سعر الذهب في الإعدادات. للتقدير فقط.");
    }

    private void payZakat(Data d) {
        Form f = new Form(this, "دفع الزكاة");
        f.ui.label(f.body, "المبلغ المدفوع (ريال)");
        EditText a = f.ui.money(f.body, d.zakatAmount());
        f.ui.hint(f.body, "يُسجَّل مصروفاً في هذه الدورة ويبدأ حول جديد. إذا دفعتها من مدخراتك اسحب المبلغ من الهدف أولاً.");
        f.show("تسجيل", () -> {
            double v = Ui.read(a, -1);
            if (v <= 0) {
                a.setError("أدخل المبلغ");
                return false;
            }
            d.payZakat(v, LocalDate.now());
            Store.save(this);
            render();
            return true;
        });
    }

    private void goalCard(LinearLayout col, Data d, Goal g) {
        double saved = d.savedIn(g);
        LinearLayout c = ui.card(col);
        LinearLayout row = ui.listRow(c, Icons.icon(g.icon), Icons.color(g.color), g.name,
                Money.fmt(saved) + " من " + Money.fmt(g.target) + " ريال",
                Math.round(g.progress(saved) * 100) + "%", getColor(R.color.ok), v -> edit(g));
        row.setPadding(0, 0, 0, ui.dp(4));
        ui.progress(c, g.progress(saved), Icons.color(g.color), R.color.divider);
        YearMonth now = YearMonth.now();
        String plan;
        if (g.isYearlyFund()) {
            plan = "يُموّل الالتزامات السنوية (" + Money.fmt(d.yearlyTotal()) + " في السنة): ادّخر "
                    + Money.sar(d.monthlyOf(g)) + " شهرياً، ويُسحب منه تلقائياً عند موعد كل التزام.";
        } else if (saved >= g.target && g.target > 0) {
            plan = "🎉 تم الوصول للهدف";
        } else if (g.monthly > 0) {
            YearMonth by = g.reachBy(saved, now);
            plan = "خطتك " + Money.sar(g.monthly) + " شهرياً ← تصل في " + Ar.monthName(by);
            if (g.deadline != null && by.isAfter(g.deadline)) {
                plan += "\nتحتاج " + Money.sar(Math.ceil(g.monthlyNeeded(saved, now))) + " شهرياً للوصول في "
                        + Ar.monthName(g.deadline);
            }
        } else if (g.deadline != null) {
            plan = "ادّخر " + Money.sar(Math.ceil(g.monthlyNeeded(saved, now))) + " شهرياً للوصول في "
                    + Ar.monthName(g.deadline);
        } else {
            plan = "باقي " + Money.sar(Math.max(0, g.target - saved));
        }
        ui.hint(c, plan);
        items(c, g);
        LinearLayout btns = ui.tileRow(c);
        ui.action(btns, R.drawable.ic_add, R.color.t_green, "إيداع", v -> move(g, true));
        LinearLayout w = ui.action(btns, R.drawable.ic_expense, R.color.t_slate, "سحب", v -> move(g, false));
        w.setEnabled(saved > 0);
        w.setAlpha(saved > 0 ? 1f : 0.5f);
    }

    /** بنود الهدف (مثل بنود العرس) مع مجموع التقديرات */
    private void items(LinearLayout c, Goal g) {
        if (g.isYearlyFund()) return;
        if (!g.items.isEmpty()) {
            double est = g.itemsEstimate(), paid = g.itemsPaid();
            ui.label(c, "البنود (" + g.items.size() + ")").setPadding(0, ui.dp(8), 0, 0);
            for (Goal.Item it : g.items) {
                String sub = "التقدير " + Money.fmt(it.estimate) + (it.paid > 0 ? " • دُفع " + Money.fmt(it.paid) : "");
                ui.listRow(c, it.paid >= it.estimate && it.estimate > 0 ? R.drawable.ic_check : R.drawable.ic_list,
                        it.paid >= it.estimate && it.estimate > 0 ? R.color.t_green : R.color.t_slate, it.name, sub,
                        Money.fmt(it.estimate), getColor(R.color.text), v -> editItem(g, it));
            }
            String sum = "مجموع التقديرات " + Money.sar(est) + (paid > 0 ? " • دُفع " + Money.fmt(paid) : "");
            if (est > g.target + 0.5) sum += "\n⚠ أكثر من الهدف بـ " + Money.sar(est - g.target) + "؛ ارفع الهدف أو راجع البنود";
            android.widget.TextView t = ui.hint(c, sum);
            if (est > g.target + 0.5) t.setTextColor(getColor(R.color.warn));
        }
        ui.secondary(c, g.items.isEmpty() ? "+ تقسيم الهدف إلى بنود (مثل المهر، القاعة، الأثاث)" : "+ بند", v -> editItem(g, null));
    }

    private void editItem(Goal g, Goal.Item existing) {
        Goal.Item it = existing != null ? existing : new Goal.Item();
        Form f = new Form(this, existing != null ? it.name : "بند جديد في " + g.name);
        f.ui.label(f.body, "اسم البند");
        EditText name = f.ui.field(f.body, it.name, "مثلاً: القاعة، الذهب، الأثاث");
        f.ui.label(f.body, "التكلفة التقديرية (ريال)");
        EditText est = f.ui.money(f.body, it.estimate);
        f.ui.label(f.body, "ما دُفع منه حتى الآن (ريال)");
        EditText paid = f.ui.money(f.body, it.paid);
        if (existing != null) {
            f.extra("حذف", () -> {
                g.items.remove(it);
                Store.save(this);
                render();
            });
        }
        f.show("حفظ", () -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                name.setError("أدخل الاسم");
                return false;
            }
            it.name = n;
            it.estimate = Math.max(0, Ui.read(est, 0));
            it.paid = Math.max(0, Ui.read(paid, 0));
            if (existing == null) g.items.add(it);
            Store.save(this);
            render();
            return true;
        });
    }

    private void move(Goal g, boolean deposit) {
        Data d = Store.get(this);
        double saved = d.savedIn(g);
        Form f = new Form(this, (deposit ? "إيداع في " : "سحب من ") + g.name);
        f.ui.label(f.body, "المبلغ (ريال)");
        Cycle cy = d.cycle(LocalDate.now());
        double suggest = 0;
        if (deposit) {
            for (Data.PlanLine p : d.plan(cy)) if (p.goal == g) suggest = p.rest();
        }
        EditText amount = f.ui.money(f.body, suggest);
        if (!deposit) f.ui.hint(f.body, "المتاح للسحب: " + Money.sar(saved) + ". يُضاف المبلغ إلى دخل هذه الدورة.");
        else f.ui.hint(f.body, "يُخصم من المتبقي في هذه الدورة."
                + (suggest > 0 ? " المبلغ المقترح هو الباقي من خطة هذا الشهر." : ""));
        amount.requestFocus();
        f.show(deposit ? "إيداع" : "سحب", () -> {
            double a = Ui.read(amount, -1);
            if (a <= 0 || (!deposit && a > saved + 0.004)) {
                amount.setError(a <= 0 ? "أدخل المبلغ" : "أكثر من المدّخر");
                return false;
            }
            if (deposit) {
                Txn t = d.deposit(g, a, LocalDate.now());
                if (!t.smsKey.isEmpty()) {
                    Toast.makeText(this, "رُبط برسالة البنك لنفس المبلغ، ولم يُخصم مرتين", Toast.LENGTH_LONG).show();
                }
            } else {
                d.withdraw(g, a, LocalDate.now());
            }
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
        EditText target = null, monthly = null;
        if (!g.isYearlyFund()) {
            u.label(f.body, "المبلغ المستهدف (ريال)");
            target = u.money(f.body, g.target);
        }
        u.label(f.body, "مدّخر مسبقاً قبل استخدام التطبيق (اختياري)");
        EditText initial = u.money(f.body, g.initial);
        YearMonth[] deadline = {g.deadline};
        if (!g.isYearlyFund()) {
            u.monthRow(f.body, "الموعد المستهدف", deadline, "بلا موعد");
            u.label(f.body, "الإيداع الشهري يوم الراتب (اختياري)");
            monthly = u.money(f.body, g.monthly);
            double need = g.monthlyNeeded(d.savedIn(g), YearMonth.now());
            u.hint(f.body, need > 0 ? "للوصول في الموعد تحتاج " + Money.sar(Math.ceil(need)) + " شهرياً."
                    : "يظهر في خطة الادخار ويذكّرك به التطبيق يوم الراتب.");
        }
        int[] icon = {0};
        for (int i = 0; i < ICON_NAMES.length; i++) if (ICON_NAMES[i].equals(g.icon)) icon[0] = i;
        if (!g.isYearlyFund()) u.choiceRow(f.body, "الأيقونة", ICON_LABELS, icon, null);
        if (existing != null) {
            f.extra("حذف", () -> Form.confirm(this, "حذف الهدف «" + g.name + "»؟ حركات الإيداع تبقى في السجل.",
                    "حذف", () -> {
                        d.goals.remove(g);
                        if (d.settings.overtimeGoal == g.id) d.settings.overtimeGoal = 0;
                        Store.save(this);
                        render();
                    }));
        }
        EditText fTarget = target, fMonthly = monthly;
        f.show("حفظ", () -> {
            String n = name.getText().toString().trim();
            double t = fTarget == null ? g.target : Ui.read(fTarget, -1);
            if (n.isEmpty()) {
                name.setError("أدخل الاسم");
                return false;
            }
            if (fTarget != null && t <= 0) {
                fTarget.setError("أدخل المبلغ");
                return false;
            }
            g.name = n;
            g.target = t;
            g.initial = Math.max(0, Ui.read(initial, 0));
            if (!g.isYearlyFund()) {
                g.deadline = deadline[0];
                g.icon = ICON_NAMES[icon[0]];
                g.monthly = Math.max(0, Ui.read(fMonthly, 0));
            }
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
