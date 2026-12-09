package com.dawam.budget;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.YearMonth;

/**
 * التزام شهري ثابت (إيجار، قسط، فاتورة، اشتراك) يُحجز مبلغه من بداية الدورة،
 * أو جمعية: قسط شهري ثابت، وفي شهر دورك تستلم (عدد الأعضاء × القسط).
 */
public final class Commitment {
    public static final int NORMAL = 0, JAMIYA = 1;

    public long id;
    public String name = "";
    public double amount;
    /** يوم الاستحقاق من الشهر */
    public int day = 1;
    public long category = Category.BILLS;
    public boolean active = true;
    public boolean remind = true;
    public int kind = NORMAL;
    /** أول شهر (للجمعية والأقساط)، اختياري */
    public YearMonth start;
    /** آخر شهر للقسط، اختياري (null = مستمر) */
    public YearMonth end;
    /** الجمعية: عدد الأعضاء (= عدد الأشهر) */
    public int members;
    /** الجمعية: ترتيب دوري في الاستلام (1 = أول شهر) */
    public int myTurn;
    /** التزام سنوي (تجديد الاستمارة، التأمين، رسوم سنوية) يُستحق مرة في السنة */
    public boolean yearly;
    /** شهر الاستحقاق للالتزام السنوي (1–12) */
    public int dueMonth = 1;

    /** هل يُستحق في هذه الدورة؟ السنوي فقط في الدورة التي يقع فيها موعده */
    public boolean appliesIn(Cycle c) {
        if (!appliesTo(c.month)) return false;
        return !yearly || c.dateOfDay(day).getMonthValue() == dueMonth;
    }

    /** موعد الاستحقاق السنوي القادم (اليوم أو بعده) */
    public java.time.LocalDate nextYearlyDue(java.time.LocalDate today) {
        java.time.LocalDate d = Cycle.payday(YearMonth.of(today.getYear(), dueMonth), day);
        if (d.isBefore(today)) d = Cycle.payday(YearMonth.of(today.getYear() + 1, dueMonth), day);
        return d;
    }

    /** المبلغ المتبقي على قسط له آخر شهر (من الشهر m وحتى النهاية) أو -1 إن كان مستمراً */
    public double remainingTotal(YearMonth m) {
        int left = monthsLeft(m);
        return left < 0 || kind == JAMIYA ? -1 : amount * (left + 1);
    }

    /** هل يُستحق هذا الالتزام في دورة راتب الشهر m؟ */
    public boolean appliesTo(YearMonth m) {
        if (!active) return false;
        if (start != null && m.isBefore(start)) return false;
        YearMonth last = lastMonth();
        return last == null || !m.isAfter(last);
    }

    /** آخر شهر للالتزام (للجمعية يُحسب من عدد الأعضاء) */
    public YearMonth lastMonth() {
        if (kind == JAMIYA && start != null && members > 0) return start.plusMonths(members - 1);
        return end;
    }

    /** شهر استلام الجمعية */
    public YearMonth payoutMonth() {
        if (kind != JAMIYA || start == null || myTurn < 1) return null;
        return start.plusMonths(myTurn - 1);
    }

    /** مبلغ الاستلام في الشهر m (0 إن لم يكن شهر دورك) */
    public double payoutIn(YearMonth m) {
        YearMonth p = payoutMonth();
        return p != null && p.equals(m) && active ? amount * members : 0;
    }

    /** الأشهر المتبقية بعد الشهر m (للأقساط والجمعيات) أو -1 إن كان مستمراً */
    public int monthsLeft(YearMonth m) {
        YearMonth last = lastMonth();
        if (last == null) return -1;
        return (int) Math.max(0, m.until(last, java.time.temporal.ChronoUnit.MONTHS));
    }

    public JSONObject toJson() throws JSONException {
        return new JSONObject().put("id", id).put("name", name).put("amount", amount).put("day", day)
                .put("category", category).put("active", active).put("remind", remind).put("kind", kind)
                .put("start", start == null ? "" : start.toString()).put("end", end == null ? "" : end.toString())
                .put("members", members).put("myTurn", myTurn).put("yearly", yearly).put("dueMonth", dueMonth);
    }

    public static Commitment fromJson(JSONObject o) {
        Commitment c = new Commitment();
        c.id = o.optLong("id");
        c.name = o.optString("name", "");
        c.amount = o.optDouble("amount", 0);
        c.day = o.optInt("day", 1);
        c.category = o.optLong("category", Category.BILLS);
        c.active = o.optBoolean("active", true);
        c.remind = o.optBoolean("remind", true);
        c.kind = o.optInt("kind", NORMAL);
        c.start = month(o.optString("start", ""));
        c.end = month(o.optString("end", ""));
        c.members = o.optInt("members", 0);
        c.myTurn = o.optInt("myTurn", 0);
        c.yearly = o.optBoolean("yearly", false);
        c.dueMonth = Math.max(1, Math.min(12, o.optInt("dueMonth", 1)));
        return c;
    }

    static YearMonth month(String s) {
        try {
            return s == null || s.isEmpty() ? null : YearMonth.parse(s);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
