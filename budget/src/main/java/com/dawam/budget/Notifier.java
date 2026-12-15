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

    static final int ID_DAILY = 2, ID_DUE = 3, ID_PAYDAY = 4, ID_OVER = 5, ID_UNREAD = 6, ID_REJECTED = 7,
            ID_SUMMARY = 8, ID_ZAKAT = 9, ID_LINKED = 10, ID_OVERDAY = 11, ID_SURPLUS = 12, ID_BACKUP = 13,
            ID_BALANCE = 14, ID_BONUS = 15, ID_SALARY_WAIT = 16;

    private Notifier() {
    }

    static void ensureChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH_SPEND, "المصاريف المسجلة تلقائياً",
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
    static void captured(Context c, Txn t, Budget b) {
        Data d = Store.get(c);
        if (t.review) {
            review(c, t);
            return;
        }
        if (d.settings.digest) return; // يظهر في الملخص اليومي
        String title = "سُجّل مصروف " + Money.sar(t.amount);
        String text = t.note + " • " + d.category(t.category).name
                + "\nالمتبقي " + Money.sar(b.remaining()) + " • باقي لليوم " + Money.sar(b.leftToday(d.txns, LocalDate.now()));
        if (t.category == Category.CASH)
            text += "\nما تدفعه من هذا الكاش (التزام أو دين أو مصروف) سجّله «نقداً من الكاش» حتى لا يُحسب مرتين.";
        Intent edit = new Intent(c, AddActivity.class).putExtra(AddActivity.EXTRA_ID, t.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pe = PendingIntent.getActivity(c, txnId(t), edit,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent del = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_DELETE)
                .putExtra(AddActivity.EXTRA_ID, t.id);
        PendingIntent pd = PendingIntent.getBroadcast(c, txnId(t), del,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder nb = builder(c, CH_SPEND, title, text).setContentIntent(pe);
        // تصحيح الفئة بضغطة: أكثر فئتين استخداماً غير الحالية
        int req = 0;
        List<Long> quick = d.topCategories(2, t.category);
        boolean unknown = t.category == Category.OTHER;
        if (unknown) {
            // متجر لم يُعرف: أكثر فئتين للمشتريات اليومية، وزر لاختيار غيرهما
            quick = new java.util.ArrayList<>();
            quick.add(Category.FOOD);
            quick.add(Category.GROCERY);
            nb.setContentTitle("سُجّل " + Money.sar(t.amount) + " في «أخرى»: ما فئته؟");
        }
        for (long cat : quick) {
            Intent set = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_SETCAT)
                    .putExtra(AddActivity.EXTRA_ID, t.id).putExtra(ActionReceiver.X_CATEGORY, cat);
            PendingIntent ps = PendingIntent.getBroadcast(c, txnId(t) * 4 + (++req), set,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            nb.addAction(new Notification.Action.Builder(null, d.category(cat).name, ps).build());
        }
        nb.addAction(unknown ? new Notification.Action.Builder(null, "فئة أخرى…", pe).build()
                : new Notification.Action.Builder(null, "حذف", pd).build());
        notify(c, txnId(t), nb.build());
    }

    static void cancelTxn(Context c, long id) {
        Txn t = new Txn();
        t.id = id;
        c.getSystemService(NotificationManager.class).cancel(txnId(t));
    }

    /** رسالة فيها مبلغ ولم يتعرف عليها التطبيق: الضغط يفتح شاشة الإضافة معبأة */
    static void unread(Context c, String text) {
        double amount = SmsParser.looseAmount(text);
        Intent i = new Intent(c, AddActivity.class).putExtra(AddActivity.EXTRA_BANK_TEXT, text)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 41, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String shortText = text.length() > 160 ? text.substring(0, 160) + "…" : text;
        notify(c, ID_UNREAD, builder(c, CH_SPEND, amount > 0 ? "رسالة بنك لم أتعرف عليها (" + Money.sar(amount) + ")"
                        : "رسالة بنك لم أتعرف عليها",
                "اضغط لإضافتها يدوياً إن كانت مصروفاً:\n" + shortText)
                .setContentIntent(pi)
                .addAction(new Notification.Action.Builder(null, "إضافة", pi).build())
                .build());
    }

    /** رسالة بنك لعملية مسجلة أصلاً (التزام، إيداع، سداد دين): لا تُخصم مرتين */
    static void linked(Context c, double amount, String to, Txn linked, SmsParser.Result r, long time) {
        Intent un = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_UNLINK)
                .putExtra(ActionReceiver.X_LINKED, linked == null ? 0 : linked.id)
                .putExtra(ActionReceiver.X_AMOUNT, r.amount)
                .putExtra(ActionReceiver.X_NOTE, r.merchant.isEmpty() ? r.kind : r.merchant)
                .putExtra(ActionReceiver.X_CATEGORY, r.category)
                .putExtra(ActionReceiver.X_TIME, time);
        PendingIntent pu = PendingIntent.getBroadcast(c, ID_LINKED, un,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = builder(c, CH_SPEND, "رسالة البنك " + Money.sar(amount) + " مسجلة مسبقاً",
                "رُبطت بـ " + to + "، ولم تُخصم مرة ثانية.")
                .addAction(new Notification.Action.Builder(null, "ليست هي، سجّلها مصروفاً", pu).build())
                .build();
        notify(c, ID_LINKED, n);
    }

    static void rejected(Context c) {
        Intent i = new Intent(c, SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SECTION, "sms")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 42, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        notify(c, ID_REJECTED, builder(c, CH_ALERT, "رُفضت رسالة بنك بدون رمز الأمان",
                "أضف في MacroDroid «إضافة 2» باسم key وقيمته رمز الأمان من إعدادات «ميزانيتي»، أو أوقف اشتراط الرمز.")
                .setContentIntent(pi).build());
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

    /** التزامات سُجّلت تلقائياً اليوم، مع زر إن كانت دُفعت من كاش مسحوب */
    static void duesPaid(Context c, List<Commitment> list, List<Txn> made) {
        StringBuilder sb = new StringBuilder();
        double total = 0;
        List<Long> ids = new java.util.ArrayList<>();
        for (Txn t : made) {
            if (sb.length() > 0) sb.append("\n");
            sb.append("• ").append(t.note).append(": ").append(Money.sar(t.amount));
            total += t.amount;
            if (t.smsKey.isEmpty()) ids.add(t.id);
        }
        if (made.size() > 1) sb.append("\nالمجموع: ").append(Money.sar(total));
        if (!ids.isEmpty()) sb.append("\nإذا دفعتها من كاش سحبته اضغط «دفعتها نقداً» حتى لا تُحسب مرتين.");
        Notification.Builder nb = builder(c, CH_REMIND, "سُجّلت التزامات اليوم", sb.toString());
        if (!ids.isEmpty()) {
            long[] arr = new long[ids.size()];
            for (int k = 0; k < arr.length; k++) arr[k] = ids.get(k);
            Intent i = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_PAIDCASH)
                    .putExtra(ActionReceiver.X_IDS, arr);
            PendingIntent p = PendingIntent.getBroadcast(c, 49, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            nb.addAction(new Notification.Action.Builder(null, "دفعتها نقداً", p).build());
        }
        Intent open = new Intent(c, CommitmentsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        nb.setContentIntent(PendingIntent.getActivity(c, 50, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        notify(c, ID_DUE, nb.build());
    }

    static void payday(Context c, Budget b) {
        Data d = Store.get(c);
        StringBuilder sb = new StringBuilder("الدخل " + Money.sar(b.income()));
        if (b.overtime > 0) {
            sb.append(" (منه أوفر تايم ").append(Ar.monthName(b.overtimeMonth)).append(": ")
                    .append(Money.sar(b.overtime)).append(")");
        }
        sb.append("\nالالتزامات ").append(Money.sar(b.commitments));
        List<Data.PlanLine> plan = d.settings.planReminder ? d.plan(b.cycle) : new java.util.ArrayList<>();
        double rest = Data.planRest(plan);
        if (rest > 0) {
            sb.append("\n\nخطة الادخار:");
            for (Data.PlanLine p : plan) {
                if (p.rest() <= 0) continue;
                sb.append("\n• ").append(p.goal.name).append(": ").append(Money.sar(p.rest()));
                if (p.overtime > 0) sb.append(" (منها أوفر تايم ").append(Money.fmt(p.overtime)).append(")");
            }
            double after = b.remaining() - rest;
            sb.append("\nبعد الإيداع يصبح المسموح يومياً ")
                    .append(Money.sar(Math.max(0, after) / b.cycle.daysLeft(LocalDate.now())));
        } else {
            sb.append("، والمسموح يومياً ").append(Money.sar(b.dailyAllowance(LocalDate.now())));
        }
        Notification.Builder nb = builder(c, CH_REMIND, "نزل الراتب — بداية دورة جديدة", sb.toString());
        if (rest > 0) {
            Intent dep = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_PLAN);
            PendingIntent pd = PendingIntent.getBroadcast(c, 43, dep, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Intent goals = new Intent(c, GoalsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pg = PendingIntent.getActivity(c, 44, goals, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            nb.addAction(new Notification.Action.Builder(null, "إيداع " + Money.fmt(rest), pd).build())
                    .addAction(new Notification.Action.Builder(null, "تعديل الخطة", pg).build());
        }
        notify(c, ID_PAYDAY, nb.build());
    }

    static void refund(Context c, Txn t) {
        Data d = Store.get(c);
        Budget b = d.budget(d.cycle(t.date()));
        Intent edit = new Intent(c, AddActivity.class).putExtra(AddActivity.EXTRA_ID, t.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pe = PendingIntent.getActivity(c, txnId(t), edit,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        notify(c, txnId(t), builder(c, CH_SPEND, "مبلغ مسترد " + Money.sar(t.amount),
                t.note + " • خُصم من مصروف " + d.category(t.category).name + "\nالمتبقي " + Money.sar(b.remaining()))
                .setContentIntent(pe).build());
    }

    /** تجاوز المسموح اليوم */
    static void overDay(Context c, double spent, double allowed, double nextDaily) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 45, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        notify(c, ID_OVERDAY, builder(c, CH_ALERT, "تجاوزت المسموح اليوم",
                "صرفت " + Money.sar(spent) + " والمسموح " + Money.sar(allowed)
                        + ".\nالمسموح للأيام الباقية صار " + Money.sar(nextDaily) + " يومياً.")
                .setContentIntent(pi).build());
    }

    /** فائض قرب نهاية الدورة */
    static void surplus(Context c, double amount, Goal g, int daysLeft) {
        Intent dep = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_SURPLUS)
                .putExtra(ActionReceiver.X_AMOUNT, amount);
        PendingIntent pd = PendingIntent.getBroadcast(c, 46, dep, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent goals = new Intent(c, GoalsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pg = PendingIntent.getActivity(c, 47, goals, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        notify(c, ID_SURPLUS, builder(c, CH_REMIND, "بقي معك " + Money.sar(amount) + " قبل الراتب",
                (daysLeft <= 1 ? "الراتب غداً" : "باقي " + Ar.days(daysLeft) + " على الراتب")
                        + "، وأبقينا لك مسموح اليوم. أودع الفائض في «" + g.name + "»؟")
                .setContentIntent(pg)
                .addAction(new Notification.Action.Builder(null, "إيداع " + Money.fmt(amount), pd).build())
                .build());
    }

    /** تذكير بإرسال النسخة الاحتياطية خارج الجوال */
    static void backup(Context c) {
        Intent i = new Intent(c, SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SHARE_BACKUP, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 48, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        notify(c, ID_BACKUP, builder(c, CH_REMIND, "احفظ نسخة من بياناتك خارج الجوال",
                "أرسل ملف النسخة الاحتياطية إلى Google Drive أو بريدك أو واتساب، حتى لا تضيع بياناتك إن ضاع الجوال.")
                .setContentIntent(pi)
                .addAction(new Notification.Action.Builder(null, "إرسال النسخة", pi).build())
                .build());
    }

    static void cancel(Context c, int id) {
        c.getSystemService(NotificationManager.class).cancel(id);
    }

    /** ملخص الدورة المنتهية مع مقارنة بالتي قبلها */
    static void summary(Context c, String title, String text) {
        notify(c, ID_SUMMARY, builder(c, CH_REMIND, title, text)
                .setContentIntent(PendingIntent.getActivity(c, 45, new Intent(c, ReportsActivity.class)
                                .putExtra(ReportsActivity.EXTRA_PREV, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .build());
    }

    static void zakat(Context c, double amount, double saved) {
        Intent i = new Intent(c, GoalsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 46, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        notify(c, ID_ZAKAT, builder(c, CH_REMIND, "حال الحول على مدخراتك",
                "مدخراتك " + Money.sar(saved) + " بلغت النصاب سنة هجرية كاملة. الزكاة الواجبة تقريباً "
                        + Money.sar(amount) + " (2.5%).").setContentIntent(pi).build());
    }

    /** عملية تحتاج تحديد نوعها: مصروف، أو تحويل لحسابك، أو غير ذلك */
    static void review(Context c, Txn t) {
        Data d = Store.get(c);
        String title = "ما هذه العملية؟ " + Money.sar(t.amount);
        String text = t.note + "\n" + Review.reason(d, t)
                + "\nتُحسب مصروفاً حتى تحددها.";
        Intent open = new Intent(c, MainActivity.class).putExtra(MainActivity.EXTRA_REVIEW, t.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent po = PendingIntent.getActivity(c, txnId(t), open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder nb = builder(c, CH_SPEND, title, text).setContentIntent(po);
        Intent ok = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_CONFIRM)
                .putExtra(AddActivity.EXTRA_ID, t.id);
        nb.addAction(new Notification.Action.Builder(null, "مصروف",
                PendingIntent.getBroadcast(c, txnId(t) * 4 + 1, ok,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        Intent tr = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_TRANSFER)
                .putExtra(AddActivity.EXTRA_ID, t.id);
        nb.addAction(new Notification.Action.Builder(null, "تحويل لحسابي",
                PendingIntent.getBroadcast(c, txnId(t) * 4 + 2, tr,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        nb.addAction(new Notification.Action.Builder(null, "غير ذلك…", po).build());
        notify(c, txnId(t), nb.build());
    }

    /** ملخص اليوم بدلاً من إشعار لكل مصروف */
    static void digest(Context c, List<Txn> today, double spent, double allowance, int pending) {
        StringBuilder sb = new StringBuilder();
        sb.append(spent > 0 ? "صرفت اليوم " + Money.sar(spent) + " في " + today.size() + " عملية"
                : "لم تسجّل مصاريف اليوم");
        sb.append(" • المسموح ").append(Money.sar(allowance));
        int k = 0;
        for (Txn t : today) {
            if (k++ == 5) {
                sb.append("\n…");
                break;
            }
            sb.append("\n• ").append(t.note.isEmpty() ? "مصروف" : t.note).append(": ").append(Money.sar(t.amount));
        }
        if (pending > 0) sb.append("\n").append(pending).append(" عملية تنتظر أن تحدد نوعها.");
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        notify(c, ID_DAILY, builder(c, CH_REMIND, "ملخص اليوم", sb.toString())
                .setContentIntent(PendingIntent.getActivity(c, 41, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .addAction(new Notification.Action.Builder(null, "إضافة مصروف", addExpense(c, 40)).build())
                .build());
    }

    /** مراجعة أسبوعية: هل رصيدك في البنك كما يتوقع التطبيق؟ */
    static void balanceCheck(Context c, double expected, double bank) {
        String text = "يتوقع التطبيق أن رصيد حسابك حوالي " + Money.sar(expected) + ".";
        Notification.Builder nb;
        if (bank >= 0) {
            double diff = expected - bank;
            text += "\nآخر رسالة من البنك: " + Money.sar(bank)
                    + (Math.abs(diff) < 1 ? "، مطابق ✓" : "، الفرق " + Money.sar(Math.abs(diff))
                    + (diff > 0 ? " (مصاريف لم تُسجَّل؟)" : " (دخل لم يُسجَّل؟)"));
        } else {
            text += "\nإذا اختلف عن رصيدك الفعلي اضغط «مطابقة».";
        }
        Intent match = new Intent(c, SettingsActivity.class).putExtra(SettingsActivity.EXTRA_MATCH, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        nb = builder(c, CH_REMIND, "مراجعة الرصيد الأسبوعية", text)
                .setContentIntent(PendingIntent.getActivity(c, 52, match, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        if (bank >= 0 && Math.abs(expected - bank) >= 1) {
            Intent fix = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_MATCH).putExtra(ActionReceiver.X_AMOUNT, bank);
            nb.addAction(new Notification.Action.Builder(null, "مطابقة مع " + Money.fmt(bank),
                    PendingIntent.getBroadcast(c, 53, fix, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        }
        Intent ok = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_BALANCE_OK);
        nb.addAction(new Notification.Action.Builder(null, "مطابق", PendingIntent.getBroadcast(c, 54, ok,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        nb.addAction(new Notification.Action.Builder(null, "مطابقة يدوياً", PendingIntent.getActivity(c, 55, match,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        notify(c, ID_BALANCE, nb.build());
    }

    /** دخل أكبر من المعتاد: اقتراح ادخار جزء منه */
    static void bonus(Context c, double extra, Goal g) {
        double half = Math.round(extra / 2);
        Intent dep = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_BONUS)
                .putExtra(ActionReceiver.X_AMOUNT, half).putExtra(ActionReceiver.X_GOAL, g.id);
        notify(c, ID_BONUS, builder(c, CH_REMIND, "دخل إضافي " + Money.sar(extra),
                "وصلك أكثر من المعتاد. أودع نصفه (" + Money.sar(half) + ") في «" + g.name + "» قبل أن يذوب في المصاريف؟")
                .addAction(new Notification.Action.Builder(null, "إيداع " + Money.fmt(half),
                        PendingIntent.getBroadcast(c, 56, dep, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build())
                .build());
    }

    /** موعد الراتب حلّ ولم تصل رسالته */
    static void salaryWait(Context c, java.time.YearMonth m) {
        Intent arrived = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_SALARY_IN);
        notify(c, ID_SALARY_WAIT, builder(c, CH_REMIND, "لم تصل رسالة الراتب بعد",
                "تبقى الدورة الحالية مستمرة حتى يصل الراتب، فلا يبدو أن معك مالاً ليس معك. إذا نزل ولم تصل رسالته اضغط «وصل الراتب».")
                .addAction(new Notification.Action.Builder(null, "وصل الراتب",
                        PendingIntent.getBroadcast(c, 57, arrived, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build())
                .build());
    }

    static void daily(Context c, double spentToday, double allowance) {
        String text = (spentToday > 0 ? "صرفت اليوم " + Money.sar(spentToday) : "لم تسجّل مصاريف اليوم")
                + " • المسموح " + Money.sar(allowance) + "\nهل سجّلت كل مصاريفك؟";
        notify(c, ID_DAILY, builder(c, CH_REMIND, "مصاريف اليوم", text)
                .addAction(new Notification.Action.Builder(null, "إضافة مصروف", addExpense(c, 40)).build())
                .build());
    }
}
