package com.dawam.budget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/**
 * يستقبل نص رسالة البنك أو إشعاره من تطبيق أتمتة مثل MacroDroid ويسجّل المصروف تلقائياً.
 * لا يحتاج «ميزانيتي» أي صلاحية حساسة: MacroDroid هو من يقرأ الرسائل.
 * الإجراء: com.dawam.budget.BANK_TEXT، والنص في الإضافة text، ورمز الأمان (اختياري) في الإضافة key.
 */
public class BankTextReceiver extends BroadcastReceiver {
    public static final String ACTION = "com.dawam.budget.BANK_TEXT";
    public static final String EXTRA_TEXT = "text";
    public static final String EXTRA_KEY = "key";

    /** نتيجة آخر نص وصل (تُعرض في الإعدادات) */
    public static final int S_ADDED = 0, S_LINKED = 1, S_DUPLICATE = 2, S_NOT_SPEND = 3, S_UNREAD = 4,
            S_DISABLED = 5, S_REJECTED = 6;

    @Override
    public void onReceive(Context c, Intent i) {
        if (!ACTION.equals(i.getAction())) return;
        String text = text(i);
        if (text == null || text.trim().isEmpty()) return;
        Data d = Store.get(c);
        Settings s = d.settings;
        if (!s.smsCapture) {
            status(c, S_DISABLED, "");
            return;
        }
        if (s.requireKey && !s.bankKey().equals(extra(i, EXTRA_KEY))) {
            status(c, S_REJECTED, "");
            Notifier.rejected(c);
            return;
        }
        handle(c, text);
    }

    /** يقبل النص من عدة أسماء شائعة للإضافات */
    static String text(Intent i) {
        for (String k : new String[]{EXTRA_TEXT, Intent.EXTRA_TEXT, "body", "message", "sms", "notification"}) {
            String v = extra(i, k);
            if (!v.trim().isEmpty()) return v;
        }
        return null;
    }

    static String extra(Intent i, String k) {
        Bundle b = i.getExtras();
        Object v = b == null ? null : b.get(k);
        return v == null ? "" : v.toString().trim();
    }

    private static void status(Context c, int st, String note) {
        Settings s = Store.get(c).settings;
        s.lastBankAt = System.currentTimeMillis();
        s.lastBankStatus = st;
        s.lastBankNote = note;
        Store.save(c);
    }

    /** @return الحركة المسجلة أو null إن لم تُسجَّل حركة جديدة */
    static Txn handle(Context c, String text) {
        SmsParser.Result r = SmsParser.parse(text);
        if (r == null) {
            if (SmsParser.looksFinancial(text)) {
                status(c, S_UNREAD, "");
                Notifier.unread(c, text);
            } else {
                status(c, S_NOT_SPEND, "");
            }
            return null;
        }
        Data d = Store.get(c);
        long time = System.currentTimeMillis();
        Data.Capture cap = d.capture(r, SmsParser.key(text), time);
        switch (cap.status) {
            case Data.Capture.ADDED: {
                Txn t = cap.txn;
                status(c, S_ADDED, Money.fmt(t.amount) + " • " + t.note);
                Budget b = Alerts.afterExpense(c, t);
                Notifier.captured(c, t, b);
                return t;
            }
            case Data.Capture.LINKED:
                status(c, S_LINKED, Money.fmt(r.amount) + " • " + cap.linkedTo);
                Notifier.linked(c, r.amount, cap.linkedTo, cap.txn, r, time);
                return null;
            default:
                status(c, S_DUPLICATE, Money.fmt(r.amount));
                return null;
        }
    }

    /** وصف نتيجة آخر نص للإعدادات */
    static String statusText(int st) {
        switch (st) {
            case S_ADDED: return "سُجّل مصروفاً";
            case S_LINKED: return "رُبط بحركة موجودة (لم يُخصم مرتين)";
            case S_DUPLICATE: return "مكرر، سُجّل من قبل";
            case S_NOT_SPEND: return "ليست عملية صرف (رمز تحقق، إيداع، أو رسالة أخرى)";
            case S_UNREAD: return "لم أتعرف عليها، أرسلت لك إشعاراً لإضافتها";
            case S_DISABLED: return "وصلت لكن الاستقبال متوقف، فعّل المفتاح أدناه";
            case S_REJECTED: return "رُفضت: رمز الأمان غير موجود أو غير صحيح";
            default: return "";
        }
    }
}
