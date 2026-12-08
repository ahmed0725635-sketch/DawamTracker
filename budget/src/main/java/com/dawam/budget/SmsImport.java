package com.dawam.budget;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.Telephony;

import java.util.Locale;

/** استيراد رسائل البنوك من صندوق الوارد (للدورة الحالية) */
final class SmsImport {
    private SmsImport() {
    }

    /** أسماء مرسلي البنوك والمحافظ الشائعة في السعودية */
    private static final String[] BANKS = {"rajhi", "alrajhi", "snb", "alahli", "ncb", "riyad", "inma", "alinma",
            "albilad", "bilad", "sabb", "alawwal", "anb", "arabnational", "bsf", "fransi", "aljazira", "jazira",
            "saib", "gib", "stcpay", "stc pay", "stcbank", "urpay", "barq", "d360", "tiqmo", "mada", "meem",
            "alrajhibank", "emiratesnbd", "rasan", "halalah", "hala", "wio", "bank", "بنك", "مصرف"};

    /**
     * هل المرسل بنك؟ (أسماء المرسلين الأبجدية تأتي من الجهات؛ الأرقام العادية تُستبعد)
     */
    static boolean isBank(String sender) {
        if (sender == null) return false;
        String s = sender.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
        for (String b : BANKS) if (s.contains(b.replace(" ", ""))) return true;
        // أسماء مرسلين غير رقمية أخرى تُقبل إذا كانت الرسالة رسالة صرف واضحة
        return !s.matches("[+0-9 ]+");
    }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    /** @return عدد العمليات الجديدة المسجلة */
    static int importCycle(Context c) {
        if (!allowed(c)) return -1;
        Data d = Store.get(c);
        Cycle cy = d.cycle(java.time.LocalDate.now());
        long from = Txn.millis(cy.start.atStartOfDay());
        int n = 0;
        String[] proj = {Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE};
        try (Cursor cur = c.getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI, proj,
                Telephony.Sms.DATE + ">=?", new String[]{String.valueOf(from)}, Telephony.Sms.DATE + " ASC")) {
            if (cur == null) return 0;
            while (cur.moveToNext()) {
                String sender = cur.getString(0);
                String body = cur.getString(1);
                long time = cur.getLong(2);
                if (!isBank(sender)) continue;
                SmsParser.Result r = SmsParser.parse(body);
                if (r == null) continue;
                if (d.addSms(r, SmsParser.key(sender, body), time) != null) n++;
            }
        } catch (RuntimeException e) {
            return -1;
        }
        if (n > 0) Store.save(c);
        return n;
    }
}
