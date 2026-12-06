package com.dawam.tracker;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Locale;

/** دوال مساعدة للوقت والتنسيق */
public final class Calc {
    public static final int NONE = -1;

    private static final String[] DAYS = {
            "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد"};
    private static final String[] MONTHS = {
            "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"};

    private Calc() {
    }

    /** مدة البقاء بالدقائق؛ إذا كان الانصراف أصغر من الحضور يُعتبر في اليوم التالي */
    public static int stay(int in, int out) {
        if (in < 0 || out < 0) return NONE;
        int s = out - in;
        if (s < 0) s += 24 * 60;
        return s;
    }

    public static String time(int minute) {
        if (minute < 0) return "--:--";
        return String.format(Locale.US, "%02d:%02d", (minute / 60) % 24, minute % 60);
    }

    /** مدة بصيغة س:دد */
    public static String dur(int minutes) {
        if (minutes < 0) return "";
        return String.format(Locale.US, "%d:%02d", minutes / 60, minutes % 60);
    }

    public static LocalDateTime toLocal(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
    }

    public static long toMillis(LocalDate date, int minute) {
        return date.atStartOfDay(ZoneId.systemDefault()).plusMinutes(minute).toInstant().toEpochMilli();
    }

    public static int minuteOfDay(LocalDateTime t) {
        return t.getHour() * 60 + t.getMinute();
    }

    public static String dayName(LocalDate d) {
        return DAYS[d.getDayOfWeek().getValue() - 1];
    }

    public static String monthName(YearMonth ym) {
        return MONTHS[ym.getMonthValue() - 1] + " " + ym.getYear();
    }

    /** يحوّل "9" أو "8.5" ساعات إلى دقائق */
    public static int hoursToMinutes(String text, int fallback) {
        try {
            double h = Double.parseDouble(text.trim().replace(',', '.'));
            if (h < 0 || h > 24) return fallback;
            return (int) Math.round(h * 60);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    public static String minutesToHours(int minutes) {
        if (minutes % 60 == 0) return String.valueOf(minutes / 60);
        return String.format(Locale.US, "%.2f", minutes / 60.0).replaceAll("0+$", "");
    }
}
