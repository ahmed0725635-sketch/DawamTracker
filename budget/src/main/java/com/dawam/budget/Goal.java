package com.dawam.budget;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** هدف ادخار: المبلغ المدّخر يُحسب من حركات الادخار المرتبطة به */
public final class Goal {
    /** هدف يديره التطبيق لتمويل الالتزامات السنوية */
    public static final String SYSTEM_YEARLY = "yearly";

    /** بند داخل الهدف (مثل: المهر، القاعة، الأثاث) بتقدير ومبلغ دُفع فعلاً */
    public static final class Item {
        public String name = "";
        public double estimate;
        public double paid;

        JSONObject toJson() throws JSONException {
            return new JSONObject().put("name", name).put("estimate", estimate).put("paid", paid);
        }

        static Item fromJson(JSONObject o) {
            Item i = new Item();
            i.name = o.optString("name", "");
            i.estimate = o.optDouble("estimate", 0);
            i.paid = o.optDouble("paid", 0);
            return i;
        }
    }

    public long id;
    public String name = "";
    public double target;
    /** المبلغ المدخر قبل استخدام التطبيق */
    public double initial;
    /** الموعد المستهدف (اختياري) */
    public YearMonth deadline;
    public String icon = "goal";
    public int color = 6;
    /** الإيداع الشهري المخطط يوم الراتب (0 = بلا خطة) */
    public double monthly;
    /** فارغ للأهداف العادية، أو SYSTEM_YEARLY */
    public String system = "";
    public final List<Item> items = new ArrayList<>();

    public boolean isYearlyFund() {
        return SYSTEM_YEARLY.equals(system);
    }

    public double progress(double saved) {
        return target <= 0 ? 0 : Math.min(1, saved / target);
    }

    /** المبلغ الشهري المطلوب للوصول للهدف في موعده (0 بلا موعد) */
    public double monthlyNeeded(double saved, YearMonth now) {
        if (deadline == null) return 0;
        double rest = Math.max(0, target - saved);
        long months = Math.max(1, now.until(deadline, java.time.temporal.ChronoUnit.MONTHS) + 1);
        return rest / months;
    }

    /** الشهر المتوقع للوصول بالإيداع الشهري المخطط (null إن لم توجد خطة) */
    public YearMonth reachBy(double saved, YearMonth now) {
        if (monthly <= 0) return null;
        double rest = Math.max(0, target - saved);
        if (rest <= 0) return now;
        return now.plusMonths((long) Math.ceil(rest / monthly) - 1);
    }

    public double itemsEstimate() {
        double s = 0;
        for (Item i : items) s += i.estimate;
        return s;
    }

    public double itemsPaid() {
        double s = 0;
        for (Item i : items) s += i.paid;
        return s;
    }

    public JSONObject toJson() throws JSONException {
        JSONArray a = new JSONArray();
        for (Item i : items) a.put(i.toJson());
        return new JSONObject().put("id", id).put("name", name).put("target", target).put("initial", initial)
                .put("deadline", deadline == null ? "" : deadline.toString()).put("icon", icon).put("color", color)
                .put("monthly", monthly).put("system", system).put("items", a);
    }

    public static Goal fromJson(JSONObject o) {
        Goal g = new Goal();
        g.id = o.optLong("id");
        g.name = o.optString("name", "");
        g.target = o.optDouble("target", 0);
        g.initial = o.optDouble("initial", 0);
        g.deadline = Commitment.month(o.optString("deadline", ""));
        g.icon = o.optString("icon", "goal");
        g.color = o.optInt("color", 6);
        g.monthly = Math.max(0, o.optDouble("monthly", 0));
        g.system = o.optString("system", "");
        JSONArray a = o.optJSONArray("items");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null) g.items.add(Item.fromJson(x));
        }
        return g;
    }
}
