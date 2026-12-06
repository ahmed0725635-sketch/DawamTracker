package com.dawam.tracker;

import java.time.DayOfWeek;
import java.time.LocalDate;

/** إعدادات الدوام. كل الأوقات بالدقائق من بداية اليوم (مثلاً 05:30 = 330). */
public final class Config {
    public boolean autoEnabled = true;
    /** اسم شبكة العمل، ويمكن إدخال أكثر من شبكة مفصولة بفاصلة */
    public String ssid = "";
    /** ساعات الدوام الرسمية بالدقائق */
    public int workMinutes = 9 * 60;
    public int inStart = 5 * 60 + 30;
    public int inEnd = 9 * 60;
    public int outStart = 15 * 60 + 20;
    public int outEnd = 23 * 60;
    /** مهلة الانصراف بعد قطع الشبكة */
    public int graceMinutes = 60;
    public int reminderAt = 8 * 60;
    public int resetAt = 23 * 60 + 50;
    /** أيام الدوام: البت رقم DayOfWeek.getValue() (الاثنين=1 ... الأحد=7) */
    public int workDaysMask = bit(DayOfWeek.SUNDAY) | bit(DayOfWeek.MONDAY) | bit(DayOfWeek.TUESDAY)
            | bit(DayOfWeek.WEDNESDAY) | bit(DayOfWeek.THURSDAY);

    public static int bit(DayOfWeek d) {
        return 1 << d.getValue();
    }

    public boolean isWorkDay(LocalDate d) {
        return (workDaysMask & bit(d.getDayOfWeek())) != 0;
    }

    /** نافذة زمنية شاملة للطرفين، وتدعم النوافذ التي تتجاوز منتصف الليل */
    public static boolean inWindow(int minute, int start, int end) {
        if (start <= end) return minute >= start && minute <= end;
        return minute >= start || minute <= end;
    }

    public boolean inCheckInWindow(int minute) {
        return inWindow(minute, inStart, inEnd);
    }

    public boolean inCheckOutWindow(int minute) {
        return inWindow(minute, outStart, outEnd);
    }

    /** الدقائق المطلوبة في هذا اليوم (صفر في أيام العطلة، فيصبح كل العمل أوفر تايم) */
    public int requiredMinutes(LocalDate d) {
        return isWorkDay(d) ? workMinutes : 0;
    }

    public boolean matchesSsid(String current) {
        String cur = normalizeSsid(current);
        if (cur.isEmpty()) return false;
        for (String s : ssid.split(",")) {
            if (cur.equalsIgnoreCase(normalizeSsid(s))) return true;
        }
        return false;
    }

    /** يزيل علامات التنصيص التي يضيفها أندرويد ويتجاهل الاسم غير المعروف */
    public static String normalizeSsid(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length() - 1);
        if (s.equalsIgnoreCase("<unknown ssid>")) return "";
        return s.trim();
    }
}
