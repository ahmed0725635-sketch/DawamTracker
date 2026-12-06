package com.dawam.tracker;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** ملخصات الأشهر المستخدمة في الشاشة والتقارير */
public final class ReportBuilder {
    private ReportBuilder() {
    }

    public static final class Summary {
        public int days;
        public int stay;
        public int overtime;
        public int shortage;
        public int late;
        public int lateDays;
        public double overtimePay;
    }

    public static Summary summarize(List<Record> records, Config cfg) {
        Summary s = new Summary();
        for (Record r : records) {
            if (r.hasIn()) s.days++;
            int lt = r.late(cfg);
            if (lt > 0) {
                s.late += lt;
                s.lateDays++;
            }
            int st = r.stay();
            if (st >= 0) {
                s.stay += st;
                s.overtime += r.overtime(cfg);
                s.shortage += r.shortage(cfg);
                s.overtimePay += r.overtimePay(cfg);
            }
        }
        return s;
    }

    /** يقسم السجلات (المرتبة تصاعدياً) إلى أشهر */
    public static Map<YearMonth, List<Record>> byMonth(List<Record> records) {
        Map<YearMonth, List<Record>> map = new LinkedHashMap<>();
        for (Record r : records) {
            map.computeIfAbsent(YearMonth.from(r.date), k -> new ArrayList<>()).add(r);
        }
        return map;
    }

    /** ملاحظات السجل كما تظهر في التقارير */
    public static String notes(Record r, Config cfg) {
        List<String> notes = new ArrayList<>();
        if (!cfg.isWorkDay(r.date)) notes.add("يوم عطلة");
        if (Record.MANUAL.equals(r.inSrc)) notes.add("حضور يدوي");
        if (Record.MANUAL.equals(r.outSrc)) notes.add("انصراف يدوي");
        if (r.note != null && !r.note.isEmpty()) notes.add(r.note);
        return String.join(" - ", notes);
    }

    public static String money(double v) {
        return String.format(java.util.Locale.US, "%,.2f", v);
    }
}
