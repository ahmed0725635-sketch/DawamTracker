package com.dawam.budget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/**
 * يستقبل نص رسالة البنك أو إشعاره من تطبيق أتمتة مثل MacroDroid ويسجّل المصروف تلقائياً.
 * لا يحتاج «ميزانيتي» أي صلاحية حساسة: MacroDroid هو من يقرأ الإشعارات أو الرسائل.
 * الإجراء: com.dawam.budget.BANK_TEXT، والنص في الإضافة text.
 */
public class BankTextReceiver extends BroadcastReceiver {
    public static final String ACTION = "com.dawam.budget.BANK_TEXT";
    public static final String EXTRA_TEXT = "text";

    @Override
    public void onReceive(Context c, Intent i) {
        if (!ACTION.equals(i.getAction())) return;
        String text = text(i);
        if (text == null || text.trim().isEmpty()) return;
        Data d = Store.get(c);
        if (!d.settings.smsCapture) return;
        handle(c, text);
    }

    /** يقبل النص من عدة أسماء شائعة للإضافات */
    static String text(Intent i) {
        Bundle b = i.getExtras();
        if (b == null) return null;
        for (String k : new String[]{EXTRA_TEXT, Intent.EXTRA_TEXT, "body", "message", "sms", "notification"}) {
            Object v = b.get(k);
            if (v != null && !v.toString().trim().isEmpty()) return v.toString();
        }
        return null;
    }

    /** @return الحركة المسجلة أو null إن لم تكن رسالة صرف أو سُجّلت من قبل */
    static Txn handle(Context c, String text) {
        SmsParser.Result r = SmsParser.parse(text);
        if (r == null) return null;
        Data d = Store.get(c);
        Txn t = d.addSms(r, SmsParser.key(text), System.currentTimeMillis());
        if (t == null) return null;
        Store.save(c);
        Budget b = Alerts.afterExpense(c, t);
        Notifier.captured(c, t, b);
        return t;
    }
}
