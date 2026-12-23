package com.dawam.tracker;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;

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
    /** استراحة غير محسوبة من وقت العمل (دقائق)، تُخصم من مدة البقاء */
    public int breakMinutes = 0;
    /** لا تُخصم الاستراحة إلا مما زاد على 5 ساعات بقاء (نظام العمل: لا يزيد العمل المتواصل على 5 ساعات) */
    public static final int BREAK_AFTER = 300;
    public int reminderAt = 8 * 60;
    public int resetAt = 23 * 60 + 50;
    /** أيام الدوام: البت رقم DayOfWeek.getValue() (الاثنين=1 ... الأحد=7) */
    public int workDaysMask = bit(DayOfWeek.SUNDAY) | bit(DayOfWeek.MONDAY) | bit(DayOfWeek.TUESDAY)
            | bit(DayOfWeek.WEDNESDAY) | bit(DayOfWeek.THURSDAY);

    /** الحضور المتأخر: تسجيل الحضور تلقائياً بعد نافذة الحضور وحتى بداية نافذة الانصراف */
    public boolean lateCheckIn = true;
    /** يُحسب تأخيراً كل حضور بعد هذا الوقت */
    public int lateAfter = 9 * 60;

    /** طريقة التعرف على مكان العمل */
    public static final int DETECT_WIFI = 0;
    public static final int DETECT_LOCATION = 1;
    public static final int DETECT_EITHER = 2;
    public int detectMode = DETECT_WIFI;
    /** موقع العمل (Double.NaN = غير محدد) ونصف قطر المنطقة بالمتر */
    public double workLat = Double.NaN;
    public double workLon = Double.NaN;
    public int workRadius = 150;

    /** الراتب الأساسي الشهري لحساب قيمة الأوفر تايم (0 = لا يُحسب) */
    public double salary = 0;
    /** أجر الساعة = الراتب ÷ عدد الأيام ÷ ساعات الدوام */
    /** عدد الأيام الذي يُقسم عليه الراتب، أو PAY_DAYS_AUTO لأيام الدوام الفعلية في كل شهر */
    public int salaryDivisorDays = PAY_DAYS_AUTO;
    public static final int PAY_DAYS_AUTO = 0;
    /** معامل الأوفر تايم في أيام الدوام وفي أيام العطلة */
    public double otRate = 1.5;
    public double holidayRate = 1.5;
    /** الأوفر تايم بالساعات الكاملة فقط: كسور الساعة في كل يوم لا تُحسب (2:05 و2:50 = ساعتان) */
    public boolean wholeHours = true;
    public String employeeName = "";

    public boolean usesWifi() {
        return detectMode == DETECT_WIFI || detectMode == DETECT_EITHER;
    }

    public boolean usesLocation() {
        return detectMode == DETECT_LOCATION || detectMode == DETECT_EITHER;
    }

    public boolean hasWorkLocation() {
        return !Double.isNaN(workLat) && !Double.isNaN(workLon);
    }

    public boolean hasSsid() {
        return !ssid.trim().isEmpty();
    }

    /** هل تكفي الإعدادات للتعرف على مكان العمل؟ */
    public boolean detectionConfigured() {
        boolean wifi = usesWifi() && hasSsid();
        boolean loc = usesLocation() && hasWorkLocation();
        return wifi || loc;
    }

    /**
     * هل الجهاز داخل منطقة العمل؟ مع هامش عند الخروج حتى لا تتذبذب الحالة بسبب دقة الموقع.
     *
     * @param distance المسافة عن موقع العمل بالمتر
     * @param accuracy دقة القراءة بالمتر (0 = غير معروفة)
     * @param wasInside الحالة السابقة
     */
    public boolean geoInside(double distance, float accuracy, boolean wasInside) {
        if (accuracy > 1000) return wasInside; // قراءة غير دقيقة: لا نغيّر الحالة
        if (!wasInside) return distance <= workRadius;
        double exitMargin = Math.max(50, Math.min(accuracy, 300));
        return distance <= workRadius + exitMargin;
    }

    /** نافذة الحضور المتأخر: بعد نهاية نافذة الحضور وقبل بداية نافذة الانصراف */
    public boolean inLateWindow(int minute) {
        return lateCheckIn && !inCheckInWindow(minute) && inWindow(minute, inEnd, outStart) && minute != outStart;
    }

    /** عدد أيام الدوام في شهر حسب أيام الدوام المختارة في الأسبوع */
    public int workDaysInMonth(YearMonth ym) {
        int n = 0;
        for (int d = 1; d <= ym.lengthOfMonth(); d++) if (isWorkDay(ym.atDay(d))) n++;
        return n;
    }

    /** عدد الأيام الذي يُقسم عليه الراتب في شهر معيّن */
    public int payDays(YearMonth ym) {
        return salaryDivisorDays > 0 ? salaryDivisorDays : workDaysInMonth(ym);
    }

    public boolean autoPayDays() {
        return salaryDivisorDays <= 0;
    }

    /** أجر الساعة الأساسي في شهر معيّن */
    public double hourlyRate(YearMonth ym) {
        int days = payDays(ym);
        if (salary <= 0 || days <= 0 || workMinutes <= 0) return 0;
        return salary / days / (workMinutes / 60.0);
    }

    /** أجر الساعة في الشهر الحالي */
    public double hourlyRate() {
        return hourlyRate(YearMonth.now());
    }

    /** قيمة الأوفر تايم ليوم معيّن (بأجر الساعة في شهر ذلك اليوم) */
    public double overtimePay(LocalDate date, int overtimeMinutes) {
        double rate = isWorkDay(date) ? otRate : holidayRate;
        return overtimeMinutes / 60.0 * hourlyRate(YearMonth.from(date)) * rate;
    }

    /** دقائق التأخير (أيام الدوام فقط) */
    public int lateMinutes(LocalDate date, int inMinute) {
        if (inMinute < 0 || !isWorkDay(date)) return 0;
        return Math.max(0, inMinute - lateAfter);
    }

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
    /** مدة العمل الفعلي = مدة البقاء − الاستراحة (بعد أول 5 ساعات) */
    public int workedMinutes(int stay) {
        if (stay < 0) return stay;
        return stay - Math.min(breakMinutes, Math.max(0, stay - BREAK_AFTER));
    }

    /** مدة البقاء اللازمة ليبلغ العمل الفعلي عدداً معيّناً من الدقائق */
    public int stayNeeded(int workMinutes) {
        return workMinutes <= BREAK_AFTER ? workMinutes : workMinutes + breakMinutes;
    }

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
