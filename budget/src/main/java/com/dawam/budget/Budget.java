package com.dawam.budget;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * محرك الميزانية لدورة راتب واحدة.
 * الدخل = الراتب + أوفر تايم (شهر الدورة − التأخير) + استلام الجمعية + دخل إضافي.
 * المتبقي = الدخل − المصاريف المسجلة − الادخار − الالتزامات التي لم تُدفع بعد في هذه الدورة.
 * المسموح اليومي = المتبقي ÷ الأيام الباقية حتى الراتب القادم.
 */
public final class Budget {

    /** حالة فئة: الصرف مقابل الميزانية */
    public static final class CatState {
        public final Category category;
        public double spent;
        public int count;
        /** ما نُقل إلى الفئة من فئات أخرى هذه الدورة (سالب إن نُقل منها) */
        public double moved;
        /** المرحَّل من الدورة السابقة */
        public double carried;

        CatState(Category c) {
            category = c;
        }

        /** الميزانية الأساسية والمنقول إليها والمرحَّل */
        public double budget() {
            return Math.max(0, category.budget + moved + carried);
        }

        /** نسبة الصرف من الميزانية (0 إذا لا ميزانية) */
        public double ratio() {
            double b = budget();
            return b > 0 ? spent / b : 0;
        }

        /** 0 طبيعي، 1 اقترب (تجاوز نسبة التنبيه)، 2 تجاوز الميزانية */
        public int level(int alertPercent) {
            double b = budget();
            if (b <= 0) return 0;
            if (spent > b + 0.005) return 2;
            if (spent >= b * alertPercent / 100.0) return 1;
            return 0;
        }
    }

    /** التزام في هذه الدورة مع تاريخ استحقاقه وحالة الدفع */
    public static final class Due {
        public final Commitment commitment;
        public final LocalDate date;
        public final boolean paid;

        Due(Commitment c, LocalDate date, boolean paid) {
            this.commitment = c;
            this.date = date;
            this.paid = paid;
        }
    }

    public final Cycle cycle;
    public double salary;
    public double overtime;
    public YearMonth overtimeMonth;
    public double jamiyaPayout;
    public double extraIncome;
    public double spent;
    public double saved;
    /** مجموع التزامات الدورة كلها (المدفوع وغير المدفوع) */
    public double commitments;
    /** الالتزامات التي لم تُدفع بعد (محجوزة من المتبقي) */
    public double reserved;
    /** ما دُفع نقداً من كاش مسحوب (غير محسوب في spent) */
    public double cashSpent;
    /** تسوية الرصيد مع البنك: تُحسب في المصاريف ولا تدخل في ميزانيات الفئات */
    public double adjusted;
    /** ما دُفع هذه الدورة من مدخرات الأهداف (خارج ميزانية الشهر) */
    public double fromGoals;
    public final List<Due> dues = new ArrayList<>();
    public final Map<Long, CatState> categories = new LinkedHashMap<>();

    private Budget(Cycle cycle) {
        this.cycle = cycle;
    }

    public double income() {
        return salary + overtime + jamiyaPayout + extraIncome;
    }

    public double remaining() {
        return income() - spent - saved - reserved;
    }

    /** المسموح صرفه يومياً حتى الراتب القادم */
    public double dailyAllowance(LocalDate today) {
        if (today.isAfter(cycle.end)) return 0;
        return Math.max(0, remaining()) / cycle.daysLeft(today);
    }

    /** المسموح في بداية اليوم (قبل مصاريف اليوم) */
    public double dayBudget(Collection<Txn> txns, LocalDate today) {
        if (today.isAfter(cycle.end)) return 0;
        double spentToday = spentOn(txns, today) - refundedOn(txns, today);
        return Math.max(0, remaining() + spentToday) / cycle.daysLeft(today);
    }

    /**
     * توقّع ما يبقى في نهاية الدورة إذا استمر الصرف اليومي (غير الالتزامات والديون) بنفس المعدل.
     * المشتريات الكبيرة لمرة واحدة (من oneOff فأكثر) محسوبة في المتبقي، لكنها لا تُعتبر معدلاً يومياً.
     *
     * @return المتوقع (سالب = عجز)، أو NaN إن كان الوقت مبكراً للتوقع
     */
    public double forecast(Collection<Txn> txns, LocalDate today, double oneOff) {
        if (!cycle.contains(today)) return Double.NaN;
        int elapsed = (int) java.time.temporal.ChronoUnit.DAYS.between(cycle.start, today) + 1;
        if (elapsed < 5) return Double.NaN;
        double day = 0;
        for (Txn t : txns) {
            if (!cycle.contains(t.date()) || t.date().isAfter(today)) continue;
            if (t.type == Txn.INCOME && t.source == Txn.REFUND) day -= t.amount;
            if (!counts(t) || t.source == Txn.DEBT || t.review || (oneOff > 0 && t.amount >= oneOff)) continue;
            day += t.amount;
        }
        double pace = Math.max(0, day) / elapsed;
        int future = cycle.daysLeft(today) - 1;
        return remaining() - pace * future;
    }

    /** مسموح الغد إذا بقي المتبقي كما هو (أو -1 إن كان الغد يوم الراتب) */
    public double tomorrow(LocalDate today) {
        int days = cycle.daysLeft(today) - 1;
        if (days <= 0) return -1;
        return Math.max(0, remaining()) / days;
    }

    /** الباقي من مسموح اليوم بعد مصاريف اليوم */
    public double leftToday(Collection<Txn> txns, LocalDate today) {
        return Math.max(0, dayBudget(txns, today) - spentOn(txns, today) + refundedOn(txns, today));
    }

    /** ميزانية الأسبوع (من السبت أو بداية الدورة حتى الجمعة أو نهايتها) وما صُرف منها */
    public double[] week(Collection<Txn> txns, LocalDate today) {
        LocalDate from = today.minusDays((today.getDayOfWeek().getValue() + 1) % 7); // السبت
        if (from.isBefore(cycle.start)) from = cycle.start;
        LocalDate to = from.plusDays(6 - (from.getDayOfWeek().getValue() + 1) % 7);
        if (to.isAfter(cycle.end)) to = cycle.end;
        double spent = 0;
        for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) spent += spentOn(txns, d) - refundedOn(txns, d);
        int daysFrom = cycle.daysLeft(from);
        int days = (int) java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1;
        double budget = Math.max(0, remaining() + spent) / daysFrom * days;
        return new double[]{budget, spent};
    }

    /** نسبة ما بقي من الدخل (0..1) */
    public double remainingRatio() {
        double inc = income();
        return inc <= 0 ? 0 : Math.max(0, Math.min(1, remaining() / inc));
    }

    /** مصروف يومي ينقص من المتبقي (ليس التزاماً محجوزاً ولا تسوية ولا من الكاش أو مدخرات هدف) */
    static boolean counts(Txn t) {
        return t.type == Txn.EXPENSE && !t.cash && t.goal == 0 && t.source != Txn.ADJUST
                && t.source != Txn.COMMITMENT;
    }

    /** المسترد اليوم (يُنقص من مصروف اليوم) */
    private static double refundedOn(Collection<Txn> txns, LocalDate d) {
        double s = 0;
        for (Txn t : txns) if (t.type == Txn.INCOME && t.source == Txn.REFUND && t.date().equals(d)) s += t.amount;
        return s;
    }

    /** المصروف اليوم */
    public static double spentOn(Collection<Txn> txns, LocalDate d) {
        double s = 0;
        for (Txn t : txns) if (counts(t) && t.date().equals(d)) s += t.amount;
        return s;
    }

    /**
     * @param txns         حركات الدورة (يُتجاهل ما هو خارجها)
     * @param overtimePay  أوفر تايم شهر العمل المصروف مع هذه الدورة
     */
    public static Budget compute(Settings s, Cycle cycle, Collection<Txn> txns, Collection<Commitment> commitments,
                                 Collection<Category> cats, double overtimePay) {
        Budget b = new Budget(cycle);
        b.salary = s.salary;
        b.overtimeMonth = s.overtimeWorkMonth(cycle.month);
        b.overtime = Math.max(0, overtimePay);
        for (Category c : cats) b.categories.put(c.id, new CatState(c));

        List<Long> paidCommitments = new ArrayList<>();
        for (Txn t : txns) {
            if (!cycle.contains(t.date())) continue;
            switch (t.type) {
                case Txn.INCOME:
                    if (t.source == Txn.REFUND) {
                        CatState rc = b.categories.get(t.category);
                        if (rc != null) rc.spent = Math.max(0, rc.spent - t.amount);
                        b.spent -= t.amount;
                        break;
                    }
                    b.extraIncome += t.amount;
                    break;
                case Txn.SAVING:
                    b.saved += t.amount;
                    break;
                case Txn.TRANSFER:
                    break;
                default:
                    if (t.goal != 0) {
                        b.fromGoals += t.amount;
                        break;
                    }
                    if (t.source == Txn.ADJUST) {
                        b.spent += t.amount;
                        b.adjusted += t.amount;
                        break;
                    }
                    CatState cs = b.categories.get(t.category);
                    if (cs == null) cs = b.categories.get(Category.OTHER);
                    if (cs != null) {
                        cs.spent += t.amount;
                        cs.count++;
                    }
                    if (t.cash) {
                        // دُفع من كاش سُحب سابقاً: السحب حُسب مصروفاً، فيُنقل من فئة «سحب نقدي» إلى فئته
                        b.cashSpent += t.amount;
                        if (t.source == Txn.COMMITMENT) paidCommitments.add(t.ref);
                        break;
                    }
                    b.spent += t.amount;
                    if (t.source == Txn.COMMITMENT) paidCommitments.add(t.ref);
            }
        }
        for (Commitment c : commitments) {
            if (!c.appliesIn(cycle)) continue;
            boolean paid = paidCommitments.contains(c.id);
            b.commitments += c.amount;
            if (!paid) b.reserved += c.amount;
            b.jamiyaPayout += c.payoutIn(cycle.month);
            b.dues.add(new Due(c, cycle.dateOfDay(c.day), paid));
        }
        CatState cash = b.categories.get(Category.CASH);
        if (cash != null && b.cashSpent > 0) cash.spent = Math.max(0, cash.spent - b.cashSpent);
        b.dues.sort((x, y) -> x.date.compareTo(y.date));
        return b;
    }

    /** الالتزامات التي حلّ موعدها (حتى اليوم) ولم تُسجَّل بعد */
    public List<Commitment> dueUnpaid(LocalDate today) {
        List<Commitment> l = new ArrayList<>();
        for (Due d : dues) if (!d.paid && !d.date.isAfter(today)) l.add(d.commitment);
        return l;
    }

    /** مجموع الصرف حسب الفئة مرتباً تنازلياً (للتقارير) */
    public List<CatState> byCategorySorted() {
        List<CatState> l = new ArrayList<>();
        for (CatState c : categories.values()) if (c.spent > 0) l.add(c);
        l.sort((x, y) -> Double.compare(y.spent, x.spent));
        return l;
    }
}
