package com.dawam.budget;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.List;

/** التقارير: ملخص أي دورة، توزيع الفئات، مقارنة آخر الدورات، كل الحركات، والتصدير */
public class ReportsActivity extends BaseActivity {
    /** يفتح التقارير على الدورة السابقة (من إشعار ملخص نهاية الدورة) */
    static final String EXTRA_PREV = "prev";
    /** فتح التقارير مصفّاة على فئة */
    static final String EXTRA_CATEGORY = "category";
    private Ui ui;
    private Cycle cycle;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("التقارير");
        ui = new Ui(this);
        Data d = Store.get(this);
        cycle = d.cycle(LocalDate.now());
        if (getIntent().getBooleanExtra(EXTRA_PREV, false)) cycle = cycle.prev(d.settings.payday);
        long cat = getIntent().getLongExtra(EXTRA_CATEGORY, -1);
        List<Category> cats = d.visibleCategories();
        for (int i = 0; i < cats.size(); i++) if (cats.get(i).id == cat) catFilter[0] = i + 1;
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        Data d = Store.get(this);
        Cycle current = d.cycle(LocalDate.now());
        Budget b = d.budget(cycle);
        LinearLayout col = ui.page();

        // التنقل بين الدورات
        LinearLayout nav = ui.card(col);
        LinearLayout row = ui.row(nav);
        ImageButton prev = navButton(R.drawable.ic_chev_right, "الدورة السابقة");
        prev.setOnClickListener(v -> {
            cycle = cycle.prev(d.settings.payday);
            render();
        });
        row.addView(prev);
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView t = ui.title(mid, cycle.label());
        t.setGravity(Gravity.CENTER);
        TextView s = ui.hint(mid, cycle.range() + (cycle.equals(current) ? " • الحالية" : ""));
        s.setGravity(Gravity.CENTER);
        ((LinearLayout.LayoutParams) s.getLayoutParams()).topMargin = ui.dp(2);
        row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton next = navButton(R.drawable.ic_chev_left, "الدورة التالية");
        boolean canNext = cycle.month.isBefore(current.month);
        next.setEnabled(canNext);
        next.setAlpha(canNext ? 1f : 0.3f);
        next.setOnClickListener(v -> {
            cycle = cycle.next(d.settings.payday);
            render();
        });
        row.addView(next);

        LinearLayout r1 = ui.tileRow(nav);
        ui.mini(r1, Money.fmt(b.income()), "الدخل", R.color.t_green);
        ui.mini(r1, Money.fmt(b.spent), "المصاريف", R.color.t_orange);
        LinearLayout r2 = ui.tileRow(nav);
        ((LinearLayout.LayoutParams) r2.getLayoutParams()).topMargin = ui.dp(8);
        ui.mini(r2, Money.fmt(b.saved), "الادخار", R.color.t_teal);
        ui.mini(r2, Money.fmt(b.remaining()), cycle.equals(current) ? "المتبقي" : "الفائض",
                b.remaining() < 0 ? R.color.t_red : R.color.t_blue);
        StringBuilder inc = new StringBuilder("الراتب " + Money.fmt(b.salary));
        if (b.overtime > 0) inc.append(" + أوفر تايم ").append(Ar.monthOnly(b.overtimeMonth.getMonthValue()))
                .append(" ").append(Money.fmt(b.overtime));
        if (b.jamiyaPayout > 0) inc.append(" + جمعية ").append(Money.fmt(b.jamiyaPayout));
        if (b.extraIncome > 0) inc.append(" + دخل آخر ").append(Money.fmt(b.extraIncome));
        ui.hint(nav, inc.toString());

        donut(col, b);
        insights(col, d);
        bars(col, d);

        LinearLayout ex = ui.section(col, "تصدير ومشاركة", R.drawable.ic_share, R.color.t_blue);
        ui.hint(ex, "تُحفظ الملفات في مجلد Download/Mizanyati");
        LinearLayout er = ui.tileRow(ex);
        ui.tool(er, R.drawable.ic_table, R.color.t_green, "Excel لكل الدورات",
                v -> Files.share(this, Files.writeReport(this), Files.XLSX_MIME, "تقرير ميزانيتي"));
        ui.tool(er, R.drawable.ic_doc, R.color.t_red, "PDF لهذه الدورة",
                v -> Files.share(this, CyclePdf.write(this, cycle), "application/pdf", "ميزانيتي — " + cycle.label()));

        List<String> tags = d.tags();
        if (!tags.isEmpty()) {
            LinearLayout tg = ui.section(col, "الوسوم والمناسبات", R.drawable.ic_list, R.color.t_teal);
            ui.hint(tg, "مجموع كل وسم في كل الدورات. اضغط لعرض مصاريفه.");
            for (int i = 0; i < Math.min(8, tags.size()); i++) {
                String g = tags.get(i);
                ui.listRow(tg, R.drawable.ic_list, R.color.t_teal, "#" + g, null, Money.fmt(d.tagTotal(g)),
                        getColor(R.color.text), v -> {
                            query = "#" + g;
                            allCycles = true;
                            catFilter[0] = 0;
                            render();
                        });
            }
        }

        LinearLayout list = ui.section(col, "الحركات", R.drawable.ic_list, R.color.t_slate);
        android.widget.EditText q = ui.field(list, query, "بحث: متجر، وصف، مبلغ، أو #وسم");
        List<Category> cats = d.visibleCategories();
        String[] names = new String[cats.size() + 1];
        names[0] = "كل الفئات";
        for (int i = 0; i < cats.size(); i++) names[i + 1] = cats.get(i).name;
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        Runnable refresh = () -> fillResults(results, d, cats);
        ui.choiceRow(list, "الفئة", names, catFilter, refresh);
        android.widget.Switch all = ui.toggle(list, "البحث في كل الدورات", allCycles);
        Ui.onToggle(all, () -> {
            allCycles = all.isChecked();
            refresh.run();
        });
        list.addView(results, Ui.wide());
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence x, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence x, int a, int b, int c) {
            }

            public void afterTextChanged(android.text.Editable e) {
                query = e.toString();
                refresh.run();
            }
        });
        refresh.run();
    }

    private String query = "";
    private final int[] catFilter = {0};
    private boolean allCycles;

    /** نتائج البحث والتصفية مع مجموعها */
    private void fillResults(LinearLayout box, Data d, List<Category> cats) {
        box.removeAllViews();
        String q = Money.westernDigits(query.trim()).toLowerCase(java.util.Locale.ROOT);
        double qAmount = Money.parse(q, -1);
        long cat = catFilter[0] == 0 ? -1 : cats.get(catFilter[0] - 1).id;
        List<Txn> src = allCycles ? new java.util.ArrayList<>(d.txns) : d.txnsIn(cycle);
        src.sort((a, b) -> Long.compare(b.time, a.time));
        List<Txn> out = new java.util.ArrayList<>();
        double total = 0;
        for (Txn t : src) {
            if (cat >= 0 && (t.category != cat || t.type == Txn.SAVING)) continue;
            if (!q.isEmpty()) {
                String hay = (t.note + " " + d.category(t.category).name + " #" + t.tag).toLowerCase(java.util.Locale.ROOT);
                boolean amountHit = qAmount > 0 && Math.abs(t.amount - qAmount) < 0.5;
                if (!hay.contains(q) && !amountHit) continue;
            }
            out.add(t);
            if (t.type == Txn.EXPENSE) total += t.amount;
            else if (t.source == Txn.REFUND) total -= t.amount;
        }
        boolean filtered = !q.isEmpty() || cat >= 0 || allCycles;
        TextView sum = ui.hint(box, out.isEmpty() ? "لا نتائج."
                : Ar.ops(out.size()) + (filtered && total > 0 ? " • مجموع المصاريف " + Money.sar(total) : ""));
        sum.setPadding(0, ui.dp(8), 0, 0);
        for (int i = 0; i < Math.min(out.size(), 300); i++) MainActivity.txnRow(this, ui, box, d, out.get(i));
    }

    private ImageButton navButton(int icon, String desc) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(icon);
        b.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.primary)));
        b.setBackgroundResource(R.drawable.btn_secondary);
        b.setContentDescription(desc);
        b.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
        return b;
    }

    private void donut(LinearLayout col, Budget b) {
        List<Budget.CatState> cats = b.byCategorySorted();
        LinearLayout c = ui.section(col, "توزيع المصاريف", R.drawable.ic_pie, R.color.t_purple);
        if (cats.isEmpty()) {
            ui.hint(c, "لا مصاريف في هذه الدورة.");
            return;
        }
        float[] vals = new float[cats.size()];
        int[] colors = new int[cats.size()];
        for (int i = 0; i < cats.size(); i++) {
            vals[i] = (float) cats.get(i).spent;
            colors[i] = getColor(Icons.color(cats.get(i).category.color));
        }
        Charts.Donut donut = new Charts.Donut(this, vals, colors, Money.fmt(b.spent - b.adjusted), "مجموع المصاريف");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(200));
        lp.topMargin = ui.dp(12);
        lp.bottomMargin = ui.dp(6);
        c.addView(donut, lp);
        double catTotal = 0;
        for (Budget.CatState s : cats) catTotal += s.spent;
        for (Budget.CatState s : cats) {
            String sub = Math.round(s.spent / catTotal * 100) + "% • " + Ar.ops(s.count);
            if (s.budget() > 0) sub += " • الميزانية " + Money.fmt(s.budget());
            ui.listRow(c, Icons.icon(s.category.icon), Icons.color(s.category.color), s.category.name, sub,
                    Money.fmt(s.spent), getColor(s.level(Store.get(this).settings.alertPercent) == 2 ? R.color.bad
                            : R.color.text), null);
        }
        if (b.adjusted > 0) {
            ui.hint(c, "إضافة إلى ذلك تسوية مع رصيد البنك: " + Money.sar(b.adjusted)
                    + " (مصاريف سابقة غير مسجلة، لا تدخل في ميزانيات الفئات).");
        }
    }

    /** أين يذهب مالك: أكثر المتاجر، والصرف حسب أيام الأسبوع (المصاريف اليومية فقط، دون الالتزامات) */
    private void insights(LinearLayout col, Data d) {
        List<Insights.Merchant> top = Insights.topMerchants(d, cycle, 5);
        if (top.isEmpty()) return;
        LinearLayout c = ui.section(col, "أين يذهب مالك", R.drawable.ic_stat, R.color.t_indigo);
        ui.label(c, "أكثر المتاجر");
        for (Insights.Merchant m : top) {
            Category cat = d.category(m.category);
            ui.listRow(c, Icons.icon(cat.icon), Icons.color(cat.color), m.name, cat.name + " • " + Ar.ops(m.count),
                    Money.fmt(m.total), getColor(R.color.text), null);
        }
        double[] w = Insights.byWeekday(d, cycle);
        double max = 0, sum = 0;
        int top1 = 0;
        for (int i = 0; i < 7; i++) {
            sum += w[i];
            if (w[i] > max) {
                max = w[i];
                top1 = i;
            }
        }
        if (max <= 0) return;
        TextView l = ui.label(c, "الصرف حسب أيام الأسبوع");
        ((LinearLayout.LayoutParams) l.getLayoutParams()).topMargin = ui.dp(14);
        for (int i = 0; i < 7; i++) {
            LinearLayout r = ui.row(c);
            r.setGravity(Gravity.CENTER_VERTICAL);
            ((LinearLayout.LayoutParams) r.getLayoutParams()).topMargin = ui.dp(6);
            TextView name = ui.text(r, Insights.WEEKDAYS[i], 13, i == top1 ? R.color.text : R.color.muted);
            name.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(72), -2));
            if (i == top1) name.setTypeface(Typeface.DEFAULT_BOLD);
            android.widget.ProgressBar bar = ui.progress(r, w[i] / max, i == top1 ? R.color.t_orange : R.color.t_indigo,
                    R.color.divider);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(8), 1);
            lp.setMargins(ui.dp(8), 0, ui.dp(8), 0);
            bar.setLayoutParams(lp);
            TextView v = ui.text(r, Money.fmt(w[i]), 13, R.color.text);
            v.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(64), -2));
            v.setGravity(Gravity.END);
        }
        ui.hint(c, "أكثر يوم تصرف فيه: " + Insights.WEEKDAYS[top1] + " (" + Math.round(max / sum * 100)
                + "% من مصاريفك اليومية)");
    }

    private void bars(LinearLayout col, Data d) {
        // من الدورة المعروضة إلى الخلف، دون تجاوز أول دورة فيها بيانات
        Cycle oldest = Report.cycles(d, LocalDate.now()).get(Report.cycles(d, LocalDate.now()).size() - 1);
        int n = (int) Math.max(1, Math.min(6, oldest.month.until(cycle.month, java.time.temporal.ChronoUnit.MONTHS) + 1));
        String[] labels = new String[n];
        float[] inc = new float[n], sp = new float[n];
        Cycle c = cycle;
        for (int i = 0; i < n; i++) {
            Budget b = d.budget(c);
            labels[i] = Ar.monthOnly(c.month.getMonthValue());
            inc[i] = (float) b.income();
            sp[i] = (float) (b.spent + b.saved);
            c = c.prev(d.settings.payday);
        }
        LinearLayout card = ui.section(col, n == 1 ? "الدخل مقابل الصرف" : "آخر " + n + " دورات", R.drawable.ic_trend, R.color.t_green);
        LinearLayout legend = ui.row(card);
        ((LinearLayout.LayoutParams) legend.getLayoutParams()).topMargin = ui.dp(8);
        legendItem(legend, R.color.t_green, "الدخل");
        legendItem(legend, R.color.t_orange, "المصاريف والادخار");
        Charts.Bars bars = new Charts.Bars(this, labels, inc, sp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(170));
        lp.topMargin = ui.dp(10);
        card.addView(bars, lp);
    }

    private void legendItem(LinearLayout row, int color, String label) {
        View dot = new View(this);
        dot.setBackgroundResource(R.drawable.circle_bg);
        dot.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(color)));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ui.dp(10), ui.dp(10));
        if (row.getChildCount() > 0) dlp.setMarginStart(ui.dp(16));
        row.addView(dot, dlp);
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(13);
        t.setTextColor(getColor(R.color.muted));
        t.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.setMarginStart(ui.dp(6));
        row.addView(t, tlp);
    }

}
