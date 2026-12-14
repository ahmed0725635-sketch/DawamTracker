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

    /* رسائل البنك من MacroDroid */
    /** رمز يضيفه MacroDroid (إضافة key) حتى لا يقبل التطبيق نصوصاً من تطبيقات أخرى */
    public String bankKey = "";
    public boolean requireKey = false;
    /** آخر نص وصل: الوقت، والنتيجة (BankTextReceiver.S_*)، وملخص قصير */
    public long lastBankAt;
    public int lastBankStatus = -1;
    public String lastBankNote = "";

    /* قفل التطبيق */
    public String pinHash = "";
    public String pinSalt = "";
    public boolean lockBiometric = true;

    /* الادخار */
    /** الهدف الذي يُودَع فيه الأوفر تايم يوم الراتب (0 = لا شيء) */
    public long overtimeGoal;
    /** إشعار خطة الادخار يوم الراتب */
    public boolean planReminder = true;
    /** ملخص الدورة المنتهية يوم الراتب */
    public boolean cycleSummary = true;
    /** سعر جرام الذهب عيار 24 بالريال لحساب نصاب الزكاة (0 = تذكير الزكاة متوقف) */
    public double goldGram;
    /** بداية الحول: أول يوم بلغت فيه المدخرات النصاب */
    public java.time.LocalDate zakatStart;
    /** آخر يوم أُرسل فيه تنبيه الزكاة (حتى لا يتكرر يومياً) */
    public java.time.LocalDate zakatNotified;
    /** تنبيه عند تجاوز المسموح اليوم */
    public boolean dailyAlert = true;
    public java.time.LocalDate dailyAlerted;
    /** اقتراح إيداع فائض نهاية الدورة */
    public boolean surplusPrompt = true;
    public YearMonth surplusNotified;
    /** تذكير شهري بإرسال النسخة الاحتياطية خارج الجوال */
    public boolean backupReminder = true;
    public java.time.LocalDate backupRemindedAt;
    /** آخر دورة أُرسل فيها إشعار خطة يوم الراتب (لا يتكرر إذا نزل الراتب مبكراً) */
    public YearMonth paydayNotified;
    /** مراجعة الحوالات وشحن المحافظ والتقسيط والعملات الأجنبية والمبالغ الكبيرة قبل احتسابها */
    public boolean reviewOn = true;
    public double reviewAbove = 1000;
    /** ملخص يومي واحد بدلاً من إشعار لكل مصروف (ما يحتاج مراجعة يبقى له إشعار) */
    public boolean digest;
    /** آخر رصيد ذكرته رسالة البنك، ووقتها */
    public double bankBalance = -1;
    public long bankBalanceAt;
    /** مراجعة أسبوعية للرصيد */
    public boolean weeklyCheck = true;
    public java.time.LocalDate weeklyCheckedAt;
    /** انتظار رسالة الراتب إذا تأخر (بعد أن وصلت رسالة راتب مرة على الأقل) */
    public boolean waitSalary = true;
    /** آخر دخل غير معتاد اقتُرح ادخاره (لا يتكرر) */
    public long bonusAskedId;

    public boolean lockOn() {
        return pinHash != null && !pinHash.isEmpty();
    }

    /** نصاب الزكاة = 85 جراماً من الذهب */
    public double nisab() {
        return goldGram * 85;
    }

    /** ينشئ رمز الأمان عند أول حاجة إليه */
    public String bankKey() {
        if (bankKey == null || bankKey.isEmpty()) {
            String chars = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
            java.security.SecureRandom r = new java.security.SecureRandom();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 8; i++) b.append(chars.charAt(r.nextInt(chars.length())));
            bankKey = b.toString();
        }
        return bankKey;
    }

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
                .put("budgetAlerts", budgetAlerts).put("alertPercent", alertPercent).put("setupDone", setupDone)
                .put("bankKey", bankKey).put("requireKey", requireKey).put("lastBankAt", lastBankAt)
                .put("lastBankStatus", lastBankStatus).put("lastBankNote", lastBankNote)
                .put("pinHash", pinHash).put("pinSalt", pinSalt).put("lockBiometric", lockBiometric)
                .put("overtimeGoal", overtimeGoal).put("planReminder", planReminder).put("cycleSummary", cycleSummary)
                .put("goldGram", goldGram).put("zakatStart", zakatStart == null ? "" : zakatStart.toString())
                .put("zakatNotified", zakatNotified == null ? "" : zakatNotified.toString())
                .put("dailyAlert", dailyAlert).put("dailyAlerted", str(dailyAlerted))
                .put("surplusPrompt", surplusPrompt).put("surplusNotified", str(surplusNotified))
                .put("backupReminder", backupReminder).put("backupRemindedAt", str(backupRemindedAt))
                .put("paydayNotified", str(paydayNotified))
                .put("reviewOn", reviewOn).put("reviewAbove", reviewAbove).put("digest", digest)
                .put("bankBalance", bankBalance).put("bankBalanceAt", bankBalanceAt)
                .put("weeklyCheck", weeklyCheck).put("weeklyCheckedAt", str(weeklyCheckedAt))
                .put("waitSalary", waitSalary).put("bonusAskedId", bonusAskedId);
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
        s.bankKey = o.optString("bankKey", "");
        s.requireKey = o.optBoolean("requireKey", false);
        s.lastBankAt = o.optLong("lastBankAt", 0);
        s.lastBankStatus = o.optInt("lastBankStatus", -1);
        s.lastBankNote = o.optString("lastBankNote", "");
        s.pinHash = o.optString("pinHash", "");
        s.pinSalt = o.optString("pinSalt", "");
        s.lockBiometric = o.optBoolean("lockBiometric", true);
        s.overtimeGoal = o.optLong("overtimeGoal", 0);
        s.planReminder = o.optBoolean("planReminder", true);
        s.cycleSummary = o.optBoolean("cycleSummary", true);
        s.goldGram = Math.max(0, o.optDouble("goldGram", 0));
        s.zakatStart = date(o.optString("zakatStart", ""));
        s.zakatNotified = date(o.optString("zakatNotified", ""));
        s.dailyAlert = o.optBoolean("dailyAlert", true);
        s.dailyAlerted = date(o.optString("dailyAlerted", ""));
        s.surplusPrompt = o.optBoolean("surplusPrompt", true);
        s.surplusNotified = Commitment.month(o.optString("surplusNotified", ""));
        s.backupReminder = o.optBoolean("backupReminder", true);
        s.backupRemindedAt = date(o.optString("backupRemindedAt", ""));
        s.paydayNotified = Commitment.month(o.optString("paydayNotified", ""));
        s.reviewOn = o.optBoolean("reviewOn", true);
        s.reviewAbove = Math.max(0, o.optDouble("reviewAbove", 1000));
        s.digest = o.optBoolean("digest", false);
        s.bankBalance = o.optDouble("bankBalance", -1);
        s.bankBalanceAt = o.optLong("bankBalanceAt", 0);
        s.weeklyCheck = o.optBoolean("weeklyCheck", true);
        s.weeklyCheckedAt = date(o.optString("weeklyCheckedAt", ""));
        s.waitSalary = o.optBoolean("waitSalary", true);
        s.bonusAskedId = o.optLong("bonusAskedId", 0);
        return s;
    }

    static java.time.LocalDate date(String s) {
        try {
            return s == null || s.isEmpty() ? null : java.time.LocalDate.parse(s);
        } catch (RuntimeException e) {
            return null;
        }
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static String str(Object o) {
        return o == null ? "" : o.toString();
    }
}
