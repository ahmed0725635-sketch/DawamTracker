package com.dawam.tracker;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** قواعد الحضور والانصراف التلقائي (منطق صافٍ قابل للاختبار) */
public final class Rules {
    private Rules() {
    }

    /**
     * حضور تلقائي: يوم دوام، ولم يُسجَّل حضور اليوم بعد، وداخل نافذة الحضور
     * (أو بعدها وقبل نافذة الانصراف إذا كان الحضور المتأخر مفعّلاً).
     */
    public static boolean shouldAutoCheckIn(Config cfg, LocalDate date, int minute, Record today) {
        return cfg.autoEnabled
                && cfg.isWorkDay(date)
                && (cfg.inCheckInWindow(minute) || cfg.inLateWindow(minute))
                && (today == null || !today.hasIn());
    }

    /** يقرأ وقتاً يكتبه المستخدم مثل 16:30 أو 4:30 أو 1630. يعيد Calc.NONE إذا كان غير صالح */
    public static int parseTime(String text) {
        if (text == null) return Calc.NONE;
        String t = text.trim()
                .replace('٠', '0').replace('١', '1').replace('٢', '2').replace('٣', '3').replace('٤', '4')
                .replace('٥', '5').replace('٦', '6').replace('٧', '7').replace('٨', '8').replace('٩', '9')
                .replace('.', ':').replace('٫', ':').replace(" ", "");
        int h, m;
        try {
            if (t.contains(":")) {
                String[] p = t.split(":");
                if (p.length != 2) return Calc.NONE;
                h = Integer.parseInt(p[0]);
                m = Integer.parseInt(p[1]);
            } else if (t.length() == 3 || t.length() == 4) {
                h = Integer.parseInt(t.substring(0, t.length() - 2));
                m = Integer.parseInt(t.substring(t.length() - 2));
            } else if (t.length() >= 1 && t.length() <= 2) {
                h = Integer.parseInt(t);
                m = 0;
            } else {
                return Calc.NONE;
            }
        } catch (NumberFormatException e) {
            return Calc.NONE;
        }
        if (h < 0 || h > 23 || m < 0 || m > 59) return Calc.NONE;
        return h * 60 + m;
    }

    /** بدء مهلة الانصراف: قطع الشبكة داخل نافذة الانصراف والسجل مفتوح ولا توجد مهلة جارية */
    public static boolean shouldStartGrace(Config cfg, int minute, Record today, long pendingAt) {
        return cfg.autoEnabled
                && pendingAt == 0
                && today != null && today.isOpen()
                && cfg.inCheckOutWindow(minute);
    }

    public static boolean graceExpired(Config cfg, long pendingAt, long now) {
        return pendingAt > 0 && now - pendingAt >= cfg.graceMinutes * 60_000L;
    }

    /**
     * عند إعادة الضبط (23:50) لسجل بلا انصراف: إذا لم يكن المستخدم على شبكة العمل
     * وكان آخر انقطاع في نفس اليوم بعد الحضور، يُعتمد وقت الانقطاع كانصراف تقديري.
     *
     * @return دقيقة الانصراف أو Calc.NONE إذا تعذّر التقدير
     */
    public static int estimatedCheckout(Record open, boolean onWork, long lastDisconnectAt) {
        if (open == null || !open.isOpen() || onWork || lastDisconnectAt <= 0) return Calc.NONE;
        LocalDateTime t = Calc.toLocal(lastDisconnectAt);
        if (!t.toLocalDate().equals(open.date)) return Calc.NONE;
        int m = Calc.minuteOfDay(t);
        return m > open.in ? m : Calc.NONE;
    }
}
