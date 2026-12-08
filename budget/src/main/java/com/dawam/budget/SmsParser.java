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
        /** نوع العملية بالعربية: شراء، سحب نقدي، حوالة صادرة، سداد فاتورة */
        public String kind = "شراء";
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
            "(?:لدى|عند|في متجر|إلى|الى|المستفيد|Merchant|\\bat\\b|\\bfrom\\b(?=\\s*[A-Za-z]))\\s*[:：]?\\s*([^\\n;؛]+)",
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
            "عرض خاص", "خصم خاص", "تخفيضات", "كوبون", "offer", "promo", "تنبيه دخول", "تسجيل دخول"};

    /** @return العملية أو null إن لم تكن رسالة صرف */
    public static Result parse(String body) {
        if (body == null) return null;
        String text = Money.westernDigits(body).replace(' ', ' ');
        String low = text.toLowerCase(Locale.ROOT);
        for (String w : IGNORE) if (low.contains(w)) return null;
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
        if (amount <= 0) return null;

        Result r = new Result();
        r.amount = amount;
        r.kind = kind(low);
        r.merchant = merchant(noBalance);
        r.category = r.kind.equals("سداد فاتورة") ? Category.BILLS : guessCategory(r.merchant);
        if (r.category == Category.OTHER && r.merchant.isEmpty()) r.category = guessCategory(noBalance);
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

    /** يقترح فئة من اسم التاجر */
    public static long guessCategory(String merchant) {
        if (merchant == null || merchant.isEmpty()) return Category.OTHER;
        String low = merchant.toLowerCase(Locale.ROOT);
        for (Object[] row : MAP) {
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
     * بصمة الرسالة لمنع تسجيلها مرتين (من الاستقبال المباشر ومن استيراد صندوق الرسائل).
     * لا تتضمن الوقت لأن وقت الإرسال ووقت الاستلام قد يختلفان؛ رسائل البنوك تتضمن تاريخها ورصيدها فتبقى مميزة.
     */
    public static String key(String sender, String body) {
        String b = body == null ? "" : body.replaceAll("\\s+", " ").trim();
        String s = sender == null ? "" : sender.toLowerCase(Locale.ROOT);
        return Integer.toHexString(s.hashCode()) + "-" + Integer.toHexString(b.hashCode()) + "-" + b.length();
    }
}
