package com.dawam.tracker;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * محرك الحضور والانصراف. كل الأحداث (تغيّر الشبكة، المنبّهات، الأزرار) تمر من هنا.
 */
public final class AttendanceEngine {
    private static final String NOTE_FORGOT = "لم يُسجَّل الانصراف";
    private static final String NOTE_ESTIMATED = "انصراف تقديري (آخر انقطاع للشبكة)";

    private static volatile Runnable listener;

    private AttendanceEngine() {
    }

    /** تستخدمه الواجهة لتحديث نفسها عند أي تغيير */
    public static void setListener(Runnable r) {
        listener = r;
    }

    /* ------------------------- أحداث الشبكة ------------------------- */

    public static synchronized void onWorkConnected(Context c, long now) {
        State st = new State(c);
        Config cfg = SettingsStore.load(c);
        st.setOnWork(true);

        long pending = st.pendingAt();
        if (pending > 0) {
            if (Rules.graceExpired(cfg, pending, now)) {
                // انتهت المهلة ولم يصل المنبّه بعد: يُسجَّل الانصراف بوقت الخروج الحقيقي
                finalizePending(c, st);
            } else {
                // العودة خلال المهلة تلغي الانصراف دون كتابة أي شيء
                clearPending(c, st);
            }
        }

        LocalDateTime t = Calc.toLocal(now);
        LocalDate d = t.toLocalDate();
        int m = Calc.minuteOfDay(t);
        Db db = Db.get(c);
        Record r = db.find(d);
        if (Rules.shouldAutoCheckIn(cfg, d, m, r)) {
            if (r == null) r = new Record(d);
            r.in = m;
            r.inSrc = Record.AUTO;
            db.save(r);
            Notifier.cancel(c, Notifier.ID_REMIND);
            Notifier.event(c, "تم تسجيل الحضور", "الحضور الساعة " + Calc.time(m));
            ReportWriter.write(c);
        }
        changed(c);
    }

    public static synchronized void onWorkDisconnected(Context c, long now) {
        State st = new State(c);
        Config cfg = SettingsStore.load(c);
        st.setOnWork(false);
        st.setLastDisconnectAt(now);

        LocalDateTime t = Calc.toLocal(now);
        int m = Calc.minuteOfDay(t);
        Record r = Db.get(c).find(t.toLocalDate());
        if (Rules.shouldStartGrace(cfg, m, r, st.pendingAt())) {
            st.setPendingAt(now);
            Alarms.scheduleGrace(c, now + cfg.graceMinutes * 60_000L);
            Notifier.pending(c, "خرجت الساعة " + Calc.time(m)
                    + ". سيُسجَّل الانصراف تلقائياً الساعة " + Calc.time(m + cfg.graceMinutes)
                    + " إذا لم تعد إلى شبكة العمل.");
        }
        changed(c);
    }

    /* ------------------------- المنبّهات ------------------------- */

    public static synchronized void onGraceAlarm(Context c, long now) {
        State st = new State(c);
        Config cfg = SettingsStore.load(c);
        long pending = st.pendingAt();
        if (pending == 0) return;
        if (!Rules.graceExpired(cfg, pending, now)) {
            Alarms.scheduleGrace(c, pending + cfg.graceMinutes * 60_000L);
            return;
        }
        if (WifiUtil.isOnWorkWifi(c, cfg)) {
            // عاد إلى الشبكة لكن الحدث لم يصل
            st.setOnWork(true);
            clearPending(c, st);
        } else {
            finalizePending(c, st);
        }
        changed(c);
    }

    public static synchronized void onCheckInWindowStart(Context c, long now) {
        ReportWriter.writeIfMonthChanged(c);
        Config cfg = SettingsStore.load(c);
        if (cfg.autoEnabled && WifiUtil.isOnWorkWifi(c, cfg)) onWorkConnected(c, now);
    }

    public static synchronized void onReminder(Context c, long now) {
        Config cfg = SettingsStore.load(c);
        LocalDate d = Calc.toLocal(now).toLocalDate();
        if (!cfg.isWorkDay(d)) return;
        Db db = Db.get(c);
        Record r = db.find(d);
        if (r != null && r.hasIn()) return;
        if (cfg.autoEnabled && WifiUtil.isOnWorkWifi(c, cfg)) {
            onWorkConnected(c, now);
            r = db.find(d);
            if (r != null && r.hasIn()) return;
        }
        Notifier.reminder(c, "لم يُسجَّل حضورك اليوم",
                "إذا كنت في العمل فسجّل الحضور الآن.", true);
    }

    /** إعادة الضبط اليومية إذا نُسي الانصراف */
    public static synchronized void onReset(Context c, long now) {
        State st = new State(c);
        if (st.pendingAt() > 0) finalizePending(c, st);

        Db db = Db.get(c);
        LocalDate today = Calc.toLocal(now).toLocalDate();
        Record r = db.latestOpen(today.minusDays(1));
        if (r != null && (r.note == null || !r.note.contains(NOTE_FORGOT))) {
            int m = Rules.estimatedCheckout(r, st.onWork(), st.lastDisconnectAt());
            if (m >= 0) {
                r.out = m;
                r.outSrc = Record.AUTO;
                r.appendNote(NOTE_ESTIMATED);
                Notifier.event(c, "تم إغلاق اليوم تلقائياً",
                        "سُجّل الانصراف الساعة " + Calc.time(m) + " (آخر انقطاع لشبكة العمل). يمكنك تعديله من التطبيق.");
            } else {
                r.appendNote(NOTE_FORGOT);
                Notifier.reminder(c, "نسيت تسجيل الانصراف",
                        "لم يُسجَّل انصراف يوم " + r.date + ". افتح التطبيق وأدخل وقت الانصراف يدوياً.", false);
            }
            db.save(r);
        }
        ReportWriter.write(c);
        changed(c);
    }

    /* ------------------------- التسجيل اليدوي ------------------------- */

    /** @return false إذا كان الحضور مسجّلاً مسبقاً (يُعدَّل من السجل) */
    public static synchronized boolean manualCheckIn(Context c) {
        LocalDateTime t = LocalDateTime.now();
        Db db = Db.get(c);
        Record r = db.findOrNew(t.toLocalDate());
        if (r.hasIn()) return false;
        r.in = Calc.minuteOfDay(t);
        r.inSrc = Record.MANUAL;
        db.save(r);
        Notifier.cancel(c, Notifier.ID_REMIND);
        ReportWriter.write(c);
        changed(c);
        return true;
    }

    /** @return false إذا لم يُسجَّل حضور اليوم */
    public static synchronized boolean manualCheckOut(Context c) {
        LocalDateTime t = LocalDateTime.now();
        Db db = Db.get(c);
        Record r = db.find(t.toLocalDate());
        if (r == null || !r.hasIn()) return false;
        clearPending(c, new State(c));
        r.out = Calc.minuteOfDay(t);
        r.outSrc = Record.MANUAL;
        db.save(r);
        ReportWriter.write(c);
        changed(c);
        return true;
    }

    /** بعد تعديل سجل يدوياً من الواجهة */
    public static synchronized void recordEdited(Context c, LocalDate date) {
        State st = new State(c);
        if (st.pendingAt() > 0 && Calc.toLocal(st.pendingAt()).toLocalDate().equals(date)) {
            Record r = Db.get(c).find(date);
            if (r == null || !r.isOpen()) clearPending(c, st);
        }
        ReportWriter.write(c);
        changed(c);
    }

    /* ------------------------- الحالة ------------------------- */

    public static String statusText(Context c) {
        State st = new State(c);
        Config cfg = SettingsStore.load(c);
        long pending = st.pendingAt();
        if (pending > 0) {
            int m = Calc.minuteOfDay(Calc.toLocal(pending));
            return "خرجت " + Calc.time(m) + " — يُسجَّل الانصراف " + Calc.time(m + cfg.graceMinutes)
                    + " إن لم تعد";
        }
        LocalDate today = LocalDate.now();
        Record r = Db.get(c).find(today);
        if (r == null || !r.hasIn()) {
            return cfg.isWorkDay(today) ? "لم يُسجَّل حضور اليوم" : "يوم عطلة";
        }
        if (!r.hasOut()) return "في العمل منذ " + Calc.time(r.in);
        return "انصرفت " + Calc.time(r.out) + " — أوفر تايم " + Calc.dur(r.overtime(cfg));
    }

    /* ------------------------- داخلي ------------------------- */

    private static void finalizePending(Context c, State st) {
        long pending = st.pendingAt();
        clearPending(c, st);
        if (pending <= 0) return;
        LocalDateTime t = Calc.toLocal(pending);
        Db db = Db.get(c);
        Record r = db.find(t.toLocalDate());
        if (r == null || !r.isOpen()) return;
        r.out = Calc.minuteOfDay(t);
        r.outSrc = Record.AUTO;
        db.save(r);
        Config cfg = SettingsStore.load(c);
        Notifier.event(c, "تم تسجيل الانصراف",
                "الانصراف الساعة " + Calc.time(r.out)
                        + " • مدة البقاء " + Calc.dur(r.stay())
                        + " • الأوفر تايم " + Calc.dur(r.overtime(cfg)));
        ReportWriter.write(c);
    }

    private static void clearPending(Context c, State st) {
        if (st.pendingAt() == 0) return;
        st.setPendingAt(0);
        Alarms.cancelGrace(c);
        Notifier.cancel(c, Notifier.ID_PENDING);
    }

    private static void changed(Context c) {
        Notifier.refreshStatus(c);
        Runnable l = listener;
        if (l != null) new Handler(Looper.getMainLooper()).post(l);
    }
}
