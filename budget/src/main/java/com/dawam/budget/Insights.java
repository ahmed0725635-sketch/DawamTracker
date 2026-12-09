package com.dawam.budget;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** تحليلات الصرف: ملخص الدورة، أكثر المتاجر، والصرف حسب أيام الأسبوع */
public final class Insights {
    private Insights() {
    }

    /** أيام الأسبوع بدءاً من السبت */
    public static final String[] WEEKDAYS = {"السبت", "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة"};

    public static final class Merchant {
        public String name;
        public double total;
        public int count;
        public long category;
    }

    /** مصروف يومي اختياري (ليس التزاماً ولا تسوية ولا سحباً من الصراف) */
    static boolean discretionary(Txn t) {
        return t.type == Txn.EXPENSE && t.source != Txn.COMMITMENT && t.source != Txn.ADJUST
                && t.source != Txn.DEBT && t.category != Category.CASH && t.goal == 0;
    }

    public static List<Merchant> topMerchants(Data d, Cycle c, int n) {
        Map<String, Merchant> by = new LinkedHashMap<>();
        for (Txn t : d.txns) {
            if (!discretionary(t) || !c.contains(t.date())) continue;
            String name = t.note.isEmpty() ? d.category(t.category).name : t.note;
            String k = Data.merchantKey(name);
            Merchant m = by.get(k);
            if (m == null) {
                m = new Merchant();
                m.name = name;
                m.category = t.category;
                by.put(k, m);
            }
            m.total += t.amount;
            m.count++;
        }
        List<Merchant> l = new ArrayList<>(by.values());
        l.sort((x, y) -> Double.compare(y.total, x.total));
        return l.size() > n ? new ArrayList<>(l.subList(0, n)) : l;
    }

    /** مجموع الصرف لكل يوم من أيام الأسبوع (0 = السبت) */
    public static double[] byWeekday(Data d, Cycle c) {
        double[] w = new double[7];
        for (Txn t : d.txns) {
            if (!discretionary(t) || !c.contains(t.date())) continue;
            w[weekdayIndex(t.date().getDayOfWeek())] += t.amount;
        }
        return w;
    }

    static int weekdayIndex(DayOfWeek dow) {
        return (dow.getValue() + 1) % 7; // الإثنين=1 … الأحد=7 ← السبت=0
    }

    /** نص ملخص دورة منتهية مع مقارنة بالدورة التي قبلها */
    public static String summary(Data d, Cycle c) {
        Budget b = d.budget(c);
        Budget p = d.budget(c.prev(d.settings.payday));
        StringBuilder sb = new StringBuilder();
        sb.append("الدخل ").append(Money.sar(b.income())).append(" • المصاريف ").append(Money.sar(b.spent));
        if (p.spent > 0) {
            double diff = b.spent - p.spent;
            if (Math.abs(diff) >= 1) {
                sb.append(diff < 0 ? " (أقل من الدورة السابقة بـ " : " (أكثر من الدورة السابقة بـ ")
                        .append(Money.fmt(Math.abs(diff))).append(")");
            }
        }
        sb.append("\nادّخرت ").append(Money.sar(b.saved));
        double rest = b.remaining();
        if (rest > 0.5) sb.append(" • فائض ").append(Money.sar(rest));
        else if (rest < -0.5) sb.append(" • عجز ").append(Money.sar(-rest));
        List<String> over = new ArrayList<>();
        for (Budget.CatState s : b.categories.values()) {
            if (s.level(100) == 2) over.add(s.category.name + " بـ " + Money.fmt(s.spent - s.budget()));
        }
        if (!over.isEmpty()) sb.append("\nتجاوزت: ").append(String.join("، ", over));
        List<Merchant> top = topMerchants(d, c, 1);
        if (!top.isEmpty()) {
            Merchant m = top.get(0);
            sb.append("\nأكثر ما صرفت عليه: ").append(m.name).append(" ").append(Money.sar(m.total))
                    .append(" (").append(Ar.ops(m.count)).append(")");
        }
        return sb.toString();
    }
}
