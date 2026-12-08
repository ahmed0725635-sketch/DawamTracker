package com.dawam.budget;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.YearMonth;

/** هدف ادخار: المبلغ المدّخر يُحسب من حركات الادخار المرتبطة به */
public final class Goal {
    public long id;
    public String name = "";
    public double target;
    /** المبلغ المدخر قبل استخدام التطبيق */
    public double initial;
    /** الموعد المستهدف (اختياري) */
    public YearMonth deadline;
    public String icon = "goal";
    public int color = 6;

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

    public JSONObject toJson() throws JSONException {
        return new JSONObject().put("id", id).put("name", name).put("target", target).put("initial", initial)
                .put("deadline", deadline == null ? "" : deadline.toString()).put("icon", icon).put("color", color);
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
        return g;
    }
}
