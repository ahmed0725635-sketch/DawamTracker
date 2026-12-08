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
public class ReportsActivity extends Activity {
    private Ui ui;
    private Cycle cycle;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("التقارير");
        ui = new Ui(this);
        cycle = Store.get(this).cycle(LocalDate.now());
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
        bars(col, d);

        LinearLayout ex = ui.section(col, "تصدير ومشاركة", R.drawable.ic_share, R.color.t_blue);
        ui.hint(ex, "تُحفظ الملفات في مجلد Download/Mizanyati");
        LinearLayout er = ui.tileRow(ex);
        ui.tool(er, R.drawable.ic_table, R.color.t_green, "Excel لكل الدورات",
                v -> Files.share(this, Files.writeReport(this), Files.XLSX_MIME, "تقرير ميزانيتي"));
        ui.tool(er, R.drawable.ic_doc, R.color.t_red, "PDF لهذه الدورة",
                v -> Files.share(this, CyclePdf.write(this, cycle), "application/pdf", "ميزانيتي — " + cycle.label()));

        List<Txn> txns = d.txnsIn(cycle);
        LinearLayout list = ui.section(col, "الحركات (" + txns.size() + ")", R.drawable.ic_list, R.color.t_slate);
        if (txns.isEmpty()) ui.hint(list, "لا حركات في هذه الدورة.");
        for (Txn x : txns) MainActivity.txnRow(this, ui, list, d, x);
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
        Charts.Donut donut = new Charts.Donut(this, vals, colors, Money.fmt(b.spent), "مجموع المصاريف");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(200));
        lp.topMargin = ui.dp(12);
        lp.bottomMargin = ui.dp(6);
        c.addView(donut, lp);
        for (Budget.CatState s : cats) {
            String sub = Math.round(s.spent / b.spent * 100) + "% • " + Ar.ops(s.count);
            if (s.budget() > 0) sub += " • الميزانية " + Money.fmt(s.budget());
            ui.listRow(c, Icons.icon(s.category.icon), Icons.color(s.category.color), s.category.name, sub,
                    Money.fmt(s.spent), getColor(s.level(Store.get(this).settings.alertPercent) == 2 ? R.color.bad
                            : R.color.text), null);
        }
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
