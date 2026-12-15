package com.dawam.budget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SmsParserTest {
    private static final double E = 0.001;

    private static SmsParser.Result ok(String sms, double amount, String merchant, long cat) {
        SmsParser.Result r = SmsParser.parse(sms);
        assertNotNull("لم تُقرأ: " + sms, r);
        assertEquals(sms, amount, r.amount, E);
        assertEquals(sms, merchant, r.merchant);
        assertEquals(sms, cat, r.category);
        return r;
    }

    @Test
    public void alRajhiPos() {
        ok("شراء عبر نقاط البيع\nبطاقة: 1234;مدى-أبل باي\nمبلغ: SAR 45.50\nلدى: STARBUCKS\nفي: 2026-12-05 10:22",
                45.5, "STARBUCKS", Category.FOOD);
    }

    @Test
    public void alRajhiOnlineWithBalance() {
        ok("شراء إنترنت\nبطاقة:1234;فيزا\nمن:4567\nمبلغ:SAR 1,120.00\nلدى:AMAZON SA\nالرصيد:SAR 5,300.25\n26/12/05 14:30",
                1120, "AMAZON SA", Category.SHOPPING);
    }

    @Test
    public void snbArabic() {
        ok("شراء\nمبلغ: 120.75 ر.س\nبطاقة مدى: ***1234\nلدى: محطة الدريس\nفي: 05/12/26 14:30\nرصيد: 2,300.00 ر.س",
                120.75, "محطة الدريس", Category.FUEL);
    }

    @Test
    public void stcPayWallet() {
        ok("تم خصم 25.00 ر.س من محفظتك لدى HungerStation في 05-12-2026", 25, "HungerStation", Category.FOOD);
    }

    @Test
    public void englishPurchase() {
        ok("Purchase of SAR 89.00 at JARIR BOOKSTORE with card ending 1234. Available balance SAR 4,000.00",
                89, "JARIR BOOKSTORE", Category.SHOPPING);
    }

    @Test
    public void arabicDigits() {
        ok("شراء\nمبلغ: ٣٥٫٥٠ ريال\nلدى: بنده", 35.5, "بنده", Category.GROCERY);
    }

    @Test
    public void atmWithdrawal() {
        SmsParser.Result r = ok("سحب صراف آلي\nمبلغ: SAR 500\nبطاقة: 1234\nالرصيد: SAR 1,000", 500, "", Category.CASH);
        assertEquals("سحب نقدي", r.kind);
    }

    @Test
    public void billPayment() {
        SmsParser.Result r = ok("سداد فاتورة\nالمفوتر: الكهرباء\nمبلغ: SAR 310.40", 310.4, "", Category.BILLS);
        assertEquals("سداد فاتورة", r.kind);
    }

    @Test
    public void outgoingTransfer() {
        SmsParser.Result r = ok("حوالة محلية صادرة\nمبلغ: SAR 1500\nإلى: محمد أحمد\nمن: 4567", 1500, "محمد أحمد",
                Category.OTHER);
        assertEquals("حوالة صادرة", r.kind);
    }

    @Test
    public void ignoresNonSpending() {
        assertNull(SmsParser.parse("رمز التحقق: 4821 لعملية شراء بمبلغ SAR 200 لدى NOON"));
        assertNull(SmsParser.parse("عملية شراء مرفوضة\nمبلغ: SAR 200\nلدى: NOON\nالسبب: رصيد غير كاف"));
        assertNull(SmsParser.parse("حوالة واردة\nمبلغ: SAR 2000\nمن: سالم"));
        assertNull(SmsParser.parse("إيداع راتب\nمبلغ: SAR 9,000"));
        assertNull(SmsParser.parse("استرداد مبلغ SAR 45 من AMAZON"));
        assertNull(SmsParser.parse("Your OTP for purchase of SAR 50 is 1234"));
        assertNull(SmsParser.parse("مرحباً، تم تحديث بياناتك بنجاح"));
        assertNull(SmsParser.parse("شراء\nلدى: NOON")); // بلا مبلغ
    }

    @Test
    public void categoryGuess() {
        assertEquals(Category.BILLS, SmsParser.guessCategory("STC"));
        assertEquals(Category.OTHER, SmsParser.guessCategory("STCKZ"));
        assertEquals(Category.FOOD, SmsParser.guessCategory("ALBAIK RIYADH"));
        assertEquals(Category.HEALTH, SmsParser.guessCategory("Nahdi Pharmacy 123"));
        assertEquals(Category.GROCERY, SmsParser.guessCategory("TAMIMI MARKETS"));
        assertEquals(Category.FUEL, SmsParser.guessCategory("SASCO 45"));
        assertEquals(Category.OTHER, SmsParser.guessCategory("معرض السيارات"));
    }

    @Test
    public void alRajhiMerchantAfterLam() {
        SmsParser.Result r = ok("شراء PoS\nبـSR 50\nمن بطاقة 1234\nلـSASCO Station\nفي 26/12/8 17:47", 50,
                "SASCO Station", Category.FUEL);
        assertNotNull(r);
    }

    @Test
    public void explainsWhyTextWasNotRecorded() {
        assertEquals(SmsParser.OK, SmsParser.explain("شراء\nمبلغ: SAR 45\nلدى: X"));
        assertEquals(SmsParser.IGNORED, SmsParser.explain("رمز التحقق 1234 لعملية بمبلغ 50 SAR"));
        assertEquals(SmsParser.IGNORED, SmsParser.explain("تم إيداع راتب\nمبلغ: SAR 10,000"));
        assertEquals(SmsParser.NOT_DEBIT, SmsParser.explain("عملية على بطاقتك بقيمة SAR 75"));
        // تحويل بين حساباتك ليس مصروفاً
        assertNull(SmsParser.parse("حوالة داخلية بين حساباتك\nمبلغ: SAR 2,250"));
        // صيغة مجهولة فيها مبلغ: تُعرض على المستخدم بدلاً من تجاهلها بصمت
        assertTrue(SmsParser.looksFinancial("عملية جديدة على بطاقتك SAR 75.00"));
        assertFalse(SmsParser.looksFinancial("مرحبا، كيف حالك؟"));
    }

    @Test
    public void salaryAndRefundTexts() {
        assertEquals(10000, SmsParser.salary("إيداع راتب\nمبلغ: SR 10,000\nإلى: 1234\nالرصيد: SR 10,172"), E);
        assertEquals(9850.5, SmsParser.salary("Salary deposit SAR 9,850.50 credited to your account"), E);
        assertEquals(0, SmsParser.salary("شراء PoS\nبـSR 50\nلـراتب كافيه"), E);
        SmsParser.Result r = SmsParser.refund("استرداد مبلغ\nبـSR 120\nمن AMAZON SA\nلدى: AMAZON SA");
        assertNotNull(r);
        assertEquals(120, r.amount, E);
        assertEquals("AMAZON SA", r.merchant);
        assertNull(SmsParser.refund("رمز التحقق 5521 لاسترداد كلمة المرور"));
        // الاسترداد والراتب لا يُقرآن كمصروف
        assertNull(SmsParser.parse("استرداد عملية شراء\nمبلغ: SAR 120\nلدى: AMAZON SA"));
    }

    @Test
    public void localRestaurantAndGroceryNames() {
        String[][] cases = {
                {"SHAWARMER", "2"}, {"HAMBURGINI", "2"}, {"AL TAZAJ", "2"}, {"MATAAM AL ROMANSIAH", "2"},
                {"AL ROMANSIAH REST", "2"}, {"MANDI HOUSE", "2"}, {"BROAST HOUSE", "2"}, {"CORNER ROASTERY", "2"},
                {"BAQALAT AL AMAL", "1"}, {"MINI MARKET", "1"}, {"SUPER MARKET AL", "1"}, {"MARKET 24", "1"},
                {"AL SADHAN", "1"}, {"بقالة النخيل", "1"}, {"SASCO Dirab 18", "3"},
                // اسم المتجر المعروف يسبق الكلمات العامة
                {"AMAZON MARKETPLACE", "8"}, {"STC PAY", "4"}};
        for (String[] c : cases) {
            SmsParser.Result r = SmsParser.parse("شراء PoS\nبـSR 25\nلـ" + c[0] + "\nمدى *1234");
            assertEquals(c[0], Long.parseLong(c[1]), r.category);
        }
    }
}
