package com.dawam.budget;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.List;

/** الشاشة الرئيسية: المتبقي من الراتب، المسموح اليومي، التنبيهات، الفئات، وآخر الحركات */
public class MainActivity extends BaseActivity {
    static final String EXTRA_REVIEW = "review";
    private Ui ui;
    private long pendingReview;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        if (!Store.get(this).settings.setupDone) {
            startActivity(new Intent(this, SetupActivity.class));
        }
        if (b == null) pendingReview = getIntent().getLongExtra(EXTRA_REVIEW, 0);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        pendingReview = i.getLongExtra(EXTRA_REVIEW, 0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Data d = Store.get(this);
        if (d.settings.setupDone) {
            Overtime.refresh(this);
            if (d.autoPayDue(LocalDate.now()) > 0) Store.save(this);
            ActionReceiver.schedule(this);
        }
        render();
        if (pendingReview != 0) {
            Txn t = d.txn(pendingReview);
            pendingReview = 0;
            if (t != null) getWindow().getDecorView().post(() -> Review.show(this, t, this::render));
        }
    }

    private void render() {
        Data d = Store.get(this);
        LocalDate today = LocalDate.now();
        Budget b = d.budget(d.cycle(today));
        LinearLayout col = ui.page();
        bottomBar(col);

        if (!d.settings.setupDone || d.settings.salary <= 0) setupCard(col);
        undoBar(col, d);
        salaryWait(col, d, today);
        hero(col, b, today);

        // المسموح اليوم + الأوفر تايم
        LinearLayout r1 = ui.tileRow(col);
        double spentToday = Budget.spentOn(d.txns, today);
        double[] wk = b.week(d.txns, today);
        double dayStart = b.dayBudget(d.txns, today);
        double over = spentToday - dayStart;
        double tmr = b.tomorrow(today);
        String weekLine = "\nباقي الأسبوع " + Money.fmt(Math.round(Math.max(0, wk[0] - wk[1])));
        if (over >= 1 && spentToday > 0) {
            ui.stat(r1, R.drawable.ic_calendar, R.color.t_red, "تجاوزت اليوم", Money.sar(Math.round(over)),
                    "صرفت " + Money.fmt(Math.round(spentToday)) + " من " + Money.fmt(Math.round(dayStart))
                            + (tmr >= 0 ? "\nغداً المسموح " + Money.fmt(Math.round(tmr)) : "\nالراتب غداً"));
        } else {
            ui.stat(r1, R.drawable.ic_calendar, R.color.t_blue, "المسموح اليوم", Money.sar(b.leftToday(d.txns, today)),
                    (spentToday > 0 ? "صرفت " + Money.fmt(Math.round(spentToday)) + " من " + Money.fmt(Math.round(dayStart))
                            : "لا مصاريف اليوم") + weekLine);
        }
        Budget next = d.budget(b.cycle.next(d.settings.payday));
        String otSub;
        double otShown;
        if (b.overtime > 0) {
            otShown = b.overtime;
            otSub = "أوفر تايم " + Ar.monthOnly(b.overtimeMonth.getMonthValue()) + " • نزل مع هذا الراتب";
        } else {
            otShown = next.overtime;
            otSub = "أوفر تايم " + Ar.monthOnly(next.overtimeMonth.getMonthValue()) + " • يُصرف "
                    + Ar.shortDate(next.cycle.start);
        }
        ui.stat(r1, R.drawable.ic_trend, R.color.t_purple, b.overtime > 0 ? "الأوفر تايم" : "الأوفر تايم القادم",
                Money.sar(otShown), otSub);
        r1.getChildAt(1).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)
                .putExtra(SettingsActivity.EXTRA_SECTION, "overtime")));
        r1.getChildAt(1).setForeground(getDrawable(R.drawable.tile_ripple));

        // الالتزامات + الادخار
        LinearLayout r2 = ui.tileRow(col);
        ui.stat(r2, R.drawable.ic_repeat, R.color.t_indigo, "الالتزامات", Money.sar(b.commitments),
                b.reserved > 0 ? "باقي منها " + Money.fmt(b.reserved) : "مدفوعة كلها");
        r2.getChildAt(0).setOnClickListener(v -> startActivity(new Intent(this, CommitmentsActivity.class)));
        r2.getChildAt(0).setForeground(getDrawable(R.drawable.tile_ripple));
        ui.stat(r2, R.drawable.ic_goal, R.color.t_teal, "ادخرت هذه الدورة", Money.sar(b.saved),
                d.goals.isEmpty() ? "أضف هدفاً" : "مجموع الأهداف " + Money.fmt(d.totalSaved()));
        r2.getChildAt(1).setOnClickListener(v -> startActivity(new Intent(this, GoalsActivity.class)));
        r2.getChildAt(1).setForeground(getDrawable(R.drawable.tile_ripple));

        // أزرار الإضافة
        LinearLayout acts = ui.tileRow(col);
        ((LinearLayout.LayoutParams) acts.getLayoutParams()).topMargin = ui.dp(12);
        ((LinearLayout.LayoutParams) acts.getLayoutParams()).bottomMargin = ui.dp(12);
        ui.action(acts, R.drawable.ic_expense, R.color.t_orange, "مصروف", v -> add(Txn.EXPENSE));
        ui.action(acts, R.drawable.ic_income, R.color.t_green, "دخل", v -> add(Txn.INCOME));

        reviewCard(col, d);
        double cash = d.cashBalance();
        Budget.CatState cs = b.categories.get(Category.CASH);
        double withdrawn = cs == null ? 0 : cs.spent + b.cashSpent;
        if (cash > 0.5 || withdrawn > 0.5) {
            LinearLayout cc = ui.card(col);
            ((LinearLayout.LayoutParams) cc.getLayoutParams()).bottomMargin = ui.dp(12);
            String sub = withdrawn > 0.5
                    ? "سحبت " + Money.fmt(withdrawn) + " • سجّلت منه " + Money.fmt(b.cashSpent)
                    + "\nسجّل ما تدفعه منه واختر «دفعت نقداً»"
                    : "سجّل ما تدفعه نقداً واختر «دفعت نقداً»";
            ui.listRow(cc, R.drawable.ic_money, R.color.t_green, "الكاش معك", sub, Money.sar(cash),
                    getColor(R.color.ok), v -> add(Txn.EXPENSE));
        }

        alerts(col, d, b, today);
        categories(col, d, b);
        recent(col, d, b);
    }

    /** شريط سفلي ثابت للأقسام (بدلاً من قائمة الأدوات أسفل الصفحة) */
    private void bottomBar(LinearLayout col) {
        android.widget.ScrollView sv = (android.widget.ScrollView) col.getParent();
        android.view.ViewGroup content = (android.view.ViewGroup) sv.getParent();
        content.removeView(sv);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(getColor(R.color.card));
        bar.setElevation(ui.dp(8));
        bar.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), ui.dp(6));
        Object[][] items = {
                {R.drawable.ic_repeat, "الالتزامات", CommitmentsActivity.class},
                {R.drawable.ic_goal, "الأهداف", GoalsActivity.class},
                {R.drawable.ic_receipt, "الديون", DebtsActivity.class},
                {R.drawable.ic_pie, "التقارير", ReportsActivity.class},
                {R.drawable.ic_tune, "الإعدادات", SettingsActivity.class}};
        for (Object[] it : items) {
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, ui.dp(4), 0, ui.dp(2));
            ImageView iv = new ImageView(this);
            iv.setImageResource((int) it[0]);
            iv.setImageTintList(ColorStateList.valueOf(getColor(R.color.muted)));
            cell.addView(iv, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));
            TextView tv = new TextView(this);
            tv.setText((String) it[1]);
            tv.setTextSize(12);
            tv.setTextColor(getColor(R.color.muted));
            tv.setGravity(Gravity.CENTER);
            cell.addView(tv, new LinearLayout.LayoutParams(-2, -2));
            android.util.TypedValue tv2 = new android.util.TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv2, true);
            cell.setBackgroundResource(tv2.resourceId);
            Class<?> target = (Class<?>) it[2];
            cell.setOnClickListener(v -> startActivity(new Intent(this, target)));
            bar.addView(cell, new LinearLayout.LayoutParams(0, ui.dp(58), 1));
        }
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        content.addView(root, new android.widget.FrameLayout.LayoutParams(-1, -1));
    }

    /** تراجع عن آخر حذف (خلال دقيقة) */
    private void undoBar(LinearLayout col, Data d) {
        if (d.trash == null || System.currentTimeMillis() - d.trashAt > 60_000L) return;
        LinearLayout c = ui.card(col);
        ((LinearLayout.LayoutParams) c.getLayoutParams()).bottomMargin = ui.dp(12);
        Txn t = d.trash;
        ui.listRow(c, R.drawable.ic_receipt, R.color.t_slate, "حُذفت «" + (t.note.isEmpty() ? "حركة" : t.note) + "»",
                "اضغط هنا للتراجع", Money.fmt(t.amount), getColor(R.color.primary), v -> {
                    if (d.undoDelete() != null) {
                        Store.save(this);
                        Toast.makeText(this, "أُعيدت الحركة", Toast.LENGTH_SHORT).show();
                    }
                    render();
                });
    }

    /** موعد الراتب حلّ ولم تصل رسالته */
    private void salaryWait(LinearLayout col, Data d, LocalDate today) {
        java.time.YearMonth m = d.waitingSalary(today);
        if (m == null) return;
        LinearLayout c = ui.card(col);
        ((LinearLayout.LayoutParams) c.getLayoutParams()).bottomMargin = ui.dp(12);
        ui.title(c, "لم يصل راتب " + Ar.monthOnly(m.getMonthValue()) + " بعد");
        ui.hint(c, "تبقى الدورة الحالية مستمرة حتى تصل رسالة الراتب. إذا نزل ولم تصلك رسالته اضغط الزر.");
        ui.primary(c, "وصل الراتب", v -> {
            java.time.YearMonth got = d.salaryArrived(d.settings.salary, today);
            Store.save(this);
            if (got != null) {
                Cycle cy = d.cycle(got);
                if (cy.contains(today)) ActionReceiver.newCycle(this, d, cy);
            }
            render();
        });
    }

    /** عمليات تنتظر تحديد نوعها */
    private void reviewCard(LinearLayout col, Data d) {
        List<Txn> q = d.reviewQueue();
        if (q.isEmpty()) return;
        LinearLayout c = ui.section(col, "ما هذه العمليات؟ (" + q.size() + ")", R.drawable.ic_sms, R.color.t_amber);
        ui.hint(c, "تُحسب مصروفاً حتى تحددها: اضغط على العملية واختر مصروف، أو تحويل لحسابك، أو سداد، أو ادخار.");
        for (int i = 0; i < Math.min(5, q.size()); i++) {
            Txn t = q.get(i);
            ui.listRow(c, R.drawable.ic_sms, R.color.t_amber, t.note.isEmpty() ? "عملية بنكية" : t.note,
                    Review.reason(d, t) + " • " + Ui.dateText(t.date()), Money.fmt(t.amount), getColor(R.color.text),
                    v -> Review.show(this, t, this::render));
        }
    }

    private void setupCard(LinearLayout col) {
        LinearLayout c = ui.card(col);
        c.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.setup_bg)));
        ui.title(c, "ابدأ بإدخال راتبك");
        ui.body(c, "أدخل الراتب ويوم نزوله لحساب المتبقي والمسموح اليومي.");
        ui.primary(c, "إعداد الميزانية", v -> startActivity(new Intent(this, SetupActivity.class)));
    }

    private void hero(LinearLayout col, Budget b, LocalDate today) {
        int colorRes = b.income() <= 0 ? R.color.t_slate : b.remaining() < 0 ? R.color.t_red
                : b.remainingRatio() < 0.15 ? R.color.t_amber : R.color.t_green;
        LinearLayout h = new LinearLayout(this, null, 0, R.style.Tile);
        h.setBackgroundTintList(ColorStateList.valueOf(getColor(colorRes)));
        h.setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(18));
        col.addView(h, Ui.wide());

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this, null, 0, R.style.TileIcon);
        iv.setImageResource(R.drawable.ic_wallet);
        head.addView(iv, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
        TextView label = new TextView(this, null, 0, R.style.TileLabel);
        label.setText("المتبقي من الراتب");
        label.setTextSize(15);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, -2, 1);
        llp.setMarginStart(ui.dp(10));
        head.addView(label, llp);
        TextView cyc = new TextView(this, null, 0, R.style.TileSub);
        cyc.setText(b.cycle.label());
        cyc.setBackgroundResource(R.drawable.icon_halo);
        cyc.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        head.addView(cyc, new LinearLayout.LayoutParams(-2, -2));
        h.addView(head, Ui.wide());

        TextView value = new TextView(this, null, 0, R.style.TileValue);
        value.setText(Money.sar(b.remaining()));
        value.setTextSize(36);
        value.setAutoSizeTextTypeUniformWithConfiguration(16, 36, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams vlp = Ui.wide();
        vlp.topMargin = ui.dp(10);
        h.addView(value, vlp);

        ui.progress(h, b.remainingRatio(), R.color.on_tile, R.color.icon_halo);

        int left = b.cycle.daysLeft(today);
        TextView sub = new TextView(this, null, 0, R.style.TileSub);
        sub.setTextSize(13);
        sub.setText("من دخل " + Money.sar(b.income()) + "\n"
                + (left == 1 ? "الراتب غداً" : "باقي " + Ar.days(left) + " على الراتب") + " ("
                + Ar.shortDate(b.cycle.nextPayday()) + ")");
        Data dd = Store.get(this);
        double fc = b.forecast(dd.txns, today, dd.settings.reviewAbove > 0 ? dd.settings.reviewAbove : 1000);
        if (!Double.isNaN(fc) && left > 1) {
            sub.append("\n" + (fc >= 0 ? "بهذا المعدل تنهي الدورة بفائض " + Money.sar(Math.round(fc))
                    : "بهذا المعدل تنهي الدورة بعجز " + Money.sar(Math.round(-fc))));
        }
        sub.setLineSpacing(ui.dp(2), 1f);
        LinearLayout.LayoutParams slp = Ui.wide();
        slp.topMargin = ui.dp(8);
        h.addView(sub, slp);
        h.setOnClickListener(v -> startActivity(new Intent(this, ReportsActivity.class)));
        h.setForeground(getDrawable(R.drawable.tile_ripple));
    }

    private void alerts(LinearLayout col, Data d, Budget b, LocalDate today) {
        LinearLayout card = null;
        // خطة الادخار في أول أيام الدورة
        double planRest = Data.planRest(d.plan(b.cycle));
        if (planRest > 0 && java.time.temporal.ChronoUnit.DAYS.between(b.cycle.start, today) < 7) {
            card = ui.section(col, "تنبيهات", R.drawable.ic_alert, R.color.t_red);
            ui.listRow(card, R.drawable.ic_goal, R.color.t_teal, "أودع خطة الادخار",
                    "نزل الراتب: ادّخر قبل أن تصرف", Money.fmt(planRest), getColor(R.color.primary),
                    v -> startActivity(new Intent(this, GoalsActivity.class)));
        }
        double surplus = d.surplus(today);
        Goal sg = d.surplusGoal();
        if (surplus > 0 && sg != null) {
            if (card == null) card = ui.section(col, "تنبيهات", R.drawable.ic_alert, R.color.t_red);
            ui.listRow(card, R.drawable.ic_goal, R.color.t_green, "فائض قبل الراتب",
                    "اضغط لإيداعه في «" + sg.name + "»", Money.fmt(surplus), getColor(R.color.ok),
                    v -> Form.confirm(this, "إيداع " + Money.sar(surplus) + " في «" + sg.name + "»؟ أبقينا لك مسموح اليوم.",
                            "إيداع", () -> {
                                d.deposit(sg, surplus, today);
                                Store.save(this);
                                Notifier.cancel(this, Notifier.ID_SURPLUS);
                                render();
                            }));
        }
        if (d.zakatDue(today)) {
            if (card == null) card = ui.section(col, "تنبيهات", R.drawable.ic_alert, R.color.t_red);
            ui.listRow(card, R.drawable.ic_coins, R.color.t_amber, "حال الحول: الزكاة واجبة",
                    "2.5% من مدخراتك", Money.fmt(d.zakatAmount()), getColor(R.color.warn),
                    v -> startActivity(new Intent(this, GoalsActivity.class)));
        }
        for (Budget.CatState s : b.categories.values()) {
            int level = s.level(d.settings.alertPercent);
            if (level == 0) continue;
            if (card == null) card = ui.section(col, "تنبيهات", R.drawable.ic_alert, R.color.t_red);
            ui.listRow(card, Icons.icon(s.category.icon), Icons.color(s.category.color),
                    (level == 2 ? "تجاوزت ميزانية " : "اقتربت من ميزانية ") + s.category.name,
                    "صرفت " + Money.fmt(s.spent) + " من " + Money.fmt(s.budget()),
                    Math.round(s.ratio() * 100) + "%", getColor(level == 2 ? R.color.bad : R.color.warn),
                    v -> startActivity(new Intent(this, SettingsActivity.class)
                            .putExtra(SettingsActivity.EXTRA_SECTION, "categories")));
        }
        for (Budget.Due due : b.dues) {
            if (due.paid) continue;
            long days = java.time.temporal.ChronoUnit.DAYS.between(today, due.date);
            if (days < 0 || days > 3) continue;
            if (card == null) card = ui.section(col, "تنبيهات", R.drawable.ic_alert, R.color.t_red);
            ui.listRow(card, R.drawable.ic_bell, R.color.t_indigo, due.commitment.name,
                    days == 0 ? "يُستحق اليوم" : days == 1 ? "يُستحق غداً" : "يُستحق " + Ar.afterDays((int) days),
                    Money.fmt(due.commitment.amount), getColor(R.color.text),
                    v -> startActivity(new Intent(this, CommitmentsActivity.class)));
        }
        for (Debt db : d.debts) {
            if (db.settled() || db.due == null) continue;
            long days = java.time.temporal.ChronoUnit.DAYS.between(today, db.due);
            if (days > 3) continue;
            if (card == null) card = ui.section(col, "تنبيهات", R.drawable.ic_alert, R.color.t_red);
            ui.listRow(card, R.drawable.ic_receipt, R.color.t_orange,
                    (db.direction == Debt.I_OWE ? "سداد لـ " : "موعد استلام من ") + db.person,
                    days < 0 ? Ar.lateDays((int) -days) : days == 0 ? "اليوم" : days == 1 ? "غداً" : Ar.afterDays((int) days),
                    Money.fmt(db.rest()), getColor(R.color.text),
                    v -> startActivity(new Intent(this, DebtsActivity.class)));
        }
    }

    private void categories(LinearLayout col, Data d, Budget b) {
        List<Budget.CatState> list = b.byCategorySorted();
        list.removeIf(s -> s.category.id == Category.CASH); // الكاش له بطاقته
        for (Budget.CatState s : b.categories.values()) if (s.spent == 0 && s.budget() > 0) list.add(s);
        if (list.isEmpty() && b.adjusted <= 0) return;
        LinearLayout c = ui.section(col, "الصرف حسب الفئة", R.drawable.ic_pie, R.color.t_purple, "الميزانيات",
                v -> startActivity(new Intent(this, SettingsActivity.class)
                        .putExtra(SettingsActivity.EXTRA_SECTION, "categories")));
        for (Budget.CatState s : list) {
            LinearLayout row = ui.listRow(c, Icons.icon(s.category.icon), Icons.color(s.category.color),
                    s.category.name, s.budget() > 0 ? "من " + Money.fmt(s.budget()) + " • باقي "
                            + Money.fmt(Math.max(0, s.budget() - s.spent)) : Ar.ops(s.count),
                    Money.fmt(s.spent), getColor(R.color.text), v -> Plans.categoryMenu(this, s, this::render));
            if (Math.abs(s.moved) >= 0.5 || s.carried >= 0.5) {
                TextView extra = ui.hint(c, (s.carried >= 0.5 ? "مرحَّل من الشهر السابق " + Money.fmt(s.carried) : "")
                        + (s.carried >= 0.5 && Math.abs(s.moved) >= 0.5 ? " • " : "")
                        + (Math.abs(s.moved) >= 0.5 ? (s.moved > 0 ? "منقول إليها " : "منقول منها ") + Money.fmt(Math.abs(s.moved)) : ""));
                extra.setPadding(ui.dp(52), 0, 0, 0);
            }
            if (s.budget() > 0) {
                int lvl = s.level(d.settings.alertPercent);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) ui.progress(c, s.ratio(),
                        lvl == 2 ? R.color.bad : lvl == 1 ? R.color.warn : Icons.color(s.category.color),
                        R.color.divider).getLayoutParams();
                lp.topMargin = 0;
                lp.bottomMargin = ui.dp(6);
                lp.setMarginStart(ui.dp(52));
                lp.height = ui.dp(7);
            }
            row.setPadding(0, ui.dp(7), 0, ui.dp(7));
        }
        if (b.adjusted > 0) {
            ui.listRow(c, R.drawable.ic_tune, R.color.t_slate, "تسوية مع رصيد البنك",
                    "مصاريف سابقة غير مسجلة • خارج ميزانيات الفئات", Money.fmt(b.adjusted), getColor(R.color.text), null)
                    .setPadding(0, ui.dp(7), 0, ui.dp(7));
        }
    }

    private void recent(LinearLayout col, Data d, Budget b) {
        List<Txn> txns = d.txnsIn(b.cycle);
        LinearLayout c = ui.section(col, "آخر الحركات", R.drawable.ic_list, R.color.t_slate,
                txns.size() > 8 ? "الكل" : null, v -> startActivity(new Intent(this, ReportsActivity.class)));
        if (txns.isEmpty()) {
            TextView t = ui.hint(c, "لا حركات في هذه الدورة بعد. اضغط «مصروف» لإضافة أول مصروف"
                    + (d.settings.smsCapture ? "، أو ستُسجَّل تلقائياً من رسائل البنك عبر MacroDroid." : "."));
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, ui.dp(10), 0, ui.dp(6));
            return;
        }
        for (int i = 0; i < Math.min(8, txns.size()); i++) txnRow(this, ui, c, d, txns.get(i));
    }

    /** صف حركة (يُستخدم هنا وفي التقارير) */
    static void txnRow(Activity a, Ui ui, LinearLayout p, Data d, Txn t) {
        int icon, color;
        String title;
        if (t.type == Txn.EXPENSE) {
            Category cat = d.category(t.category);
            icon = Icons.icon(cat.icon);
            color = Icons.color(cat.color);
            title = t.note.isEmpty() ? cat.name : t.note;
        } else if (t.type == Txn.SAVING) {
            icon = R.drawable.ic_goal;
            color = R.color.t_teal;
            title = "ادخار: " + t.note;
        } else {
            icon = R.drawable.ic_income;
            color = R.color.t_green;
            title = t.note.isEmpty() ? "دخل" : t.note;
        }
        String sub = Ui.dateText(t.date()) + String.format(java.util.Locale.US, " %02d:%02d",
                t.dateTime().getHour(), t.dateTime().getMinute());
        if (t.type == Txn.EXPENSE && !t.note.isEmpty()) sub = d.category(t.category).name + " • " + sub;
        if (t.source == Txn.SMS) sub += " • من رسالة البنك";
        else if (t.source == Txn.COMMITMENT) sub += " • التزام";
        else if (t.source == Txn.ADJUST) sub += " • تسوية";
        if (t.cash) sub += " • نقداً";
        if (!t.tag.isEmpty()) sub += " • #" + t.tag;
        if (t.goal != 0) {
            Goal g = null;
            for (Goal x : d.goals) if (x.id == t.goal) g = x;
            sub += " • من «" + (g == null ? "هدف" : g.name) + "»" + (t.item.isEmpty() ? "" : " - " + t.item);
        }
        if (t.source == Txn.REFUND) {
            icon = Icons.icon(d.category(t.category).icon);
            color = Icons.color(d.category(t.category).color);
            sub = d.category(t.category).name + " • " + sub + " • مسترد";
        }
        String value = (t.type == Txn.INCOME ? "+" : "") + Money.fmt(t.amount);
        int vc = a.getColor(t.type == Txn.INCOME ? R.color.ok : t.type == Txn.SAVING ? R.color.primary : R.color.text);
        ui.listRow(p, icon, color, title, sub, value, vc,
                v -> a.startActivity(new Intent(a, AddActivity.class).putExtra(AddActivity.EXTRA_ID, t.id)));
    }

    private void add(int type) {
        startActivity(new Intent(this, AddActivity.class).putExtra(AddActivity.EXTRA_TYPE, type));
    }
}
