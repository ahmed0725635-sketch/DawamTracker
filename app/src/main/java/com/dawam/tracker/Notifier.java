package com.dawam.tracker;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/** الإشعارات */
public final class Notifier {
    static final String CH_STATUS = "status";
    static final String CH_EVENTS = "events";
    static final String CH_REMIND = "reminders";

    static final int ID_STATUS = 1;
    static final int ID_EVENT = 2;
    static final int ID_PENDING = 3;
    static final int ID_REMIND = 4;

    private Notifier() {
    }

    static void ensureChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel status = new NotificationChannel(CH_STATUS, "حالة المراقبة",
                NotificationManager.IMPORTANCE_LOW);
        status.setShowBadge(false);
        nm.createNotificationChannel(status);
        nm.createNotificationChannel(new NotificationChannel(CH_EVENTS, "الحضور والانصراف",
                NotificationManager.IMPORTANCE_DEFAULT));
        nm.createNotificationChannel(new NotificationChannel(CH_REMIND, "التذكيرات",
                NotificationManager.IMPORTANCE_HIGH));
    }

    /** الإشعار الدائم لخدمة مراقبة الشبكة */
    static Notification status(Context c) {
        ensureChannels(c);
        return new Notification.Builder(c, CH_STATUS)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("سجل الدوام")
                .setContentText(AttendanceEngine.statusText(c))
                .setContentIntent(openApp(c))
                .setOngoing(true)
                .setShowWhen(false)
                .build();
    }

    static void refreshStatus(Context c) {
        if (!WifiMonitorService.isRunning()) return;
        nm(c).notify(ID_STATUS, status(c));
    }

    static void event(Context c, String title, String text) {
        show(c, ID_EVENT, CH_EVENTS, title, text, null);
    }

    static void pending(Context c, String text) {
        show(c, ID_PENDING, CH_EVENTS, "مهلة الانصراف", text, null);
    }

    static void reminder(Context c, String title, String text, boolean checkInAction) {
        Notification.Action action = null;
        if (checkInAction) {
            Intent i = new Intent(c, AlarmReceiver.class).setAction(Alarms.A_MANUAL_IN);
            PendingIntent pi = PendingIntent.getBroadcast(c, 20, i,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            action = new Notification.Action.Builder(null, "تسجيل الحضور الآن", pi).build();
        }
        show(c, ID_REMIND, CH_REMIND, title, text, action);
    }

    static void cancel(Context c, int id) {
        nm(c).cancel(id);
    }

    private static void show(Context c, int id, String channel, String title, String text,
                             Notification.Action action) {
        ensureChannels(c);
        Notification.Builder b = new Notification.Builder(c, channel)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(openApp(c))
                .setAutoCancel(true);
        if (action != null) b.addAction(action);
        try {
            nm(c).notify(id, b.build());
        } catch (SecurityException ignored) {
            // لم تُمنح صلاحية الإشعارات
        }
    }

    private static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 0, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static NotificationManager nm(Context c) {
        return c.getSystemService(NotificationManager.class);
    }
}
