package com.dawam.tracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** يعيد جدولة المنبّهات وتشغيل المراقبة بعد إعادة تشغيل الجوال أو تحديث التطبيق */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Alarms.scheduleAll(c);
        WifiMonitorService.sync(c, false);
    }
}
