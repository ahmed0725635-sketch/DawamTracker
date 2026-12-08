package com.dawam.budget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** يلتقط رسائل البنوك فور وصولها ويسجّل عمليات الصرف تلقائياً */
public class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(i.getAction())) return;
        Data d = Store.get(c);
        if (!d.settings.smsCapture) return;
        SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(i);
        if (parts == null || parts.length == 0) return;
        StringBuilder body = new StringBuilder();
        for (SmsMessage m : parts) if (m != null && m.getMessageBody() != null) body.append(m.getMessageBody());
        String sender = parts[0].getOriginatingAddress();
        long time = System.currentTimeMillis();
        handle(c, sender, body.toString(), time, true);
    }

    /** @return الحركة المسجلة أو null */
    static Txn handle(Context c, String sender, String body, long time, boolean notify) {
        if (!SmsImport.isBank(sender)) return null;
        SmsParser.Result r = SmsParser.parse(body);
        if (r == null) return null;
        Data d = Store.get(c);
        Txn t = d.addSms(r, SmsParser.key(sender, body), time);
        if (t == null) return null;
        Store.save(c);
        if (notify) {
            Budget b = Alerts.afterExpense(c, t);
            Notifier.smsCaptured(c, t, b);
        }
        return t;
    }
}
