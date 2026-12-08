package com.dawam.budget;

import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;

import java.time.YearMonth;

/** قراءة الأوفر تايم الشهري من تطبيق «سجل الدوام» عبر مزوّد محمي بنفس مفتاح التوقيع */
public final class Overtime {
    public static final String DAWAM_PACKAGE = "com.dawam.tracker";
    public static final String PERMISSION = "com.dawam.tracker.permission.READ_OVERTIME";
    static final Uri URI = Uri.parse("content://com.dawam.tracker.overtime/months");

    public static final int LINKED = 0, NOT_INSTALLED = 1, NO_ACCESS = 2;

    private Overtime() {
    }

    public static boolean installed(Context c) {
        try {
            c.getPackageManager().getPackageInfo(DAWAM_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** يحدّث قيم الأوفر تايم المحفوظة ويعيد حالة الربط */
    public static int refresh(Context c) {
        if (!installed(c)) return NOT_INSTALLED;
        if (c.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) return NO_ACCESS;
        Data d = Store.get(c);
        boolean changed = false;
        try (Cursor cur = c.getContentResolver().query(URI, null, null, null, null)) {
            if (cur == null) return NO_ACCESS;
            int iMonth = cur.getColumnIndex("month");
            int iPay = cur.getColumnIndex("overtime_pay");
            while (cur.moveToNext()) {
                YearMonth m = Commitment.month(cur.getString(iMonth));
                if (m == null) continue;
                double pay = Math.round(cur.getDouble(iPay) * 100) / 100.0;
                Double old = d.overtimeCache.put(m, pay);
                if (old == null || Math.abs(old - pay) > 0.004) changed = true;
            }
        } catch (RuntimeException e) {
            return NO_ACCESS;
        }
        if (changed) Store.save(c);
        return LINKED;
    }

    public static String statusText(int status) {
        switch (status) {
            case LINKED: return "مرتبط بتطبيق «سجل الدوام»";
            case NOT_INSTALLED: return "تطبيق «سجل الدوام» غير مثبت — أدخل الأوفر تايم يدوياً";
            default: return "تعذّر القراءة من «سجل الدوام» — حدّثه لآخر إصدار";
        }
    }
}
