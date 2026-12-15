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
    /** فئة اختارها المستخدم لتاجر معيّن، تُستخدم تلقائياً في المرات القادمة */
    public final Map<String, Long> merchantCats = new HashMap<>();
    /** اشتراكات مقترحة رفضها المستخدم */
    public final List<String> dismissedSubs = new ArrayList<>();
    /** يوم نزول الراتب فعلاً لكل شهر (إن نزل قبل موعده تبدأ الدورة منه) */
    public final Map<YearMonth, LocalDate> salaryDates = new HashMap<>();
    /** مبلغ الراتب الفعلي من رسالة البنك لكل شهر (إن اختلف عن المسجل) */
    public final Map<YearMonth, Double> salaryPaid = new HashMap<>();
    /** مصاريف مفضلة تُسجَّل بضغطة */
    public final List<Favorite> favorites = new ArrayList<>();
    /** نقل مبالغ بين ميزانيات الفئات في دورة معيّنة */
    public final List<Move> moves = new ArrayList<>();
    /** قواعد التصنيف وتسمية المتاجر */
    public final List<Rule> rules = new ArrayList<>();

    /** نقل مبلغ من ميزانية فئة إلى أخرى في دورة */
    public static final class Move {
        public YearMonth month;
        public long from, to;
        public double amount;

        JSONObject toJson() throws JSONException {
            return new JSONObject().put("month", month.toString()).put("from", from).put("to", to).put("amount", amount);
        }

        static Move fromJson(JSONObject o) {
            Move m = new Move();
            m.month = Commitment.month(o.optString("month", ""));
            m.from = o.optLong("from");
            m.to = o.optLong("to");
            m.amount = o.optDouble("amount", 0);
            return m;
        }
    }

    /** قاعدة: إذا احتوى اسم المتجر على نص، تصبح فئته كذا (واسمه كذا إن حُدد) */
    public static final class Rule {
        public String match = "";
        public long category = Category.OTHER;
        public String rename = "";

        public boolean matches(String merchant) {
            if (merchant == null || match.trim().isEmpty()) return false;
            return Money.westernDigits(merchant).toLowerCase(java.util.Locale.ROOT)
                    .contains(Money.westernDigits(match.trim()).toLowerCase(java.util.Locale.ROOT));
        }

        JSONObject toJson() throws JSONException {
            return new JSONObject().put("match", match).put("category", category).put("rename", rename);
        }

        static Rule fromJson(JSONObject o) {
            Rule r = new Rule();
            r.match = o.optString("match", "");
            r.category = o.optLong("category", Category.OTHER);
            r.rename = o.optString("rename", "");
            return r;
        }
    }
    private long lastId;

    {
        Cycle.earlyStarts = salaryDates;
    }

    /** مصروف متكرر يُسجَّل بضغطة (من شاشة الإضافة أو الأداة) */
    public static final class Favorite {
        public String name = "";
        public double amount;
        public long category = Category.OTHER;

        public JSONObject toJson() throws JSONException {
            return new JSONObject().put("name", name).put("amount", amount).put("category", category);
        }

        static Favorite fromJson(JSONObject o) {
            Favorite f = new Favorite();
            f.name = o.optString("name", "");
            f.amount = o.optDouble("amount", 0);
            f.category = o.optLong("category", Category.OTHER);
            return f;
        }

        public String label() {
            return name + " " + Money.fmt(amount);
        }
    }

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
        Budget b = Budget.compute(settings, c, txns, commitments, visibleCategories(),
                overtimeOf(settings.overtimeWorkMonth(c.month)));
        Double paid = salaryPaid.get(c.month);
        if (paid != null && paid > 0) b.salary = paid;
        applyMoves(b);
        // ترحيل ما بقي من ميزانيات الدورة السابقة (إن كان التطبيق مستخدماً فيها)
        boolean any = false;
        for (Category cat : categories) any |= cat.rollover && cat.budget > 0;
        if (any) {
            Cycle prev = c.prev(settings.payday);
            boolean used = false;
            for (Txn t : txns) if (t.type == Txn.EXPENSE && prev.contains(t.date())) {
                used = true;
                break;
            }
            if (used) {
                Budget pb = Budget.compute(settings, prev, txns, commitments, visibleCategories(), 0);
                applyMoves(pb);
                for (Budget.CatState s : b.categories.values()) {
                    if (!s.category.rollover || s.category.budget <= 0) continue;
                    Budget.CatState ps = pb.categories.get(s.category.id);
                    if (ps != null) s.carried = Math.max(0, ps.budget() - ps.spent);
                }
            }
        }
        return b;
    }

    private void applyMoves(Budget b) {
        for (Move m : moves) {
            if (!b.cycle.month.equals(m.month)) continue;
            Budget.CatState f = b.categories.get(m.from), t = b.categories.get(m.to);
            if (f != null) f.moved -= m.amount;
            if (t != null) t.moved += m.amount;
        }
    }

    /** ينقل مبلغاً من ميزانية فئة إلى أخرى في الدورة (مثلاً لتغطية تجاوز المطاعم من «أخرى») */
    public void moveBudget(Cycle c, long from, long to, double amount) {
        if (from == to || amount <= 0) return;
        Move m = new Move();
        m.month = c.month;
        m.from = from;
        m.to = to;
        m.amount = Math.round(amount * 100) / 100.0;
        moves.add(m);
        while (moves.size() > 300) moves.remove(0);
    }

    /** الوسوم المستخدمة (الأحدث أولاً) */
    public List<String> tags() {
        List<String> l = new ArrayList<>();
        for (int i = txns.size() - 1; i >= 0; i--) {
            String g = txns.get(i).tag;
            if (!g.isEmpty() && !l.contains(g)) l.add(g);
        }
        return l;
    }

    /** مجموع مصاريف وسم (في كل الدورات) */
    public double tagTotal(String tag) {
        double s = 0;
        for (Txn t : txns) {
            if (!tag.equals(t.tag)) continue;
            if (t.type == Txn.EXPENSE) s += t.amount;
            else if (t.type == Txn.INCOME && t.source == Txn.REFUND) s -= t.amount;
        }
        return s;
    }

    /** أول قاعدة تنطبق على اسم المتجر، أو null */
    public Rule ruleFor(String merchant) {
        for (Rule r : rules) if (r.matches(merchant)) return r;
        return null;
    }

    /**
     * يطبّق القاعدة على مشتريات الدورة الحالية التي تنطبق عليها.
     *
     * @return عدد الحركات التي تغيّرت
     */
    public int applyRule(Rule r, Cycle c) {
        int n = 0;
        for (Txn t : txns) {
            if (t.type != Txn.EXPENSE || !c.contains(t.date())) continue;
            if (t.source != Txn.SMS && t.source != Txn.MANUAL) continue;
            if (!r.matches(t.note)) continue;
            t.category = category(r.category).id;
            if (!r.rename.trim().isEmpty()) t.note = r.rename.trim();
            n++;
        }
        return n;
    }

    /**
     * فاتورة دفعتها عن مجموعة: يبقى نصيبك مصروفاً، ونصيب كل شخص سلفة لك عنده.
     *
     * @param myShare نصيبك
     * @param names   أسماء الآخرين (إن كانت فارغة تُسجَّل سلفة واحدة باسم «الأصدقاء»)
     * @return السلف المسجلة
     */
    public List<Debt> splitWithFriends(Txn t, double myShare, List<String> names) {
        List<Debt> out = new ArrayList<>();
        double others = Math.round((t.amount - myShare) * 100) / 100.0;
        if (myShare < 0 || others <= 0) return out;
        List<String> ns = new ArrayList<>();
        for (String n : names) if (n != null && !n.trim().isEmpty()) ns.add(n.trim());
        if (ns.isEmpty()) ns.add("الأصدقاء");
        double each = Math.round(others / ns.size() * 100) / 100.0;
        payItem(t, -t.amount);
        t.amount = Math.round(myShare * 100) / 100.0;
        payItem(t, t.amount);
        double left = others;
        for (int i = 0; i < ns.size(); i++) {
            double a = i == ns.size() - 1 ? Math.round(left * 100) / 100.0 : each;
            left -= a;
            Debt db = new Debt();
            db.id = nextId();
            db.direction = Debt.OWED_TO_ME;
            db.person = ns.get(i);
            db.amount = a;
            db.note = "نصيبه من: " + (t.note.isEmpty() ? category(t.category).name : t.note);
            debts.add(db);
            Txn lend = new Txn(a, Txn.EXPENSE, Category.DEBTS, "نصيب " + db.person + " من " + (t.note.isEmpty()
                    ? category(t.category).name : t.note), t.time);
            lend.source = Txn.DEBT;
            lend.ref = db.id;
            lend.cash = t.cash;
            lend.tag = t.tag;
            add(lend);
            out.add(db);
        }
        return out;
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
            if (t.type == Txn.EXPENSE && t.goal == g.id) {
                s -= t.amount;
                continue;
            }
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

    /** آخر حركة حذفها المستخدم (للتراجع، لا تُحفظ) */
    public transient Txn trash;
    public transient long trashAt;

    /** حذف بطلب المستخدم: يمكن التراجع عنه */
    public boolean deleteTxn(long id, long now) {
        Txn t = txn(id);
        if (t == null || !removeTxn(id)) return false;
        trash = t;
        trashAt = now;
        return true;
    }

    /** يعيد آخر حركة محذوفة */
    public Txn undoDelete() {
        Txn t = trash;
        trash = null;
        if (t == null || txn(t.id) != null) return null;
        txns.add(t);
        payItem(t, t.amount);
        return t;
    }

    /** الرصيد المتوقع في حسابك الآن: المتبقي + الالتزامات التي لم تُدفع بعد */
    public double expectedBalance(LocalDate today) {
        Budget b = budget(cycle(today));
        return b.remaining() + b.reserved;
    }

    public boolean removeTxn(long id) {
        Txn t = txn(id);
        if (t != null) payItem(t, -t.amount);
        return txns.removeIf(x -> x.id == id);
    }

    /** يحدّث «المدفوع» في بند الهدف عند الدفع من مدخراته */
    void payItem(Txn t, double amount) {
        if (t.goal == 0 || t.item.isEmpty()) return;
        for (Goal g : goals) {
            if (g.id != t.goal) continue;
            for (Goal.Item it : g.items) {
                if (it.name.equals(t.item)) {
                    it.paid = Math.max(0, it.paid + amount);
                    return;
                }
            }
        }
    }

    /* ------------------------- الراتب والاسترداد من رسائل البنك ------------------------- */

    /**
     * نزل الراتب (من رسالة البنك): إن نزل قبل موعده بـ 10 أيام أو أقل تبدأ دورته من اليوم.
     *
     * @return شهر الراتب الذي نزل، أو null إن لم يكن قريباً من موعد الراتب
     */
    public YearMonth salaryArrived(double amount, LocalDate day) {
        YearMonth m = null;
        for (YearMonth ym : new YearMonth[]{YearMonth.from(day).minusMonths(1), YearMonth.from(day),
                YearMonth.from(day).plusMonths(1)}) {
            long diff = java.time.temporal.ChronoUnit.DAYS.between(day, Cycle.payday(ym, settings.payday));
            if (diff >= -Cycle.MAX_LATE_DAYS && diff <= Cycle.MAX_EARLY_DAYS) m = ym;
        }
        if (m == null) return null;
        salaryDates.put(m, day);
        if (amount > 0 && Math.abs(amount - settings.salary) >= 1) salaryPaid.put(m, amount);
        else salaryPaid.remove(m);
        while (salaryDates.size() > 24) salaryDates.remove(java.util.Collections.min(salaryDates.keySet()));
        while (salaryPaid.size() > 24) salaryPaid.remove(java.util.Collections.min(salaryPaid.keySet()));
        bindStarts(day);
        return m;
    }

    /**
     * راتب الشهر الذي حلّ موعده ولم تصل رسالته بعد (إن كانت رسائل الراتب تصل عادة)، أو null.
     * خلال الانتظار تبقى الدورة السابقة مستمرة.
     */
    public YearMonth waitingSalary(LocalDate today) {
        if (!settings.waitSalary || salaryDates.isEmpty()) return null;
        for (YearMonth m : new YearMonth[]{YearMonth.from(today), YearMonth.from(today).minusMonths(1)}) {
            LocalDate p = Cycle.payday(m, settings.payday);
            if (today.isBefore(p) || !today.isBefore(p.plusDays(Cycle.MAX_LATE_DAYS))) continue;
            if (salaryDates.containsKey(m)) return null;
            if (!salaryDates.containsKey(m.minusMonths(1)) && !salaryDates.containsKey(m.minusMonths(2))) return null;
            return m;
        }
        return null;
    }

    /** يربط بدايات الدورات (الراتب المبكر أو المتأخر، وانتظار راتب لم يصل) بحسابات الدورات */
    public void bindStarts(LocalDate today) {
        YearMonth w = waitingSalary(today);
        if (w == null) {
            Cycle.earlyStarts = salaryDates;
            return;
        }
        Map<YearMonth, LocalDate> m = new HashMap<>(salaryDates);
        m.put(w, today.plusDays(1));
        Cycle.earlyStarts = m;
    }

    /**
     * مبلغ مسترد: يُخصم من مصروف نفس المتجر (أو فئته المتوقعة).
     *
     * @return الحركة، أو null إن سُجّلت الرسالة من قبل
     */
    public Txn captureRefund(SmsParser.Result r, String key, long time) {
        if (seenSms.contains(key)) return null;
        markSeen(key);
        long cat = r.category;
        String note = r.merchant;
        String mk = merchantKey(r.merchant);
        Txn match = null;
        for (Txn t : txns) {
            if (t.type != Txn.EXPENSE || mk.length() < 2 || !merchantKey(t.note).equals(mk)) continue;
            if (time - t.time > 90L * 24 * 3600_000L || t.time > time) continue;
            if (match == null || t.time > match.time) match = t;
        }
        if (match != null) {
            cat = match.category;
            note = match.note;
        } else if (!mk.isEmpty() && merchantCats.containsKey(mk)) {
            cat = merchantCats.get(mk);
        }
        Txn t = new Txn(r.amount, Txn.INCOME, category(cat).id, "استرداد" + (note.isEmpty() ? "" : ": " + note), time);
        t.source = Txn.REFUND;
        t.smsKey = key;
        return add(t);
    }

    /** يقسم مصروفاً: يُنقص المبلغ من الأصل ويُضاف جزء بفئة أخرى في نفس الوقت */
    public Txn split(Txn t, double part, long category) {
        if (t.type != Txn.EXPENSE || part <= 0 || part >= t.amount) return null;
        t.amount = Math.round((t.amount - part) * 100) / 100.0;
        Txn n = new Txn(part, Txn.EXPENSE, category, t.note, t.time);
        n.cash = t.cash;
        n.goal = t.goal;
        return add(n);
    }

    /** يغيّر فئة مصروف ويتذكرها لنفس المتجر */
    public void recategorize(Txn t, long category) {
        long old = t.category;
        t.category = category(category).id;
        if (!t.note.isEmpty() && (t.source == Txn.SMS || t.source == Txn.MANUAL)) learnMerchant(t.note, t.category);
        fixSameMerchant(t, old);
    }

    /**
     * بعد تصحيح فئة متجر: المشتريات السابقة من نفس المتجر في الدورة الحالية التي كانت بنفس الفئة الخاطئة
     * تُصحَّح أيضاً.
     *
     * @return عدد الحركات التي صُححت
     */
    public int fixSameMerchant(Txn t, long oldCategory) {
        if (t.note.isEmpty() || oldCategory == t.category) return 0;
        String mk = merchantKey(t.note);
        if (mk.length() < 2) return 0;
        Cycle cy = cycle(t.date());
        int n = 0;
        for (Txn x : txns) {
            if (x == t || x.type != Txn.EXPENSE || x.category != oldCategory || x.source != Txn.SMS) continue;
            if (!cy.contains(x.date()) || !merchantKey(x.note).equals(mk)) continue;
            x.category = t.category;
            n++;
        }
        return n;
    }

    /** أكثر الفئات استخداماً في المصاريف (للأزرار السريعة) */
    public List<Long> topCategories(int n, long except) {
        Map<Long, Integer> count = new HashMap<>();
        int seen = 0;
        for (int i = txns.size() - 1; i >= 0 && seen < 200; i--) {
            Txn t = txns.get(i);
            if (t.type != Txn.EXPENSE || t.source == Txn.COMMITMENT || t.source == Txn.ADJUST) continue;
            seen++;
            count.merge(t.category, 1, Integer::sum);
        }
        for (long c : new long[]{Category.FUEL, Category.GROCERY, Category.FOOD, Category.SHOPPING}) {
            count.putIfAbsent(c, 0);
        }
        List<Long> l = new ArrayList<>();
        for (Map.Entry<Long, Integer> e : count.entrySet()) {
            if (e.getKey() != except && e.getKey() != Category.CASH && category(e.getKey()).id == e.getKey()) l.add(e.getKey());
        }
        l.sort((a, b) -> Integer.compare(count.get(b), count.get(a)));
        return l.size() > n ? new ArrayList<>(l.subList(0, n)) : l;
    }

    /** يسجّل مصروفاً مفضلاً الآن */
    public Txn addFavorite(Favorite f, long time) {
        Txn t = new Txn(f.amount, Txn.EXPENSE, category(f.category).id, f.name, time);
        return add(t);
    }

    /* ------------------------- فائض نهاية الدورة ------------------------- */

    /** الهدف الذي يُقترح إيداع الفائض فيه: هدف الأوفر تايم، وإلا أول هدف لم يكتمل */
    public Goal surplusGoal() {
        for (Goal g : goals) if (g.id == settings.overtimeGoal) return g;
        for (Goal g : goals) if (!g.isYearlyFund() && savedIn(g) < g.target) return g;
        return null;
    }

    /** الفائض الذي يمكن إيداعه قرب نهاية الدورة (المتبقي ناقص مسموح اليوم) */
    public double surplus(LocalDate today) {
        Budget b = budget(cycle(today));
        if (b.cycle.daysLeft(today) > 2) return 0;
        double s = b.remaining() - b.dayBudget(txns, today);
        return s >= 50 ? Math.floor(s) : 0;
    }

    /** تسجيل دفع التزام في دورته (مرة واحدة) */
    public Txn payCommitment(Commitment c, LocalDate date) {
        Txn t = new Txn(c.amount, Txn.EXPENSE, c.category, c.name, Txn.millis(date));
        t.source = Txn.COMMITMENT;
        t.ref = c.id;
        add(t);
        fundYearly(c, date);
        return t;
    }

    /** الالتزام السنوي يُموَّل مما ادُّخر له شهرياً في «المصاريف السنوية» */
    private void fundYearly(Commitment c, LocalDate date) {
        if (!c.yearly) return;
        Goal fund = yearlyFund(false);
        if (fund == null) return;
        double take = Math.min(c.amount, savedIn(fund));
        if (take > 0.004) {
            Txn w = withdraw(fund, take, date);
            w.note = "من المصاريف السنوية: " + c.name;
        }
    }

    /**
     * رسالة بنك سُجّلت مصروفاً قبل موعد الالتزام بأيام قليلة وبنفس المبلغ: تُحوَّل إلى دفعة الالتزام
     * بدلاً من تسجيل الالتزام مرة ثانية.
     */
    private Txn smsMatching(double amount, LocalDate around, int days, Cycle within) {
        Txn best = null;
        for (Txn t : txns) {
            if (t.source != Txn.SMS || t.type != Txn.EXPENSE || t.ref != 0) continue;
            if (Math.abs(t.amount - amount) > 0.005) continue;
            LocalDate d = t.date();
            if (Math.abs(java.time.temporal.ChronoUnit.DAYS.between(around, d)) > days) continue;
            if (within != null && !within.contains(d)) continue;
            if (best == null || t.time > best.time) best = t;
        }
        return best;
    }

    /**
     * يسجّل تلقائياً الالتزامات التي حلّ موعدها في الدورة الحالية ولم تُسجَّل.
     *
     * @return عدد ما سُجّل
     */
    public int autoPayDue(LocalDate today) {
        return autoPay(today).size();
    }

    /** مثل autoPayDue ويعيد الحركات المسجلة */
    public List<Txn> autoPay(LocalDate today) {
        Budget b = budget(cycle(today));
        List<Txn> out = new ArrayList<>();
        for (Budget.Due d : b.dues) {
            if (!d.paid && !d.date.isAfter(today)) {
                Txn sms = smsMatching(d.commitment.amount, d.date, LINK_DAYS, b.cycle);
                if (sms != null) {
                    sms.source = Txn.COMMITMENT;
                    sms.ref = d.commitment.id;
                    sms.category = d.commitment.category;
                    sms.note = d.commitment.name;
                    fundYearly(d.commitment, sms.date());
                    out.add(sms);
                } else {
                    out.add(payCommitment(d.commitment, d.date));
                }
            }
        }
        return out;
    }

    /** إضافة ادخار لهدف (يُخصم من ميزانية الدورة) */
    public Txn deposit(Goal g, double amount, LocalDate date) {
        Txn t = new Txn(amount, Txn.SAVING, Category.SAVING, g.name, Txn.millis(date));
        t.source = Txn.GOAL;
        t.ref = g.id;
        absorbSms(t, date);
        return add(t);
    }

    /**
     * إذا سُجّلت حوالة الادخار أو سداد الدين من رسالة البنك قبل قليل كمصروف بنفس المبلغ، تُحذف تلك
     * الحركة وتُنقل بصمتها إلى الحركة الجديدة حتى لا يُخصم المبلغ مرتين.
     */
    private void absorbSms(Txn t, LocalDate date) {
        Txn sms = smsMatching(t.amount, date, 3, null);
        if (sms == null) return;
        t.smsKey = sms.smsKey;
        removeTxn(sms.id);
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
        if (out) absorbSms(t, date);
        add(t);
    }

    /* ------------------------- صندوق المراجعة ------------------------- */

    /** عمليات من رسائل البنك تنتظر أن تحدد ما هي (الأحدث أولاً) */
    public List<Txn> reviewQueue() {
        List<Txn> l = new ArrayList<>();
        for (Txn t : txns) if (t.review) l.add(t);
        l.sort((a, b) -> Long.compare(b.time, a.time));
        return l;
    }

    /** هل تحتاج العملية مراجعة قبل اعتمادها مصروفاً؟ */
    boolean needsReview(SmsParser.Result r) {
        if (!settings.reviewOn || r.category == Category.CASH) return false;
        return r.transfer || r.bnpl || !r.fx.isEmpty() || (settings.reviewAbove > 0 && r.amount >= settings.reviewAbove);
    }

    /** نعم، مصروف (بفئة مختارة) */
    public void confirmExpense(Txn t, long category) {
        t.review = false;
        if (t.type == Txn.TRANSFER) t.type = Txn.EXPENSE;
        t.category = category(category).id;
        if (t.source == Txn.SMS && !t.note.isEmpty()) learnMerchant(t.note, t.category);
    }

    /** تحويل لحسابك أو شحن محفظتك: لا يُحسب مصروفاً، ويُتذكّر المستفيد للمرات القادمة */
    public void markTransfer(Txn t) {
        t.review = false;
        t.type = Txn.TRANSFER;
        t.cash = false;
        if (t.source == Txn.SMS && !t.note.isEmpty()) merchantCats.put(merchantKey(t.note), Category.TRANSFER_MARK);
    }

    /** كانت سداداً لدين */
    public void resolveDebt(Txn t, Debt d) {
        t.review = false;
        payDebtWith(d, t.amount, t.date(), PAY_BANK_TXN, t);
    }

    /** كانت دفعة التزام */
    public void resolveCommitment(Txn t, Commitment c) {
        t.review = false;
        payCommitmentWith(c, cycle(t.date()), t.date(), PAY_BANK_TXN, t);
    }

    /** كانت إيداعاً في هدف (تحويل لحساب الادخار) */
    public void resolveGoal(Txn t, Goal g) {
        t.review = false;
        t.type = Txn.SAVING;
        t.source = Txn.GOAL;
        t.ref = g.id;
        t.category = Category.SAVING;
        t.note = g.name;
        t.cash = false;
    }

    /**
     * شراء بالتقسيط (تابي، تمارا…): هذه الدفعة الأولى، ويُنشأ التزام شهري للأقساط الباقية.
     *
     * @param remaining عدد الأقساط الباقية بعد هذه
     */
    public Commitment installment(Txn t, int remaining, String name) {
        t.review = false;
        Commitment c = new Commitment();
        c.id = nextId();
        c.name = name == null || name.trim().isEmpty() ? "تقسيط: " + (t.note.isEmpty() ? "مشتريات" : t.note) : name.trim();
        c.amount = t.amount;
        c.day = Math.min(28, t.date().getDayOfMonth());
        c.category = t.category == Category.OTHER || t.category == Category.CASH ? Category.SHOPPING : t.category;
        Cycle cy = cycle(t.date());
        c.start = cy.month;
        c.end = cy.month.plusMonths(Math.max(0, remaining));
        commitments.add(c);
        convert(t, Txn.COMMITMENT, c.id, c.category, c.name);
        return c;
    }

    /* ------------------------- طريقة الدفع (لمنع التكرار) ------------------------- */

    /** كيف دُفع الالتزام أو الدين */
    public static final int PAY_ACCOUNT = 0, PAY_BANK_TXN = 1, PAY_CASH = 2, PAY_NONE = 3;

    /** حركات بنك سُجّلت مصروفاً ولم تُربط بشيء، قريبة من تاريخ معيّن (الأحدث أولاً) */
    public List<Txn> unlinkedBank(LocalDate around, int days) {
        List<Txn> l = new ArrayList<>();
        for (Txn t : txns) {
            if (t.source != Txn.SMS || t.type != Txn.EXPENSE || t.ref != 0 || t.goal != 0 || t.cash) continue;
            if (t.category == Category.CASH) continue;
            if (Math.abs(java.time.temporal.ChronoUnit.DAYS.between(around, t.date())) > days) continue;
            l.add(t);
        }
        l.sort((a, b) -> Long.compare(b.time, a.time));
        return l;
    }

    /** يحوّل حركة بنك مسجلة إلى دفعة التزام أو دين (بدلاً من تسجيل الدفعة مرة ثانية) */
    private void convert(Txn bank, int source, long ref, long category, String note) {
        bank.source = source;
        bank.ref = ref;
        bank.category = category(category).id;
        bank.note = note;
    }

    /**
     * سداد دين بطريقة محددة.
     *
     * @param bank حركة البنك التي كانت السداد (مع PAY_BANK_TXN)
     * @return حركة السداد أو null
     */
    public Txn payDebtWith(Debt d, double amount, LocalDate date, int method, Txn bank) {
        boolean out = d.direction == Debt.I_OWE;
        if (method == PAY_BANK_TXN && bank != null && out) {
            d.paid += Math.min(bank.amount, d.rest());
            convert(bank, Txn.DEBT, d.id, Category.DEBTS, "سداد لـ " + d.person);
            return bank;
        }
        if (method == PAY_NONE) {
            payDebt(d, amount, date, false);
            return null;
        }
        if (method == PAY_CASH && out) {
            double a = Math.min(amount, d.rest());
            if (a <= 0) return null;
            d.paid += a;
            Txn t = new Txn(a, Txn.EXPENSE, Category.DEBTS, "سداد لـ " + d.person, Txn.millis(date));
            t.source = Txn.DEBT;
            t.ref = d.id;
            t.cash = true;
            return add(t);
        }
        payDebt(d, amount, date, true);
        return null;
    }

    /** دفعة الالتزام المسجلة في الدورة (أو null) */
    public Txn commitmentPayment(Commitment c, Cycle cy) {
        for (Txn t : txns) if (t.source == Txn.COMMITMENT && t.ref == c.id && cy.contains(t.date())) return t;
        return null;
    }

    /** يلغي دفعة الالتزام: إن كانت من رسالة بنك تعود مصروفاً عادياً، وإلا تُحذف */
    public void unpayCommitment(Commitment c, Cycle cy) {
        Txn t = commitmentPayment(c, cy);
        if (t == null) return;
        if (!t.smsKey.isEmpty() && !t.cash) {
            t.source = Txn.SMS;
            t.ref = 0;
        } else {
            removeTxn(t.id);
        }
    }

    /** يسجّل دفع الالتزام في الدورة بطريقة محددة، ويستبدل أي دفعة سابقة له فيها */
    public Txn payCommitmentWith(Commitment c, Cycle cy, LocalDate date, int method, Txn bank) {
        unpayCommitment(c, cy);
        if (method == PAY_BANK_TXN && bank != null) {
            convert(bank, Txn.COMMITMENT, c.id, c.category, c.name);
            fundYearly(c, bank.date());
            return bank;
        }
        if (method == PAY_ACCOUNT) {
            Txn sms = smsMatching(c.amount, date, LINK_DAYS, cy);
            if (sms != null) {
                convert(sms, Txn.COMMITMENT, c.id, c.category, c.name);
                fundYearly(c, sms.date());
                return sms;
            }
        }
        Txn t = payCommitment(c, date);
        t.cash = method == PAY_CASH;
        return t;
    }

    /** دفعات التزامات سُجّلت تلقائياً ثم تبيّن أنها دُفعت نقداً من الكاش */
    public int markCash(long[] ids) {
        int n = 0;
        for (long id : ids) {
            Txn t = txn(id);
            if (t != null && t.type == Txn.EXPENSE && t.smsKey.isEmpty() && !t.cash) {
                t.cash = true;
                n++;
            }
        }
        return n;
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

    /** نتيجة استقبال رسالة بنك */
    public static final class Capture {
        public static final int ADDED = 0, DUPLICATE = 1, LINKED = 2;
        public int status;
        /** الحركة المسجلة أو المرتبطة */
        public Txn txn;
        /** وصف الربط بالعربية (للإشعار) */
        public String linkedTo = "";

        Capture(int status, Txn txn, String linkedTo) {
            this.status = status;
            this.txn = txn;
            this.linkedTo = linkedTo;
        }
    }

    /** المدى بالأيام لربط رسالة البنك بالتزام بنفس المبلغ */
    static final int LINK_DAYS = 5;

    /** للتوافق مع الاستدعاءات القديمة: الحركة الجديدة أو null */
    public Txn addSms(SmsParser.Result r, String key, long time) {
        Capture c = capture(r, key, time);
        return c.status == Capture.ADDED ? c.txn : null;
    }

    /**
     * يستقبل رسالة بنك:
     * يتجاهلها إن سُجّلت من قبل (أو نفس المبلغ من إشعار البنك خلال 5 دقائق)،
     * ويربطها بإيداع هدف أو سداد دين أو التزام بنفس المبلغ بدلاً من خصمه مرتين،
     * وإلا يسجّلها مصروفاً بالفئة التي اختارها المستخدم لنفس التاجر سابقاً.
     */
    public Capture capture(SmsParser.Result r, String key, long time) {
        if (seenSms.contains(key)) return new Capture(Capture.DUPLICATE, null, "");
        for (Txn t : txns) {
            if (t.source == Txn.SMS && Math.abs(t.amount - r.amount) < 0.005 && Math.abs(t.time - time) < 5 * 60_000L) {
                markSeen(key);
                return new Capture(Capture.DUPLICATE, t, "");
            }
        }
        markSeen(key);
        LocalDate day = Txn.dateOf(time);
        if (r.balance >= 0 && time >= settings.bankBalanceAt) {
            settings.bankBalance = r.balance;
            settings.bankBalanceAt = time;
        }

        // إيداع في هدف أو سداد دين سُجّل في التطبيق بنفس المبلغ
        for (Txn t : txns) {
            boolean goal = t.source == Txn.GOAL && t.type == Txn.SAVING;
            boolean debt = t.source == Txn.DEBT && t.type == Txn.EXPENSE;
            if (!goal && !debt) continue;
            if (!t.smsKey.isEmpty() || Math.abs(t.amount - r.amount) > 0.005) continue;
            if (Math.abs(java.time.temporal.ChronoUnit.DAYS.between(t.date(), day)) > 3) continue;
            t.smsKey = key;
            return new Capture(Capture.LINKED, t, goal ? "إيداع في «" + t.note + "»" : t.note);
        }

        // التزام بنفس المبلغ يُستحق قريباً أو سُجّل قريباً
        java.util.LinkedHashSet<Cycle> cycles = new java.util.LinkedHashSet<>();
        cycles.add(cycle(day));
        cycles.add(cycle(day.minusDays(LINK_DAYS)));
        cycles.add(cycle(day.plusDays(LINK_DAYS)));
        for (Cycle c : cycles) {
            Budget b = budget(c);
            for (Budget.Due due : b.dues) {
                Commitment cm = due.commitment;
                if (Math.abs(cm.amount - r.amount) > 0.005) continue;
                if (Math.abs(java.time.temporal.ChronoUnit.DAYS.between(due.date, day)) > LINK_DAYS) continue;
                if (due.paid) {
                    for (Txn t : txns) {
                        if (t.source == Txn.COMMITMENT && t.ref == cm.id && c.contains(t.date()) && t.smsKey.isEmpty()) {
                            t.smsKey = key;
                            return new Capture(Capture.LINKED, t, "الالتزام «" + cm.name + "»");
                        }
                    }
                    continue;
                }
                Txn t = payCommitment(cm, c.contains(day) ? day : due.date);
                t.smsKey = key;
                return new Capture(Capture.LINKED, t, "الالتزام «" + cm.name + "»");
            }
        }

        Long learned = r.merchant.isEmpty() ? null : merchantCats.get(merchantKey(r.merchant));
        long cat = learned != null && category(learned).id == learned ? learned : r.category;
        String note = r.merchant.isEmpty() ? r.kind : r.merchant;
        Rule rule = r.merchant.isEmpty() ? null : ruleFor(r.merchant);
        if (rule != null) {
            cat = category(rule.category).id;
            if (!rule.rename.trim().isEmpty()) note = rule.rename.trim();
        }
        if (!r.fx.isEmpty()) note += " (" + r.fx + ")";
        Txn t = new Txn(r.amount, Txn.EXPENSE, cat, note, time);
        t.source = Txn.SMS;
        t.smsKey = key;
        // تحويل لحسابك أو شحن محفظة تعرفها سابقاً: لا يُسأل عنه مرة ثانية
        if (r.transfer && learned != null && learned == Category.TRANSFER_MARK) {
            t.type = Txn.TRANSFER;
            t.category = Category.OTHER;
        } else {
            t.review = needsReview(r);
        }
        return new Capture(Capture.ADDED, add(t), "");
    }

    /**
     * المستخدم أكّد أن رسالة البنك ليست الالتزام أو الإيداع الذي رُبطت به: تُسجَّل مصروفاً مستقلاً،
     * وتبقى بصمتها محفوظة حتى لا تتكرر.
     */
    public Txn unlinkSms(long linkedId, double amount, String note, long category, long time) {
        if (amount <= 0) return null;
        for (Txn t : txns) {
            if (t.id == linkedId) {
                if (t.smsKey.isEmpty()) return null; // سبق التراجع عن الربط
                t.smsKey = "";
            }
        }
        Long learned = note == null ? null : merchantCats.get(merchantKey(note));
        long cat = learned != null && category(learned).id == learned ? learned : category;
        Txn t = new Txn(amount, Txn.EXPENSE, category(cat).id, note == null ? "" : note, time);
        t.source = Txn.SMS;
        return add(t);
    }

    /** اسم التاجر بصيغة موحّدة لتذكّر فئته */
    public static String merchantKey(String merchant) {
        if (merchant == null) return "";
        String k = Money.westernDigits(merchant).toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[0-9*#.,،:;\\-_/]+", " ").replaceAll("\\s+", " ").trim();
        return k.length() > 40 ? k.substring(0, 40) : k;
    }

    /** يتذكر فئة التاجر عندما يغيّرها المستخدم */
    public void learnMerchant(String merchant, long category) {
        String k = merchantKey(merchant);
        if (k.length() < 2) return;
        merchantCats.put(k, category);
        if (merchantCats.size() > 400) merchantCats.remove(merchantCats.keySet().iterator().next());
    }

    /* ------------------------- الكاش ------------------------- */

    /** الكاش المتبقي معك = ما سُحب من الصراف − ما دُفع نقداً منه */
    public double cashBalance() {
        double s = 0;
        for (Txn t : txns) {
            if (t.type != Txn.EXPENSE) continue;
            if (t.cash) s -= t.amount;
            else if (t.category == Category.CASH) s += t.amount;
        }
        return Math.max(0, s);
    }

    /* ------------------------- خطة الادخار ------------------------- */

    /** سطر في خطة إيداع يوم الراتب */
    public static final class PlanLine {
        public final Goal goal;
        /** المخطط لهذه الدورة (الشهري + الأوفر تايم إن كان لهذا الهدف) */
        public final double planned;
        /** ما أُودع فعلاً في هذه الدورة */
        public final double done;
        public final double overtime;

        PlanLine(Goal goal, double planned, double done, double overtime) {
            this.goal = goal;
            this.planned = planned;
            this.done = done;
            this.overtime = overtime;
        }

        /** الباقي إيداعه */
        public double rest() {
            return Math.max(0, planned - done);
        }
    }

    /** الإيداع الشهري لهدف (هدف المصاريف السنوية يُحسب من الالتزامات السنوية) */
    public double monthlyOf(Goal g) {
        if (g.isYearlyFund()) return Math.ceil(yearlyTotal() / 12.0);
        return g.monthly;
    }

    public double depositedIn(Goal g, Cycle c) {
        double s = 0;
        for (Txn t : txns) {
            if (t.source == Txn.GOAL && t.ref == g.id && t.type == Txn.SAVING && c.contains(t.date())) s += t.amount;
        }
        return s;
    }

    /** خطة الإيداع لهذه الدورة: لكل هدف إيداعه الشهري، والأوفر تايم للهدف المختار */
    public List<PlanLine> plan(Cycle c) {
        List<PlanLine> l = new ArrayList<>();
        double ot = budget(c).overtime;
        for (Goal g : goals) {
            double m = monthlyOf(g);
            double o = settings.overtimeGoal == g.id ? ot : 0;
            if (m + o <= 0) continue;
            double planned = m + o;
            if (!g.isYearlyFund()) {
                // لا تتجاوز ما بقي للهدف قبل إيداعات هذه الدورة
                planned = Math.min(planned, Math.max(0, g.target - (savedIn(g) - depositedIn(g, c))));
            }
            if (planned <= 0.004) continue;
            l.add(new PlanLine(g, planned, depositedIn(g, c), Math.min(o, planned)));
        }
        return l;
    }

    public static double planRest(List<PlanLine> plan) {
        double s = 0;
        for (PlanLine p : plan) s += p.rest();
        return s;
    }

    /** يودع الباقي من خطة الدورة؛ يعيد المجموع */
    public double depositPlan(Cycle c, LocalDate date) {
        double total = 0;
        for (PlanLine p : plan(c)) {
            double r = Math.round(p.rest() * 100) / 100.0;
            if (r <= 0.004) continue;
            deposit(p.goal, r, date);
            total += r;
        }
        return total;
    }

    /* ------------------------- الالتزامات السنوية ------------------------- */

    public double yearlyTotal() {
        double s = 0;
        for (Commitment c : commitments) if (c.yearly && c.active) s += c.amount;
        return s;
    }

    /** هدف «المصاريف السنوية» الذي يُدّخر فيه للالتزامات السنوية */
    public Goal yearlyFund(boolean create) {
        for (Goal g : goals) if (g.isYearlyFund()) return g;
        if (!create) return null;
        Goal g = new Goal();
        g.id = nextId();
        g.name = "المصاريف السنوية";
        g.icon = "repeat";
        g.color = 7;
        g.system = Goal.SYSTEM_YEARLY;
        goals.add(g);
        return g;
    }

    /** يحدّث هدف المصاريف السنوية بعد تعديل الالتزامات */
    public void syncYearlyFund() {
        double total = yearlyTotal();
        Goal g = yearlyFund(total > 0);
        if (g != null) g.target = total;
    }

    /* ------------------------- الزكاة ------------------------- */

    /** نهاية الحول: سنة هجرية بعد بلوغ النصاب */
    public static LocalDate hawlEnd(LocalDate start) {
        return LocalDate.from(java.time.chrono.HijrahDate.from(start).plus(1, java.time.temporal.ChronoUnit.YEARS));
    }

    /**
     * يتابع الحول: يبدأ عند بلوغ المدخرات النصاب، ويُلغى إن نقصت عنه.
     *
     * @return true إذا حال الحول (تجب الزكاة)
     */
    public boolean zakatDue(LocalDate today) {
        double nisab = settings.nisab();
        if (nisab <= 0) return false;
        if (totalSaved() < nisab) {
            settings.zakatStart = null;
            return false;
        }
        if (settings.zakatStart == null) settings.zakatStart = today;
        return !today.isBefore(hawlEnd(settings.zakatStart));
    }

    public double zakatAmount() {
        return Math.round(totalSaved() * 2.5) / 100.0;
    }

    /** دفع الزكاة: يُسجَّل مصروفاً ويبدأ حول جديد */
    public Txn payZakat(double amount, LocalDate date) {
        Txn t = add(new Txn(amount, Txn.EXPENSE, Category.OTHER, "زكاة المال", Txn.millis(date)));
        settings.zakatStart = date;
        settings.zakatNotified = null;
        return t;
    }

    /* ------------------------- تسوية الرصيد ------------------------- */

    /**
     * يطابق التطبيق مع رصيد حساب الراتب الفعلي (بدون المدخرات): الفرق يُسجَّل حركة تسوية.
     *
     * @return الحركة أو null إن لم يوجد فرق
     */
    public Txn adjustTo(double bankBalance, LocalDate today) {
        Budget b = budget(cycle(today));
        double expected = b.remaining() + b.reserved;
        double diff = Math.round((expected - bankBalance) * 100) / 100.0;
        if (Math.abs(diff) < 1) return null;
        Txn t = diff > 0
                ? new Txn(diff, Txn.EXPENSE, Category.OTHER, "تسوية: مصاريف سابقة غير مسجلة", Txn.millis(java.time.LocalDateTime.now()))
                : new Txn(-diff, Txn.INCOME, Category.INCOME, "تسوية الرصيد", Txn.millis(java.time.LocalDateTime.now()));
        t.source = Txn.ADJUST;
        return add(t);
    }

    /* ------------------------- الاشتراكات المتكررة ------------------------- */

    /** اشتراك مقترح: نفس التاجر بنفس المبلغ تقريباً في دورتين أو أكثر من آخر 3 دورات */
    public static final class Subscription {
        public String name;
        public double amount;
        public long category;
        public int day;
        public int cycles;
    }

    public List<Subscription> subscriptions(LocalDate today) {
        Cycle cur = cycle(today);
        Cycle[] cs = {cur, cur.prev(settings.payday), cur.prev(settings.payday).prev(settings.payday)};
        Map<String, List<Txn>> by = new HashMap<>();
        for (Txn t : txns) {
            if (t.type != Txn.EXPENSE || t.cash || t.goal != 0 || t.note.isEmpty()) continue;
            if (t.source != Txn.SMS && t.source != Txn.MANUAL) continue;
            if (t.category == Category.CASH || t.category == Category.FUEL || t.category == Category.GROCERY) continue;
            boolean in = false;
            for (Cycle c : cs) in |= c.contains(t.date());
            if (!in) continue;
            by.computeIfAbsent(merchantKey(t.note), k -> new ArrayList<>()).add(t);
        }
        List<Subscription> out = new ArrayList<>();
        for (Map.Entry<String, List<Txn>> e : by.entrySet()) {
            if (e.getKey().length() < 2 || dismissedSubs.contains(e.getKey())) continue;
            List<Txn> l = e.getValue();
            l.sort((x, y) -> Long.compare(y.time, x.time));
            Txn last = l.get(0);
            int hits = 0;
            boolean frequent = false;
            for (Cycle c : cs) {
                int inCycle = 0;
                for (Txn t : l) if (c.contains(t.date())) inCycle++;
                frequent |= inCycle > 1; // الاشتراك يُدفع مرة في الدورة، أما المقهى المتكرر فليس اشتراكاً
                for (Txn t : l) {
                    if (c.contains(t.date()) && Math.abs(t.amount - last.amount) <= Math.max(1, last.amount * 0.02)) {
                        hits++;
                        break;
                    }
                }
            }
            if (hits < 2 || frequent) continue;
            boolean known = false;
            for (Commitment c : commitments) {
                if (merchantKey(c.name).equals(e.getKey()) || Math.abs(c.amount - last.amount) < 0.005) known = true;
            }
            if (known) continue;
            Subscription s = new Subscription();
            s.name = last.note;
            s.amount = last.amount;
            s.category = last.category;
            s.day = last.date().getDayOfMonth();
            s.cycles = hits;
            out.add(s);
        }
        out.sort((x, y) -> Double.compare(y.amount, x.amount));
        return out;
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
        JSONObject mc = new JSONObject();
        for (Map.Entry<String, Long> e : merchantCats.entrySet()) mc.put(e.getKey(), e.getValue());
        o.put("merchantCats", mc);
        a = new JSONArray();
        for (String s : dismissedSubs) a.put(s);
        o.put("dismissedSubs", a);
        JSONObject sd = new JSONObject();
        for (Map.Entry<YearMonth, LocalDate> e : salaryDates.entrySet()) sd.put(e.getKey().toString(), e.getValue().toString());
        o.put("salaryDates", sd);
        JSONObject sp = new JSONObject();
        for (Map.Entry<YearMonth, Double> e : salaryPaid.entrySet()) sp.put(e.getKey().toString(), e.getValue());
        o.put("salaryPaid", sp);
        a = new JSONArray();
        for (Favorite f : favorites) a.put(f.toJson());
        o.put("favorites", a);
        a = new JSONArray();
        for (Move m : moves) if (m.month != null) a.put(m.toJson());
        o.put("moves", a);
        a = new JSONArray();
        for (Rule r : rules) a.put(r.toJson());
        o.put("rules", a);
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
        JSONObject mc = o.optJSONObject("merchantCats");
        if (mc != null) {
            for (java.util.Iterator<String> it = mc.keys(); it.hasNext(); ) {
                String k = it.next();
                d.merchantCats.put(k, mc.optLong(k, Category.OTHER));
            }
        }
        a = o.optJSONArray("dismissedSubs");
        if (a != null) for (int i = 0; i < a.length(); i++) d.dismissedSubs.add(a.optString(i));
        JSONObject sd = o.optJSONObject("salaryDates");
        if (sd != null) {
            for (java.util.Iterator<String> it = sd.keys(); it.hasNext(); ) {
                String k = it.next();
                YearMonth m = Commitment.month(k);
                LocalDate v = Settings.date(sd.optString(k, ""));
                if (m != null && v != null) d.salaryDates.put(m, v);
            }
        }
        JSONObject sp = o.optJSONObject("salaryPaid");
        if (sp != null) {
            for (java.util.Iterator<String> it = sp.keys(); it.hasNext(); ) {
                String k = it.next();
                YearMonth m = Commitment.month(k);
                if (m != null) d.salaryPaid.put(m, sp.optDouble(k, 0));
            }
        }
        a = o.optJSONArray("favorites");
        if (a != null) for (int i = 0; i < a.length(); i++) d.favorites.add(Favorite.fromJson(a.getJSONObject(i)));
        a = o.optJSONArray("moves");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            Move m = Move.fromJson(a.getJSONObject(i));
            if (m.month != null && m.amount > 0) d.moves.add(m);
        }
        a = o.optJSONArray("rules");
        if (a != null) for (int i = 0; i < a.length(); i++) d.rules.add(Rule.fromJson(a.getJSONObject(i)));
        // فئة «سحب نقدي» أُضيفت لاحقاً
        boolean hasCash = false;
        for (Category c : d.categories) hasCash |= c.id == Category.CASH;
        if (!hasCash) {
            int at = d.categories.size();
            for (int i = 0; i < d.categories.size(); i++) if (d.categories.get(i).id == Category.OTHER) at = i;
            d.categories.add(at, Category.cash());
        }
        for (Txn t : d.txns) d.lastId = Math.max(d.lastId, t.id);
        return d;
    }
}
