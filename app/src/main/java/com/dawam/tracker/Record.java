package com.dawam.tracker;

import java.time.LocalDate;

/** سجل يوم واحد: وقت الحضور والانصراف بالدقائق من بداية اليوم */
public final class Record {
    public static final String AUTO = "auto";
    public static final String MANUAL = "manual";

    public LocalDate date;
    public int in = Calc.NONE;
    public int out = Calc.NONE;
    public String inSrc = "";
    public String outSrc = "";
    public String note = "";

    public Record(LocalDate date) {
        this.date = date;
    }

    public boolean hasIn() {
        return in >= 0;
    }

    public boolean hasOut() {
        return out >= 0;
    }

    public boolean isOpen() {
        return hasIn() && !hasOut();
    }

    /** مدة البقاء، أو NONE إذا لم يكتمل السجل */
    public int stay() {
        return Calc.stay(in, out);
    }

    /** مدة العمل الفعلي (البقاء بعد خصم الاستراحة)، أو NONE */
    public int worked(Config c) {
        return c.workedMinutes(stay());
    }

    /** الأوفر تايم = العمل الفعلي − ساعات الدوام الرسمية */
    public int overtime(Config c) {
        int w = worked(c);
        if (w < 0) return 0;
        int ot = Math.max(0, w - c.requiredMinutes(date));
        return c.wholeHours ? ot / 60 * 60 : ot;
    }

    /** النقص عن ساعات الدوام الرسمية */
    public int shortage(Config c) {
        int w = worked(c);
        if (w < 0) return 0;
        return Math.max(0, c.requiredMinutes(date) - w);
    }

    public int late(Config c) {
        return c.lateMinutes(date, in);
    }

    public double overtimePay(Config c) {
        return c.overtimePay(date, overtime(c));
    }

    /** إزالة ملاحظة آلية */
    public void removeNote(String text) {
        if (note == null || note.isEmpty()) return;
        note = note.replace(" - " + text, "").replace(text + " - ", "").replace(text, "").trim();
    }

    public void appendNote(String text) {
        if (note == null || note.isEmpty()) note = text;
        else if (!note.contains(text)) note = note + " - " + text;
    }
}
