package com.dawam.budget;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.time.LocalDate;
import java.util.List;

/** الإشعارات: مصروف من رسالة البنك، تنبيهات الميزانية، الالتزامات، الراتب، والتذكير اليومي */
final class Notifier {
    static final String CH_SPEND = "spend";
    static final String CH_ALERT = "alerts";
    static final String CH_REMIND = "reminders";

    static final int ID_DAILY = 2, ID_DUE = 3, ID_PAYDAY = 4, ID_OVER = 5;

    private Notifier() {
    }

    static void ensureChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH_SPEND, "المصاريف من رسائل البنك",
                NotificationManager.IMPORTANCE_DEFAULT));
        nm.createNotificationChannel(new NotificationChannel(CH_ALERT, "تنبيهات الميزانية",
                NotificationManager.IMPORTANCE_HIGH));
        nm.createNotificationChannel(new NotificationChannel(CH_REMIND, "التذكيرات والالتزامات",
                NotificationManager.IMPORTANCE_DEFAULT));
    }

    static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static PendingIntent addExpense(Context c, int request) {
        Intent i = new Intent(c, AddActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, request, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static Notification.Builder builder(Context c, String ch, String title, String text) {
        ensureChannels(c);
        return new Notification.Builder(c, ch)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(c.getColor(R.color.t_teal))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(openApp(c))
                .setAutoCancel(true);
    }

    private static void notify(Context c, int id, Notification n) {
        try {
            c.getSystemService(NotificationManager.class).notify(id, n);
        } catch (SecurityException ignored) {
            // إذن الإشعارات غير ممنوح
        }
    }

    private static int txnId(Txn t) {
        return 1000 + (int) (t.id % 100000);
    }

    /** مصروف التُقط من رسالة البنك، مع زرّي تعديل وحذف */
    static void smsCaptured(Context c, Txn t, Budget b) {
        Data d = Store.get(c);
        String title = "سُجّل مصروف " + Money.sar(t.amount);
        String text = t.note + " • " + d.category(t.category).name
                + "\nالمتبقي " + Money.sar(b.remaining()) + " • المسموح اليوم " + Money.sar(b.dailyAllowance(LocalDate.now()));
        Intent edit = new Intent(c, AddActivity.class).putExtra(AddActivity.EXTRA_ID, t.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pe = PendingIntent.getActivity(c, txnId(t), edit,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent del = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_DELETE)
                .putExtra(AddActivity.EXTRA_ID, t.id);
        PendingIntent pd = PendingIntent.getBroadcast(c, txnId(t), del,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        notify(c, txnId(t), builder(c, CH_SPEND, title, text)
                .setContentIntent(pe)
                .addAction(new Notification.Action.Builder(null, "تعديل الفئة", pe).build())
                .addAction(new Notification.Action.Builder(null, "حذف", pd).build())
                .build());
    }

    static void cancelTxn(Context c, long id) {
        Txn t = new Txn();
        t.id = id;
        c.getSystemService(NotificationManager.class).cancel(txnId(t));
    }

    static void budgetAlert(Context c, Budget.CatState s, int level) {
        String name = s.category.name;
        String title = level >= 2 ? "تجاوزت ميزانية " + name : "اقتربت من ميزانية " + name;
        String text = "صرفت " + Money.sar(s.spent) + " من " + Money.sar(s.budget()) + " ("
                + Math.round(s.ratio() * 100) + "%)";
        notify(c, 100 + (int) (s.category.id % 1000), builder(c, CH_ALERT, title, text).build());
    }

    static void overspent(Context c, Budget b) {
        notify(c, ID_OVER, builder(c, CH_ALERT, "تجاوزت دخل هذه الدورة",
                "المصاريف والالتزامات أكثر من الدخل بـ " + Money.sar(-b.remaining())
                        + ". راجع المصاريف حتى الراتب القادم (" + Ar.shortDate(b.cycle.nextPayday()) + ").").build());
    }

    static void dues(Context c, String title, List<Commitment> list) {
        StringBuilder sb = new StringBuilder();
        double total = 0;
        for (Commitment x : list) {
            if (sb.length() > 0) sb.append("\n");
            sb.append("• ").append(x.name).append(": ").append(Money.sar(x.amount));
            total += x.amount;
        }
        if (list.size() > 1) sb.append("\nالمجموع: ").append(Money.sar(total));
        notify(c, ID_DUE, builder(c, CH_REMIND, title, sb.toString()).build());
    }

    static void payday(Context c, Budget b) {
        StringBuilder sb = new StringBuilder("الدخل " + Money.sar(b.income()));
        if (b.overtime > 0) {
            sb.append(" (منه أوفر تايم ").append(Ar.monthName(b.overtimeMonth)).append(": ")
                    .append(Money.sar(b.overtime)).append(")");
        }
        sb.append("\nالالتزامات ").append(Money.sar(b.commitments)).append("، والمسموح يومياً ")
                .append(Money.sar(b.dailyAllowance(LocalDate.now())));
        notify(c, ID_PAYDAY, builder(c, CH_REMIND, "نزل الراتب — بداية دورة جديدة", sb.toString()).build());
    }

    static void daily(Context c, double spentToday, double allowance) {
        String text = (spentToday > 0 ? "صرفت اليوم " + Money.sar(spentToday) : "لم تسجّل مصاريف اليوم")
                + " • المسموح " + Money.sar(allowance) + "\nهل سجّلت كل مصاريفك؟";
        notify(c, ID_DAILY, builder(c, CH_REMIND, "مصاريف اليوم", text)
                .addAction(new Notification.Action.Builder(null, "إضافة مصروف", addExpense(c, 40)).build())
                .build());
    }
}
