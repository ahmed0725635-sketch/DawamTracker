package com.dawam.tracker;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.time.LocalDate;

/** الإشعارات وأزرارها */
public final class Notifier {
    static final String CH_STATUS = "status";
    static final String CH_EVENTS = "events";
    static final String CH_REMIND = "reminders";

    static final int ID_STATUS = 1;
    static final int ID_EVENT = 2;
    static final int ID_PENDING = 3;
    static final int ID_REMIND = 4;

    static final String KEY_OUT_TIME = "out_time";
    static final String EXTRA_DATE = "date";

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

    /** الإشعار الدائم لخدمة المراقبة، مع زر حضور أو انصراف حسب الحالة */
    static Notification status(Context c) {
        ensureChannels(c);
        Notification.Builder b = new Notification.Builder(c, CH_STATUS)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("سجل الدوام")
                .setContentText(AttendanceEngine.statusText(c))
                .setContentIntent(openApp(c, null))
                .setOngoing(true)
                .setShowWhen(false);
        Record r = Db.get(c).find(LocalDate.now());
        if (r == null || !r.hasIn()) {
            b.addAction(action(c, "تسجيل حضور", Alarms.A_MANUAL_IN, 21));
        } else if (!r.hasOut()) {
            b.addAction(action(c, "تسجيل انصراف", Alarms.A_MANUAL_OUT, 22));
        }
        return b.build();
    }

    static void refreshStatus(Context c) {
        if (!WifiMonitorService.isRunning()) return;
        notify(c, ID_STATUS, status(c));
    }

    static void event(Context c, String title, String text) {
        notify(c, ID_EVENT, builder(c, CH_EVENTS, title, text).build());
    }

    /** مهلة الانصراف: "انصرفت" تسجّل فوراً، "ما زلت في العمل" تلغي المهلة */
    static void pending(Context c, String text) {
        notify(c, ID_PENDING, builder(c, CH_EVENTS, "مهلة الانصراف", text)
                .addAction(action(c, "انصرفت", Alarms.A_LEFT_NOW, 23))
                .addAction(action(c, "ما زلت في العمل", Alarms.A_STILL_HERE, 24))
                .build());
    }

    /** تذكير الحضور مع زر "تسجيل الحضور الآن" */
    static void reminder(Context c, String title, String text) {
        notify(c, ID_REMIND, builder(c, CH_REMIND, title, text)
                .addAction(action(c, "تسجيل الحضور الآن", Alarms.A_MANUAL_IN, 20))
                .build());
    }

    /** نُسي الانصراف: كتابة الوقت مباشرة من الإشعار */
    static void forgotCheckout(Context c, LocalDate date, String text) {
        RemoteInput input = new RemoteInput.Builder(KEY_OUT_TIME).setLabel("وقت الانصراف مثل 16:30").build();
        Intent i = new Intent(c, AlarmReceiver.class).setAction(Alarms.A_SET_OUT)
                .putExtra(EXTRA_DATE, date.toString());
        int mutable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0;
        PendingIntent pi = PendingIntent.getBroadcast(c, 25, i, mutable | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Action reply = new Notification.Action.Builder(null, "إدخال وقت الانصراف", pi)
                .addRemoteInput(input)
                .build();
        notify(c, ID_REMIND, builder(c, CH_REMIND, "نسيت تسجيل الانصراف", text)
                .setContentIntent(openApp(c, date))
                .addAction(reply)
                .build());
    }

    /** إغلاق اليوم بوقت تقديري مع زر "تعديل" */
    static void estimated(Context c, LocalDate date, String text) {
        Notification.Action edit = new Notification.Action.Builder(null, "تعديل", openApp(c, date)).build();
        notify(c, ID_EVENT, builder(c, CH_EVENTS, "تم إغلاق اليوم تلقائياً", text)
                .setContentIntent(openApp(c, date))
                .addAction(edit)
                .build());
    }

    /** رد بعد الكتابة في الإشعار (يستبدل إشعار الإدخال) */
    static void replyResult(Context c, String title, String text) {
        notify(c, ID_REMIND, builder(c, CH_EVENTS, title, text).build());
    }

    static void cancel(Context c, int id) {
        nm(c).cancel(id);
    }

    /* ------------------------- داخلي ------------------------- */

    private static Notification.Builder builder(Context c, String channel, String title, String text) {
        ensureChannels(c);
        return new Notification.Builder(c, channel)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(openApp(c, null))
                .setAutoCancel(true);
    }

    private static Notification.Action action(Context c, String title, String action, int requestCode) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(action);
        PendingIntent pi = PendingIntent.getBroadcast(c, requestCode, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(null, title, pi).build();
    }

    /** فتح التطبيق، ومع تاريخ: فتح نافذة تعديل ذلك اليوم */
    static PendingIntent openApp(Context c, LocalDate editDate) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int rc = 0;
        if (editDate != null) {
            i.putExtra(MainActivity.EXTRA_EDIT_DATE, editDate.toString());
            rc = (int) editDate.toEpochDay();
        }
        return PendingIntent.getActivity(c, rc, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static void notify(Context c, int id, Notification n) {
        try {
            nm(c).notify(id, n);
        } catch (SecurityException ignored) {
            // لم تُمنح صلاحية الإشعارات
        }
    }

    private static NotificationManager nm(Context c) {
        return c.getSystemService(NotificationManager.class);
    }
}
