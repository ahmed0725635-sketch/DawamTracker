package com.dawam.budget;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** حركة مالية: مصروف أو دخل إضافي أو ادخار لهدف */
public final class Txn {
    public static final int EXPENSE = 0, INCOME = 1, SAVING = 2,
    /** تحويل بين حساباتك أو شحن محفظتك: لا يُحسب مصروفاً ولا دخلاً */
    TRANSFER = 3;
    /** المصدر */
    public static final int MANUAL = 0, SMS = 1, COMMITMENT = 2, GOAL = 3, DEBT = 4, ADJUST = 5,
    /** مبلغ مسترد من متجر: يُخصم من مصروف الفئة بدلاً من أن يُحسب دخلاً */
    REFUND = 6;

    public long id;
    public double amount;
    public int type = EXPENSE;
    public long category = Category.OTHER;
    public String note = "";
    /** الوقت بالمللي ثانية */
    public long time;
    public int source = MANUAL;
    /** معرّف الالتزام أو الهدف أو الدين المرتبط */
    public long ref;
    /** بصمة رسالة البنك لمنع التكرار */
    public String smsKey = "";
    /** مصروف دُفع نقداً من كاش سُحب سابقاً (السحب نفسه حُسب مصروفاً فلا يُحسب مرتين) */
    public boolean cash;
    /** مصروف دُفع من مدخرات هدف (مثل عربون القاعة من هدف العرس): لا يُحسب على ميزانية الشهر */
    public long goal;
    /** بند الهدف الذي دُفع له (اختياري) */
    public String item = "";
    /** من رسالة بنك تحتاج تأكيداً: ما هذه العملية؟ (تُحسب مصروفاً حتى تُصنَّف) */
    public boolean review;
    /** وسم أو مناسبة (مثل العرس، رمضان، سفر) يجمع مصاريف من فئات مختلفة */
    public String tag = "";

    public Txn() {
    }

    public Txn(double amount, int type, long category, String note, long time) {
        this.amount = amount;
        this.type = type;
        this.category = category;
        this.note = note == null ? "" : note;
        this.time = time;
    }

    public LocalDate date() {
        return dateTime().toLocalDate();
    }

    public LocalDateTime dateTime() {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(time), ZoneId.systemDefault());
    }

    public static long millis(LocalDateTime t) {
        return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    public static LocalDate dateOf(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()).toLocalDate();
    }

    public static long millis(LocalDate d) {
        return millis(d.atTime(12, 0));
    }

    public JSONObject toJson() throws JSONException {
        return new JSONObject().put("id", id).put("amount", amount).put("type", type)
                .put("category", category).put("note", note).put("time", time)
                .put("source", source).put("ref", ref).put("smsKey", smsKey).put("cash", cash).put("goal", goal).put("item", item).put("review", review).put("tag", tag);
    }

    public static Txn fromJson(JSONObject o) {
        Txn t = new Txn(o.optDouble("amount", 0), o.optInt("type", EXPENSE), o.optLong("category", Category.OTHER),
                o.optString("note", ""), o.optLong("time", 0));
        t.id = o.optLong("id", 0);
        t.source = o.optInt("source", MANUAL);
        t.ref = o.optLong("ref", 0);
        t.smsKey = o.optString("smsKey", "");
        t.cash = o.optBoolean("cash", false);
        t.goal = o.optLong("goal", 0);
        t.item = o.optString("item", "");
        t.review = o.optBoolean("review", false);
        t.tag = o.optString("tag", "");
        return t;
    }
}
