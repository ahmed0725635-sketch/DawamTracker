package com.dawam.budget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** إعادة جدولة التذكيرات بعد إعادة التشغيل أو تحديث التطبيق أو تغيير الوقت */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        ActionReceiver.schedule(c);
        BudgetWidget.updateAll(c);
    }
}
