package com.dawam.budget;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * يقرأ رسائل البنوك والمحافظ (الراجحي، الأهلي، الإنماء، الرياض، البلاد، STC Pay وغيرها)
 * ويستخرج عمليات الصرف: المبلغ والتاجر والفئة المقترحة.
 * يتجاهل: رموز التحقق، العمليات المرفوضة، الحوالات الواردة، الإيداع والاسترداد.
 */
public final class SmsParser {

    public static final class Result {
        public double amount;
        public String merchant = "";
        public long category = Category.OTHER;
        /** نوع العملية بالعربية: شراء، سحب نقدي، حوالة صادرة، سداد فاتورة، شحن محفظة */
        public String kind = "شراء";
        /** المبلغ الأصلي بعملة أجنبية (مثل «USD 20»)، والمبلغ بالريال تقديري */
        public String fx = "";
        /** حوالة أو شحن محفظة: قد يكون تحويلاً لحسابك أو سداداً */
        public boolean transfer;
        /** شراء بالتقسيط (تابي، تمارا…) */
        public boolean bnpl;
        /** رصيد الحساب بعد العملية إن ذُكر في الرسالة، وإلا -1 */
        public double balance = -1;
    }

    /** أسعار تقريبية للتحويل إلى الريال (البنك يضيف رسوماً، فتُراجع العملية) */
    private static final Object[][] FX = {
            {"USD", 3.75, "دولار"}, {"EUR", 4.05, "يورو"}, {"GBP", 4.75, "جنيه استرليني"}, {"AED", 1.02, "درهم"},
            {"KWD", 12.2, "دينار كويتي"}, {"BHD", 9.95, "دينار بحريني"}, {"QAR", 1.03, "ريال قطري"},
            {"OMR", 9.74, "ريال عماني"}, {"JOD", 5.29, "دينار أردني"}, {"EGP", 0.077, "جنيه مصري"},
            {"TRY", 0.11, "ليرة"}};

    private static final String FXCODE = "(USD|EUR|GBP|AED|KWD|BHD|QAR|OMR|JOD|EGP|TRY|\\$|دولار|يورو|درهم)";
    private static final Pattern FX_BEFORE = Pattern.compile(FXCODE + "\\s*[:：]?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FX_AFTER = Pattern.compile("([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*" + FXCODE,
            Pattern.CASE_INSENSITIVE);
    private static final Pattern BALANCE = Pattern.compile(
            "(?:الرصيد المتاح|الرصيد|رصيد|Balance|Bal|Avl)[^0-9\\n]{0,20}?([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
            Pattern.CASE_INSENSITIVE);
    private static final String[] BNPL = {"tabby", "tamara", "تابي", "تمارا", "mispay", "مس باي", "tamam", "تمام"};
    private static final String[] TOPUP = {"شحن", "top up", "top-up", "topup", "stc pay", "urpay", "محفظة", "wallet"};

    /** رصيد الحساب المذكور في الرسالة، أو -1 */
    public static double balance(String body) {
        if (body == null) return -1;
        Matcher m = BALANCE.matcher(Money.westernDigits(body).replace('\u00a0', ' '));
        if (!m.find()) return -1;
        double v = Money.parse(m.group(1), -1);
        return v >= 0 ? v : -1;
    }

    /** {المبلغ بالريال تقديراً، النص الأصلي} لمبلغ بعملة أجنبية، أو null */
    static Object[] foreign(String text) {
        for (Pattern p : new Pattern[]{FX_BEFORE, FX_AFTER}) {
            Matcher m = p.matcher(text);
            if (!m.find()) continue;
            boolean before = p == FX_BEFORE;
            String code = (before ? m.group(1) : m.group(2)).toUpperCase(Locale.ROOT);
            double v = Money.parse(before ? m.group(2) : m.group(1), -1);
            if (v <= 0) continue;
            for (Object[] f : FX) {
                boolean match = code.equals(f[0]) || code.equals(f[2]) || (code.equals("$") && f[0].equals("USD"))
                        || (code.equals("دولار") && f[0].equals("USD")) || (code.equals("يورو") && f[0].equals("EUR"))
                        || (code.equals("درهم") && f[0].equals("AED"));
                if (match) return new Object[]{Math.round(v * (double) f[1] * 100) / 100.0, f[0] + " " + Money.fmt(v)};
            }
        }
        return null;
    }

    private SmsParser() {
    }

    private static final String NUM = "([0-9][0-9,]*(?:\\.[0-9]{1,2})?)";
    private static final String CUR = "(?:SAR|SR|ر\\.?\\s?س\\.?|ريال)";

    private static final Pattern AMOUNT_LABEL = Pattern.compile(
            "(?:مبلغ|المبلغ|بمبلغ|Amount|Amt)\\s*[:：]?\\s*(?:" + CUR + ")?\\s*" + NUM, Pattern.CASE_INSENSITIVE);
    private static final Pattern CUR_BEFORE = Pattern.compile(CUR + "\\s*[:：]?\\s*" + NUM, Pattern.CASE_INSENSITIVE);
    private static final Pattern CUR_AFTER = Pattern.compile(NUM + "\\s*" + CUR, Pattern.CASE_INSENSITIVE);

    private static final Pattern MERCHANT = Pattern.compile(
            "(?:لدى|عند|في متجر|إلى|الى|المستفيد|لـ|Merchant|\\bat\\b|\\bfrom\\b(?=\\s*[A-Za-z]))\\s*[:：]?\\s*([^\\n;؛]+)",
            Pattern.CASE_INSENSITIVE);

    /** كلمات تدل على خصم من الحساب */
    private static final String[] DEBIT = {"شراء", "مشتريات", "سحب", "خصم", "مدفوعات", "دفع", "سداد", "حوالة صادرة",
            "تحويل صادر", "حوالة محلية صادرة", "حوالة دولية", "pos", "purchase", "withdrawal", "debit", "paid",
            "payment", "spent", "apple pay", "mada", "مدى", "أبل باي", "ابل باي"};

    /** كلمات تعني أن الرسالة ليست صرفاً */
    private static final String[] IGNORE = {"رمز التحقق", "رمز التفعيل", "كلمة المرور", "otp", "verification code",
            "مرفوض", "مرفوضة", "رفض", "لم تتم", "فشل", "declined", "rejected", "failed", "insufficient",
            "حوالة واردة", "تحويل وارد", "إيداع", "ايداع", "استرداد", "مسترد", "عكس", "refund", "reversal",
            "deposit", "credited", "received", "راتب", "salary", "تم إضافة", "تمت إضافة",
            "عرض خاص", "خصم خاص", "تخفيضات", "كوبون", "offer", "promo", "تنبيه دخول", "تسجيل دخول",
            "بين حساباتك", "حساباتك الخاصة", "between your accounts", "own accounts"};

    /** نتيجة فحص النص: قُرئ، أو ليس صرفاً (رمز تحقق، إيداع…)، أو لا كلمة صرف، أو لا مبلغ */
    public static final int OK = 0, IGNORED = 1, NOT_DEBIT = 2, NO_AMOUNT = 3;

    /** @return العملية أو null إن لم تكن رسالة صرف */
    public static Result parse(String body) {
        return analyze(body, new int[1]);
    }

    /** لماذا لم يُقرأ النص؟ (OK إن قُرئ) */
    public static int explain(String body) {
        int[] st = new int[1];
        analyze(body, st);
        return st[0];
    }

    /**
     * هل يستحق النص تنبيه المستخدم بأنه لم يُقرأ؟ نعم إذا بدا كعملية مالية (فيه كلمة صرف، أو مبلغ)
     * ولم يكن رمز تحقق أو إيداعاً أو عرضاً.
     */
    public static boolean looksFinancial(String body) {
        int s = explain(body);
        return s == NO_AMOUNT || (s == NOT_DEBIT && looseAmount(body) > 0);
    }

    private static final String[] SECURITY = {"رمز التحقق", "رمز التفعيل", "كلمة المرور", "otp", "verification code",
            "مرفوض", "مرفوضة", "لم تتم", "فشل", "declined", "rejected", "failed"};
    private static final String[] SALARY = {"راتب", "رواتب", "salary", "payroll"};
    private static final String[] CREDIT = {"إيداع", "ايداع", "حوالة واردة", "تحويل وارد", "deposit", "credited",
            "received", "إضافة", "اضافة"};
    private static final String[] REFUND = {"استرداد", "مسترد", "مستردة", "استرجاع", "عكس", "refund", "reversal",
            "reversed"};

    private static boolean has(String low, String[] words) {
        for (String w : words) if (low.contains(w)) return true;
        return false;
    }

    /** مبلغ الراتب إن كانت رسالة إيداع راتب، وإلا 0 */
    public static double salary(String body) {
        if (body == null) return 0;
        String text = Money.westernDigits(body).replace('\u00a0', ' ');
        String low = text.toLowerCase(Locale.ROOT);
        if (has(low, SECURITY) || !has(low, SALARY)) return 0;
        if (!has(low, CREDIT) && !low.contains("نزل") && !low.contains("صرف")) return 0;
        return amount(stripBalance(text));
    }

    /** مبلغ مسترد من متجر (استرداد أو عكس عملية)، أو null */
    public static Result refund(String body) {
        if (body == null) return null;
        String text = Money.westernDigits(body).replace('\u00a0', ' ');
        String low = text.toLowerCase(Locale.ROOT);
        if (has(low, SECURITY) || !has(low, REFUND)) return null;
        String noBalance = stripBalance(text);
        double amount = amount(noBalance);
        if (amount <= 0) return null;
        Result r = new Result();
        r.amount = amount;
        r.kind = "استرداد";
        r.merchant = merchant(noBalance);
        r.category = guessCategory(r.merchant.isEmpty() ? noBalance : r.merchant);
        return r;
    }

    /** أول مبلغ في النص بلا شروط (لتعبئة المبلغ عند عدم التعرف على نوع العملية) */
    public static double looseAmount(String body) {
        if (body == null) return 0;
        return amount(stripBalance(Money.westernDigits(body).replace('\u00a0', ' ')));
    }

    private static Result analyze(String body, int[] status) {
        status[0] = NOT_DEBIT;
        if (body == null) return null;
        String text = Money.westernDigits(body).replace('\u00a0', ' ');
        String low = text.toLowerCase(Locale.ROOT);
        for (String w : IGNORE) {
            if (low.contains(w)) {
                status[0] = IGNORED;
                return null;
            }
        }
        boolean debit = false;
        for (String w : DEBIT) {
            if (low.contains(w)) {
                debit = true;
                break;
            }
        }
        if (!debit) return null;

        String noBalance = stripBalance(text);
        double amount = amount(noBalance);
        String fx = "";
        if (amount <= 0) {
            Object[] f = foreign(noBalance);
            if (f != null) {
                amount = (double) f[0];
                fx = (String) f[1];
            }
        }
        if (amount <= 0) {
            status[0] = NO_AMOUNT;
            return null;
        }

        Result r = new Result();
        r.amount = amount;
        r.fx = fx;
        r.balance = balance(text);
        r.kind = kind(low);
        r.transfer = r.kind.equals("حوالة صادرة") || r.kind.equals("شحن محفظة");
        r.bnpl = has(low, BNPL);
        r.merchant = merchant(noBalance);
        if (r.kind.equals("سحب نقدي")) r.category = Category.CASH;
        else if (r.kind.equals("سداد فاتورة")) r.category = Category.BILLS;
        else r.category = guessCategory(r.merchant);
        if (r.category == Category.OTHER && r.merchant.isEmpty()) r.category = guessCategory(noBalance);
        status[0] = OK;
        return r;
    }

    /** يحذف أسطر الرصيد والحد المتاح حتى لا يُقرأ الرصيد كمبلغ العملية */
    static String stripBalance(String text) {
        StringBuilder b = new StringBuilder();
        for (String line : text.split("\\n")) {
            String cut = line.replaceAll("(?i)(الرصيد|رصيد|المتاح|الحد المتاح|المتبقي|balance|bal\\b|available|avl).*$", "");
            if (!cut.trim().isEmpty()) b.append(cut).append('\n');
        }
        return b.toString();
    }

    static double amount(String text) {
        for (Pattern p : new Pattern[]{AMOUNT_LABEL, CUR_BEFORE, CUR_AFTER}) {
            Matcher m = p.matcher(text);
            while (m.find()) {
                double v = Money.parse(m.group(1), -1);
                if (v > 0) return v;
            }
        }
        return 0;
    }

    static String kind(String low) {
        if (low.contains("سحب") || low.contains("withdrawal") || low.contains("atm")) return "سحب نقدي";
        if (low.contains("حوالة") || low.contains("تحويل") || low.contains("transfer")) return "حوالة صادرة";
        if (has(low, TOPUP) && (low.contains("شحن") || low.contains("top"))) return "شحن محفظة";
        if (low.contains("سداد") || low.contains("فاتورة") || low.contains("bill")) return "سداد فاتورة";
        return "شراء";
    }

    static String merchant(String text) {
        Matcher m = MERCHANT.matcher(text);
        while (m.find()) {
            String s = m.group(1).trim();
            // قطع ما بعد اسم التاجر (التاريخ أو البطاقة أو المدينة)
            s = s.replaceAll("(?i)\\s+(في|on|بتاريخ|يوم|بطاقة|card|with|via|using|عبر|ب?مبلغ|amount)(?=\\s|:|$).*$", "");
            s = s.replaceAll("[0-9]{1,2}[:/.-][0-9]{1,2}.*$", "");
            s = s.replaceAll("[\\s.,،:-]+$", "").trim();
            if (s.length() >= 2 && !s.matches("[*xX0-9 ]+")) return s.length() > 40 ? s.substring(0, 40) : s;
        }
        return "";
    }

    private static final Object[][] MAP = {
            {Category.FUEL, "aldrees", "الدريس", "petromin", "بترومين", "sasco", "ساسكو", "naft", "نفط", "محطة",
                    "fuel", "petrol", "gas station", "adnoc", "awael", "اوائل", "المحروقات", "بنزين", "وقود"},
            {Category.FOOD, "starbucks", "ستاربكس", "cafe", "café", "coffee", "كوفي", "مقهى", "قهوة", "كافيه",
                    "hungerstation", "هنقرستيشن", "jahez", "جاهز", "mrsool", "مرسول", "toyou", "تويو", "keeta", "كيتا",
                    "kudu", "كودو", "albaik", "al baik", "البيك", "mcdonald", "ماكدونالدز", "kfc", "herfy", "هرفي",
                    "shawarma", "شاورما", "restaurant", "مطعم", "مطاعم", "pizza", "بيتزا", "burger", "برجر",
                    "dunkin", "دانكن", "barns", "بارنز", "half million", "dr.cafe", "دكتور كيف", "tim hortons",
                    "subway", "صب واي", "bakery", "مخبز", "حلويات", "sweets", "baskin"},
            {Category.GROCERY, "panda", "بنده", "danube", "الدانوب", "othaim", "العثيم", "tamimi", "التميمي",
                    "carrefour", "كارفور", "lulu", "لولو", "nesto", "نستو", "farm superstore", "المزرعة", "bindawood",
                    "بن داود", "supermarket", "سوبر ماركت", "سوبرماركت", "hyper", "هايبر", "بقالة", "grocery",
                    "nana", "نعناع", "تموينات", "خضار", "ملحمة", "دواجن"},
            {Category.BILLS, "stc", "mobily", "موبايلي", "zain", "زين", "الكهرباء", "electricity", "saudi electric",
                    "المياه", "water", "nwc", "sadad", "سداد", "salam mobile", "virgin", "lebara", "ليبارا",
                    "netflix", "shahid", "شاهد", "spotify", "anghami", "أنغامي", "icloud", "google", "osn"},
            {Category.CAR, "ورشة", "قطع غيار", "مغسلة", "car wash", "tire", "tyre", "كفرات", "اطارات", "إطارات",
                    "najm", "نجم", "auto", "motors", "تأمين مركبات", "parking", "مواقف", "صيانة سيارات"},
            {Category.HEALTH, "pharmacy", "صيدلية", "صيدليات", "nahdi", "النهدي", "dawaa", "الدواء", "hospital",
                    "مستشفى", "clinic", "عيادة", "عيادات", "medical", "طبي", "مختبر", "lab", "dental", "أسنان", "بصريات",
                    "optic"},
            {Category.SHOPPING, "amazon", "امازون", "أمازون", "noon", "نون", "shein", "شي ان", "jarir", "جرير",
                    "extra", "اكسترا", "ikea", "ايكيا", "centrepoint", "سنتربوينت", "zara", "زارا", "h&m", "namshi",
                    "نمشي", "mall", "مول", "aliexpress", "apple.com", "temu", "تيمو", "ounass", "max fashion",
                    "nike", "adidas", "بلو", "saco", "ساكو", "home centre", "عطور", "perfume", "abdul samad", "عبدالصمد"},
            {Category.HOME, "ejar", "ايجار", "إيجار", "rent", "عقار", "اثاث", "أثاث", "furniture"},
            {Category.FAMILY, "مدارس", "مدرسة", "school", "حضانة", "nursery", "toys", "ألعاب", "العاب", "toys r us"},
    };

    /**
     * كلمات عامة (مطعم، سوق، بقالة…) كما تكتبها رسائل مدى: تُفحص بعد أسماء المتاجر المعروفة،
     * حتى لا يصبح «AMAZON MARKETPLACE» تموينات مثلاً.
     */
    private static final Object[][] GENERIC = {
            {Category.FOOD,
                    "rest", "resta", "restaur", "rstrnt", "mataam", "matam", "mat3am", "مأكولات", "food", "foods",
                    "kitchen", "مطبخ", "grill", "مشويات", "شواية", "mandi", "مندي", "مضغوط", "حنيذ", "بخاري", "kabsa",
                    "كبسة", "broast", "بروست", "falafel", "فلافل", "فول", "shawarm", "شاورم", "burg", "hamburg",
                    "هامبرغ", "tazaj", "الطازج", "romansiah", "الرومانسية", "hardee", "هارديز", "domino", "papa john",
                    "little caesar", "maestro", "pizza hut", "popeyes", "texas", "nando", "steak", "sushi", "noodle",
                    "shake shack", "five guys", "wingstop", "applebee", "chili", "ihop", "roaster", "roastery",
                    "محمصة", "kahwa", "kahwah", "overdose", "tea", "شاي", "juice", "عصير", "عصائر", "ice cream",
                    "آيس كريم", "ايس كريم", "donut", "kunafa", "كنافة", "فطائر", "fatayer", "معجنات", "pastry",
                    "sandwich", "ساندوتش", "سندوتش", "بوفية", "بوفيه", "buffet", "كافتيريا", "cafeteria", "dessert"},
            {Category.GROCERY,
                    "market", "markets", "mart", "marche", "baqala", "baqalat", "baqalah", "bakala", "baqqala",
                    "بقالات", "tamween", "tamwinat", "tamweenat", "tmwinat", "aswaq", "اسواق", "أسواق", "super market",
                    "mini market", "minimarket", "hypermarket", "sadhan", "السدحان", "al raya", "الراية", "farm",
                    "manuel", "مانويل", "spar", "سبار", "خضار وفواكه", "فواكه", "تمور", "dates", "fruit", "fish",
                    "سمك", "أسماك", "اسماك", "لحوم", "meat", "butcher", "مخابز", "ماركت", "مركز تموين", "grocer"},
    };

    /** يقترح فئة من اسم التاجر */
    public static long guessCategory(String merchant) {
        if (merchant == null || merchant.isEmpty()) return Category.OTHER;
        String low = merchant.toLowerCase(Locale.ROOT);
        long c = match(low, MAP);
        return c != Category.OTHER ? c : match(low, GENERIC);
    }

    private static long match(String low, Object[][] map) {
        for (Object[] row : map) {
            for (int i = 1; i < row.length; i++) {
                String k = (String) row[i];
                // الكلمات الإنجليزية القصيرة يجب أن تطابق كلمة كاملة (مثل stc وليس "stck")
                if (k.length() <= 4 && k.matches("[a-z.&]+")) {
                    if (Pattern.compile("(^|[^a-z])" + Pattern.quote(k) + "([^a-z]|$)").matcher(low).find())
                        return (Long) row[0];
                } else if (low.contains(k)) {
                    return (Long) row[0];
                }
            }
        }
        return Category.OTHER;
    }

    /**
     * بصمة الرسالة لمنع تسجيلها مرتين (قد تصل نفس الرسالة من الإشعار ومن الرسائل).
     * لا تتضمن الوقت ولا المرسل؛ رسائل البنوك تتضمن تاريخها ورصيدها فتبقى مميزة.
     */
    public static String key(String body) {
        String b = body == null ? "" : Money.westernDigits(body).replaceAll("\\s+", " ").trim();
        return Integer.toHexString(b.hashCode()) + "-" + b.length();
    }
}
