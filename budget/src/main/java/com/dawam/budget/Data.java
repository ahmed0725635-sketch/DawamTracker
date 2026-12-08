package com.dawam.budget;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** كل بيانات التطبيق في مكان واحد (تُحفظ كملف JSON، وهي نفسها النسخة الاحتياطية) */
public final class Data {
    public static final int VERSION = 1;

    public Settings settings = new Settings();
    public final List<Category> categories = new ArrayList<>();
    public final List<Txn> txns = new ArrayList<>();
    public final List<Commitment> commitments = new ArrayList<>();
    public final List<Goal> goals = new ArrayList<>();
    public final List<Debt> debts = new ArrayList<>();
    /** آخر قيم أوفر تايم قُرئت من «سجل الدوام» لكل شهر عمل */
    public final Map<YearMonth, Double> overtimeCache = new HashMap<>();
    /** رسائل البنك التي سبق تسجيلها أو تجاهلها */
    public final List<String> seenSms = new ArrayList<>();
    private long lastId;

    public static Data fresh() {
        Data d = new Data();
        d.categories.addAll(Category.defaults());
        d.lastId = 1000;
        return d;
    }

    public long nextId() {
        long now = System.currentTimeMillis();
        lastId = Math.max(lastId + 1, now);
        return lastId;
    }

    /* ------------------------- استعلامات ------------------------- */

    public Cycle cycle(LocalDate d) {
        return Cycle.containing(d, settings.payday);
    }

    public Cycle cycle(YearMonth m) {
        return Cycle.of(m, settings.payday);
    }

    /** أوفر تايم شهر عمل: اليدوي أولاً، ثم المقروء من «سجل الدوام» */
    public double overtimeOf(YearMonth workMonth) {
        Double manual = settings.overtimeManual.get(workMonth);
        if (manual != null) return manual;
        if (!settings.overtimeAuto) return 0;
        Double auto = overtimeCache.get(workMonth);
        return auto == null ? 0 : auto;
    }

    public Budget budget(Cycle c) {
        return Budget.compute(settings, c, txns, commitments, visibleCategories(),
                overtimeOf(settings.overtimeWorkMonth(c.month)));
    }

    public List<Txn> txnsIn(Cycle c) {
        List<Txn> l = new ArrayList<>();
        for (Txn t : txns) if (c.contains(t.date())) l.add(t);
        l.sort((a, b) -> Long.compare(b.time, a.time));
        return l;
    }

    public List<Category> visibleCategories() {
        List<Category> l = new ArrayList<>();
        for (Category c : categories) if (!c.hidden) l.add(c);
        return l;
    }

    public Category category(long id) {
        for (Category c : categories) if (c.id == id) return c;
        for (Category c : categories) if (c.id == Category.OTHER) return c;
        return categories.isEmpty() ? new Category(Category.OTHER, "أخرى", "dots", 8, 0) : categories.get(0);
    }

    public Commitment commitment(long id) {
        for (Commitment c : commitments) if (c.id == id) return c;
        return null;
    }

    public Goal goal(long id) {
        for (Goal g : goals) if (g.id == id) return g;
        return null;
    }

    public Debt debt(long id) {
        for (Debt d : debts) if (d.id == id) return d;
        return null;
    }

    public Txn txn(long id) {
        for (Txn t : txns) if (t.id == id) return t;
        return null;
    }

    /** المدخر في هدف = المبلغ الابتدائي + حركات الادخار له − السحب منه */
    public double savedIn(Goal g) {
        double s = g.initial;
        for (Txn t : txns) {
            if (t.source != Txn.GOAL || t.ref != g.id) continue;
            if (t.type == Txn.SAVING) s += t.amount;
            else if (t.type == Txn.INCOME) s -= t.amount;
        }
        return Math.max(0, s);
    }

    public double totalSaved() {
        double s = 0;
        for (Goal g : goals) s += savedIn(g);
        return s;
    }

    /* ------------------------- تعديلات ------------------------- */

    public Txn add(Txn t) {
        if (t.id == 0) t.id = nextId();
        txns.add(t);
        return t;
    }

    public boolean removeTxn(long id) {
        return txns.removeIf(t -> t.id == id);
    }

    /** تسجيل دفع التزام في دورته (مرة واحدة) */
    public Txn payCommitment(Commitment c, LocalDate date) {
        Txn t = new Txn(c.amount, Txn.EXPENSE, c.category, c.name, Txn.millis(date));
        t.source = Txn.COMMITMENT;
        t.ref = c.id;
        return add(t);
    }

    /**
     * يسجّل تلقائياً الالتزامات التي حلّ موعدها في الدورة الحالية ولم تُسجَّل.
     *
     * @return عدد ما سُجّل
     */
    public int autoPayDue(LocalDate today) {
        Budget b = budget(cycle(today));
        int n = 0;
        for (Budget.Due d : b.dues) {
            if (!d.paid && !d.date.isAfter(today)) {
                payCommitment(d.commitment, d.date);
                n++;
            }
        }
        return n;
    }

    /** إضافة ادخار لهدف (يُخصم من ميزانية الدورة) */
    public Txn deposit(Goal g, double amount, LocalDate date) {
        Txn t = new Txn(amount, Txn.SAVING, Category.SAVING, g.name, Txn.millis(date));
        t.source = Txn.GOAL;
        t.ref = g.id;
        return add(t);
    }

    /** سحب من هدف (يعود دخلاً إضافياً للدورة) */
    public Txn withdraw(Goal g, double amount, LocalDate date) {
        Txn t = new Txn(Math.min(amount, savedIn(g)), Txn.INCOME, Category.INCOME, "سحب من: " + g.name,
                Txn.millis(date));
        t.source = Txn.GOAL;
        t.ref = g.id;
        return add(t);
    }

    /**
     * دفعة على دين: إن كان عليّ فهي مصروف، وإن كان لي فهي دخل.
     *
     * @param record تسجيلها في ميزانية الدورة
     */
    public void payDebt(Debt d, double amount, LocalDate date, boolean record) {
        double a = Math.min(amount, d.rest());
        if (a <= 0) return;
        d.paid += a;
        if (!record) return;
        boolean out = d.direction == Debt.I_OWE;
        Txn t = new Txn(a, out ? Txn.EXPENSE : Txn.INCOME, out ? Category.DEBTS : Category.INCOME,
                (out ? "سداد لـ " : "استلام من ") + d.person, Txn.millis(date));
        t.source = Txn.DEBT;
        t.ref = d.id;
        add(t);
    }

    public double debtsTotal(int direction) {
        double s = 0;
        for (Debt d : debts) if (d.direction == direction) s += d.rest();
        return s;
    }

    /** هل سُجّلت هذه الرسالة من قبل؟ */
    public boolean seen(String key) {
        return seenSms.contains(key);
    }

    public void markSeen(String key) {
        if (key == null || key.isEmpty() || seenSms.contains(key)) return;
        seenSms.add(key);
        while (seenSms.size() > 600) seenSms.remove(0);
    }

    /**
     * يسجّل رسالة بنك تلقائياً إن لم تُسجَّل من قبل.
     * يتجاهل أيضاً نفس المبلغ إذا سُجّل تلقائياً خلال 5 دقائق (نفس العملية من الرسالة ومن إشعار تطبيق البنك).
     */
    public Txn addSms(SmsParser.Result r, String key, long time) {
        if (seenSms.contains(key)) return null;
        for (Txn t : txns) {
            if (t.source == Txn.SMS && Math.abs(t.amount - r.amount) < 0.005 && Math.abs(t.time - time) < 5 * 60_000L) {
                markSeen(key);
                return null;
            }
        }
        markSeen(key);
        Txn t = new Txn(r.amount, Txn.EXPENSE, r.category,
                r.merchant.isEmpty() ? r.kind : r.merchant, time);
        t.source = Txn.SMS;
        t.smsKey = key;
        return add(t);
    }

    /* ------------------------- JSON ------------------------- */

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("app", "Mizanyati").put("version", VERSION).put("lastId", lastId);
        o.put("settings", settings.toJson());
        JSONArray a = new JSONArray();
        for (Category c : categories) a.put(c.toJson());
        o.put("categories", a);
        a = new JSONArray();
        for (Txn t : txns) a.put(t.toJson());
        o.put("txns", a);
        a = new JSONArray();
        for (Commitment c : commitments) a.put(c.toJson());
        o.put("commitments", a);
        a = new JSONArray();
        for (Goal g : goals) a.put(g.toJson());
        o.put("goals", a);
        a = new JSONArray();
        for (Debt d : debts) a.put(d.toJson());
        o.put("debts", a);
        JSONObject ot = new JSONObject();
        for (Map.Entry<YearMonth, Double> e : overtimeCache.entrySet()) ot.put(e.getKey().toString(), e.getValue());
        o.put("overtimeCache", ot);
        a = new JSONArray();
        for (String s : seenSms) a.put(s);
        o.put("seenSms", a);
        return o;
    }

    public String toJsonString() {
        try {
            return toJson().toString(1);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** يقرأ البيانات أو النسخة الاحتياطية؛ يرمي استثناء إن لم يكن الملف من «ميزانيتي» */
    public static Data fromJson(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        if (!"Mizanyati".equals(o.optString("app"))) throw new JSONException("ليس ملف ميزانيتي");
        Data d = new Data();
        d.lastId = o.optLong("lastId", 1000);
        d.settings = Settings.fromJson(o.optJSONObject("settings"));
        JSONArray a = o.optJSONArray("categories");
        if (a != null) for (int i = 0; i < a.length(); i++) d.categories.add(Category.fromJson(a.getJSONObject(i)));
        if (d.categories.isEmpty()) d.categories.addAll(Category.defaults());
        a = o.optJSONArray("txns");
        if (a != null) for (int i = 0; i < a.length(); i++) d.txns.add(Txn.fromJson(a.getJSONObject(i)));
        a = o.optJSONArray("commitments");
        if (a != null) for (int i = 0; i < a.length(); i++) d.commitments.add(Commitment.fromJson(a.getJSONObject(i)));
        a = o.optJSONArray("goals");
        if (a != null) for (int i = 0; i < a.length(); i++) d.goals.add(Goal.fromJson(a.getJSONObject(i)));
        a = o.optJSONArray("debts");
        if (a != null) for (int i = 0; i < a.length(); i++) d.debts.add(Debt.fromJson(a.getJSONObject(i)));
        JSONObject ot = o.optJSONObject("overtimeCache");
        if (ot != null) {
            for (java.util.Iterator<String> it = ot.keys(); it.hasNext(); ) {
                String k = it.next();
                YearMonth m = Commitment.month(k);
                if (m != null) d.overtimeCache.put(m, ot.optDouble(k, 0));
            }
        }
        a = o.optJSONArray("seenSms");
        if (a != null) for (int i = 0; i < a.length(); i++) d.seenSms.add(a.optString(i));
        for (Txn t : d.txns) d.lastId = Math.max(d.lastId, t.id);
        return d;
    }
}
