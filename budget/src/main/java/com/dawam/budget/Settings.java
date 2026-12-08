package com.dawam.budget;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;

/** إعدادات الميزانية */
public final class Settings {
    /** الراتب الشهري الصافي */
    public double salary;
    /** يوم نزول الراتب */
    public int payday = 13;
    /** الأوفر تايم يُصرف بعد كم شهر (2 = أوفر تايم نوفمبر مع راتب يناير) */
    public int overtimeDelay = 2;
    /** قراءة الأوفر تايم تلقائياً من تطبيق «سجل الدوام» */
    public boolean overtimeAuto = true;
    /** مبالغ أوفر تايم مُدخلة يدوياً لشهر عمل معيّن (تتقدم على القيمة التلقائية) */
    public final Map<YearMonth, Double> overtimeManual = new HashMap<>();
    /** التقاط رسائل البنك */
    public boolean smsCapture = false;
    /** تذكير يومي مسائي لتسجيل المصاريف */
    public boolean dailyReminder = true;
    /** دقيقة التذكير اليومي من بداية اليوم */
    public int reminderMinute = 21 * 60;
    /** التنبيه عند تجاوز ميزانيات الفئات */
    public boolean budgetAlerts = true;
    /** نسبة التنبيه المبكر */
    public int alertPercent = 80;
    public boolean setupDone = false;

    /** شهر العمل الذي يُصرف أوفر تايمه مع راتب الدورة m */
    public YearMonth overtimeWorkMonth(YearMonth cycleMonth) {
        return cycleMonth.minusMonths(overtimeDelay);
    }

    /** شهر الراتب الذي يُصرف معه أوفر تايم شهر العمل w */
    public YearMonth overtimePaidWith(YearMonth workMonth) {
        return workMonth.plusMonths(overtimeDelay);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject ot = new JSONObject();
        for (Map.Entry<YearMonth, Double> e : overtimeManual.entrySet()) ot.put(e.getKey().toString(), e.getValue());
        return new JSONObject().put("salary", salary).put("payday", payday).put("overtimeDelay", overtimeDelay)
                .put("overtimeAuto", overtimeAuto).put("overtimeManual", ot).put("smsCapture", smsCapture)
                .put("dailyReminder", dailyReminder).put("reminderMinute", reminderMinute)
                .put("budgetAlerts", budgetAlerts).put("alertPercent", alertPercent).put("setupDone", setupDone);
    }

    public static Settings fromJson(JSONObject o) {
        Settings s = new Settings();
        if (o == null) return s;
        s.salary = o.optDouble("salary", 0);
        s.payday = clamp(o.optInt("payday", 13), 1, 31);
        s.overtimeDelay = clamp(o.optInt("overtimeDelay", 2), 0, 6);
        s.overtimeAuto = o.optBoolean("overtimeAuto", true);
        JSONObject ot = o.optJSONObject("overtimeManual");
        if (ot != null) {
            for (java.util.Iterator<String> it = ot.keys(); it.hasNext(); ) {
                String k = it.next();
                YearMonth m = Commitment.month(k);
                if (m != null) s.overtimeManual.put(m, ot.optDouble(k, 0));
            }
        }
        s.smsCapture = o.optBoolean("smsCapture", false);
        s.dailyReminder = o.optBoolean("dailyReminder", true);
        s.reminderMinute = clamp(o.optInt("reminderMinute", 21 * 60), 0, 24 * 60 - 1);
        s.budgetAlerts = o.optBoolean("budgetAlerts", true);
        s.alertPercent = clamp(o.optInt("alertPercent", 80), 50, 99);
        s.setupDone = o.optBoolean("setupDone", false);
        return s;
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
