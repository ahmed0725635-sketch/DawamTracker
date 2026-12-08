package com.dawam.budget;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;

/** دين أو سلفة: عليّ لشخص، أو لي عند شخص */
public final class Debt {
    /** عليّ (أنا المدين) */
    public static final int I_OWE = 0;
    /** لي (أنا الدائن) */
    public static final int OWED_TO_ME = 1;

    public long id;
    public String person = "";
    public double amount;
    public double paid;
    public int direction = I_OWE;
    public LocalDate due;
    public String note = "";

    public double rest() {
        return Math.max(0, amount - paid);
    }

    public boolean settled() {
        return rest() < 0.005;
    }

    public JSONObject toJson() throws JSONException {
        return new JSONObject().put("id", id).put("person", person).put("amount", amount).put("paid", paid)
                .put("direction", direction).put("due", due == null ? "" : due.toString()).put("note", note);
    }

    public static Debt fromJson(JSONObject o) {
        Debt d = new Debt();
        d.id = o.optLong("id");
        d.person = o.optString("person", "");
        d.amount = o.optDouble("amount", 0);
        d.paid = o.optDouble("paid", 0);
        d.direction = o.optInt("direction", I_OWE);
        String due = o.optString("due", "");
        try {
            d.due = due.isEmpty() ? null : LocalDate.parse(due);
        } catch (RuntimeException e) {
            d.due = null;
        }
        d.note = o.optString("note", "");
        return d;
    }
}
