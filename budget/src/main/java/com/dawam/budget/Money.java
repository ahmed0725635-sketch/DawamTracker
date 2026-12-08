package com.dawam.budget;

import java.util.Locale;

/** تنسيق المبالغ وقراءتها (يقبل الأرقام العربية والفاصلة العشرية العربية) */
public final class Money {
    private Money() {
    }

    /** 1250 → «1,250» و 45.5 → «45.50» */
    public static String fmt(double v) {
        double r = Math.round(v * 100) / 100.0;
        if (r == Math.rint(r)) return String.format(Locale.US, "%,.0f", r);
        return String.format(Locale.US, "%,.2f", r);
    }

    /** المبلغ مع العملة */
    public static String sar(double v) {
        return fmt(v) + " ريال";
    }

    /** يحوّل الأرقام العربية والفارسية إلى 0-9 ويزيل فواصل الآلاف العربية */
    public static String westernDigits(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) {
            if (ch >= '٠' && ch <= '٩') b.append((char) ('0' + ch - '٠'));
            else if (ch >= '۰' && ch <= '۹') b.append((char) ('0' + ch - '۰'));
            else if (ch == '٫') b.append('.');
            else if (ch != '٬') b.append(ch);
        }
        return b.toString();
    }

    /**
     * يقرأ مبلغاً مكتوباً: «1,250.50» أو «1250,5» أو «١٬٢٥٠٫٥».
     * الفاصلة تُعدّ فاصلة آلاف إلا إذا جاء بعدها رقم أو رقمان فقط في آخر النص.
     */
    public static double parse(String text, double fallback) {
        String s = westernDigits(text).trim().replace(" ", "");
        if (s.isEmpty()) return fallback;
        if (s.contains(",")) {
            int last = s.lastIndexOf(',');
            int after = s.length() - last - 1;
            boolean decimal = !s.contains(".") && s.indexOf(',') == last && (after == 1 || after == 2);
            s = decimal ? s.replace(',', '.') : s.replace(",", "");
        }
        try {
            double v = Double.parseDouble(s);
            return Double.isNaN(v) || Double.isInfinite(v) ? fallback : v;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
