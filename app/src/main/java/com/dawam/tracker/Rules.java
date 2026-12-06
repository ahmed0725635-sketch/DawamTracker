package com.dawam.tracker;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** قواعد الحضور والانصراف التلقائي (منطق صافٍ قابل للاختبار) */
public final class Rules {
    private Rules() {
    }

    /** حضور تلقائي: يوم دوام، داخل نافذة الحضور، ولم يُسجَّل حضور اليوم بعد */
    public static boolean shouldAutoCheckIn(Config cfg, LocalDate date, int minute, Record today) {
        return cfg.autoEnabled
                && cfg.isWorkDay(date)
                && cfg.inCheckInWindow(minute)
                && (today == null || !today.hasIn());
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
