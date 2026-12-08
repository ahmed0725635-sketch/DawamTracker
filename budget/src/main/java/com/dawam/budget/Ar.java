package com.dawam.budget;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;

/** أسماء الأشهر والأيام بالعربية */
public final class Ar {
    private static final String[] MONTHS = {"يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"};
    private static final String[] DAYS = {"الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد"};

    private Ar() {
    }

    public static String monthOnly(int month) {
        return MONTHS[month - 1];
    }

    public static String monthName(YearMonth ym) {
        return MONTHS[ym.getMonthValue() - 1] + " " + ym.getYear();
    }

    public static String dayName(LocalDate d) {
        return DAYS[d.getDayOfWeek().getValue() - 1];
    }

    public static String dayName(DayOfWeek d) {
        return DAYS[d.getValue() - 1];
    }

    /** «الأحد 6 ديسمبر» */
    public static String date(LocalDate d) {
        return dayName(d) + " " + d.getDayOfMonth() + " " + monthOnly(d.getMonthValue());
    }

    /** «6 ديسمبر» */
    public static String shortDate(LocalDate d) {
        return d.getDayOfMonth() + " " + monthOnly(d.getMonthValue());
    }

    /** «بعد 3 أيام» بصيغة عربية صحيحة */
    public static String days(int n) {
        if (n == 1) return "يوم واحد";
        if (n == 2) return "يومان";
        if (n >= 3 && n <= 10) return n + " أيام";
        return n + " يوماً";
    }

    /** «بعد يومين» (مجرور بعد الظرف) */
    public static String afterDays(int n) {
        if (n == 1) return "بعد يوم واحد";
        if (n == 2) return "بعد يومين";
        if (n >= 3 && n <= 10) return "بعد " + n + " أيام";
        return "بعد " + n + " يوماً";
    }

    /** «متأخر يومين» */
    public static String lateDays(int n) {
        if (n == 1) return "متأخر يوماً واحداً";
        if (n == 2) return "متأخر يومين";
        if (n >= 3 && n <= 10) return "متأخر " + n + " أيام";
        return "متأخر " + n + " يوماً";
    }

    /** «عملية واحدة»، «عمليتان»، «5 عمليات» */
    public static String ops(int n) {
        if (n == 1) return "عملية واحدة";
        if (n == 2) return "عمليتان";
        if (n >= 3 && n <= 10) return n + " عمليات";
        return n + " عملية";
    }

    public static String months(int n) {
        if (n == 1) return "شهر واحد";
        if (n == 2) return "شهران";
        if (n >= 3 && n <= 10) return n + " أشهر";
        return n + " شهراً";
    }
}
