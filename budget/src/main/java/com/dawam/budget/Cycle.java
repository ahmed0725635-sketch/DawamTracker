package com.dawam.budget;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/**
 * دورة الراتب: تبدأ يوم نزول الراتب وتنتهي في اليوم السابق للراتب التالي.
 * تُسمّى الدورة بشهر الراتب الذي تبدأ به (مثلاً «دورة راتب ديسمبر» من 13 ديسمبر إلى 12 يناير).
 */
public final class Cycle {
    public final YearMonth month;
    public final LocalDate start;
    /** آخر يوم في الدورة (ضمنها) */
    public final LocalDate end;

    /**
     * الأيام التي نزل فيها الراتب فعلاً قبل موعده (من رسالة البنك): تبدأ دورة ذلك الشهر منها.
     * تملؤها {@link Data} عند تحميل البيانات.
     */
    static volatile java.util.Map<YearMonth, LocalDate> earlyStarts = java.util.Collections.emptyMap();
    /** أقصى تبكير مقبول للراتب */
    static final int MAX_EARLY_DAYS = 10;
    /** الراتب المتأخر: تبقى الدورة السابقة مستمرة حتى يصل (بحد أقصى) */
    static final int MAX_LATE_DAYS = 7;

    private Cycle(YearMonth month, LocalDate start, LocalDate end) {
        this.month = month;
        this.start = start;
        this.end = end;
    }

    /** يوم الراتب في شهر معيّن (يوم 31 يصبح آخر يوم في الأشهر الأقصر) */
    public static LocalDate payday(YearMonth ym, int day) {
        return ym.atDay(Math.max(1, Math.min(day, ym.lengthOfMonth())));
    }

    /** بداية دورة شهر الراتب: يوم الراتب، أو يوم نزوله فعلاً إن نزل مبكراً */
    public static LocalDate startOf(YearMonth month, int payday) {
        LocalDate p = payday(month, payday);
        LocalDate early = earlyStarts.get(month);
        if (early != null && !early.isBefore(p.minusDays(MAX_EARLY_DAYS)) && !early.isAfter(p.plusDays(MAX_LATE_DAYS)))
            return early;
        return p;
    }

    public static Cycle of(YearMonth month, int payday) {
        return new Cycle(month, startOf(month, payday), startOf(month.plusMonths(1), payday).minusDays(1));
    }

    /** الدورة التي يقع فيها يوم معيّن */
    public static Cycle containing(LocalDate d, int payday) {
        YearMonth ym = YearMonth.from(d);
        if (d.isBefore(startOf(ym, payday))) ym = ym.minusMonths(1);
        else if (!d.isBefore(startOf(ym.plusMonths(1), payday))) ym = ym.plusMonths(1);
        return of(ym, payday);
    }

    public boolean contains(LocalDate d) {
        return !d.isBefore(start) && !d.isAfter(end);
    }

    public int length() {
        return (int) ChronoUnit.DAYS.between(start, end) + 1;
    }

    /** الأيام الباقية حتى الراتب القادم، واليوم منها (لا تقل عن 1) */
    public int daysLeft(LocalDate today) {
        if (today.isBefore(start)) return length();
        return (int) Math.max(1, ChronoUnit.DAYS.between(today, end) + 1);
    }

    /** يوم الراتب القادم بعد هذه الدورة */
    public LocalDate nextPayday() {
        return end.plusDays(1);
    }

    /** تاريخ يوم معيّن من الشهر داخل الدورة (مثلاً موعد قسط يوم 5) */
    public LocalDate dateOfDay(int dayOfMonth) {
        LocalDate d = payday(month, dayOfMonth);
        if (d.isBefore(start)) d = payday(month.plusMonths(1), dayOfMonth);
        if (d.isAfter(end)) d = end; // إذا بدأت الدورة التالية مبكراً
        return d;
    }

    public Cycle prev(int payday) {
        return of(month.minusMonths(1), payday);
    }

    public Cycle next(int payday) {
        return of(month.plusMonths(1), payday);
    }

    public String label() {
        return "راتب " + Ar.monthName(month);
    }

    public String range() {
        return start.getDayOfMonth() + " " + Ar.monthOnly(start.getMonthValue()) + " – "
                + end.getDayOfMonth() + " " + Ar.monthOnly(end.getMonthValue());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Cycle && ((Cycle) o).month.equals(month) && ((Cycle) o).start.equals(start);
    }

    @Override
    public int hashCode() {
        return month.hashCode() * 31 + start.hashCode();
    }
}
