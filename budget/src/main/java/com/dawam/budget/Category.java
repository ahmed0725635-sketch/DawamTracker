package com.dawam.budget;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** فئة مصروف بأيقونة ولون وميزانية شهرية اختيارية (0 = بلا حد) */
public final class Category {
    // معرّفات ثابتة للفئات الافتراضية (يستخدمها محلل الرسائل)
    public static final long GROCERY = 1, FOOD = 2, FUEL = 3, BILLS = 4, CAR = 5, HOME = 6,
            HEALTH = 7, SHOPPING = 8, FAMILY = 9, DEBTS = 10, OTHER = 11, SAVING = 12, INCOME = 13, CASH = 14,
    /** علامة في تذكّر المتاجر: هذا المستفيد حسابك أو محفظتك (التحويل له ليس مصروفاً) */
    TRANSFER_MARK = -7;

    /** أسماء الأيقونات (تُحوَّل إلى موارد في Icons) */
    public static final String[] ICONS = {"cart", "cup", "fuel", "bolt", "car", "home", "heart", "bag",
            "family", "hand", "dots", "gift", "book", "plane", "phone", "wallet", "goal", "repeat", "money"};
    /** عدد الألوان في لوحة المربعات */
    public static final int COLORS = 9;

    public long id;
    public String name;
    public String icon;
    public int color;
    public double budget;
    public boolean hidden;
    /** يُرحَّل ما بقي من ميزانية الفئة في الدورة السابقة إلى هذه */
    public boolean rollover;

    public Category(long id, String name, String icon, int color, double budget) {
        this.id = id;
        this.name = name;
        this.icon = icon;
        this.color = color;
        this.budget = budget;
    }

    /** الفئات الافتراضية (يمكن تعديل أسمائها وميزانياتها وإضافة غيرها) */
    public static List<Category> defaults() {
        List<Category> l = new ArrayList<>();
        l.add(new Category(GROCERY, "تموين", "cart", 0, 0));
        l.add(new Category(FOOD, "مطاعم وقهوة", "cup", 1, 0));
        l.add(new Category(FUEL, "بنزين", "fuel", 5, 0));
        l.add(new Category(BILLS, "فواتير", "bolt", 2, 0));
        l.add(new Category(CAR, "سيارة", "car", 8, 0));
        l.add(new Category(HOME, "سكن", "home", 7, 0));
        l.add(new Category(HEALTH, "صحة", "heart", 4, 0));
        l.add(new Category(SHOPPING, "تسوق", "bag", 3, 0));
        l.add(new Category(FAMILY, "عائلة", "family", 6, 0));
        l.add(new Category(DEBTS, "ديون وسلف", "hand", 4, 0));
        l.add(cash());
        l.add(new Category(OTHER, "أخرى", "dots", 8, 0));
        return l;
    }

    /** سحب نقدي من الصراف: يُحسب مصروفاً عند السحب، وما يُدفع منه نقداً لا يُحسب مرة ثانية */
    public static Category cash() {
        return new Category(CASH, "سحب نقدي", "money", 0, 0);
    }

    public JSONObject toJson() throws JSONException {
        return new JSONObject().put("id", id).put("name", name).put("icon", icon)
                .put("color", color).put("budget", budget).put("hidden", hidden).put("rollover", rollover);
    }

    public static Category fromJson(JSONObject o) {
        Category c = new Category(o.optLong("id"), o.optString("name", "فئة"), o.optString("icon", "dots"),
                o.optInt("color", 0), o.optDouble("budget", 0));
        c.hidden = o.optBoolean("hidden", false);
        c.rollover = o.optBoolean("rollover", false);
        return c;
    }
}
