package com.dawam.tracker;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** يبني تقرير CSV يفتحه Excel، مع مجموع لكل شهر مكتمل */
public final class ReportBuilder {
    /** علامة BOM ليعرض Excel النص العربي بشكل صحيح */
    public static final String BOM = "﻿";
    public static final String HEADER =
            "التاريخ,اليوم,الحضور,الانصراف,مدة البقاء,الأوفر تايم,النقص,ملاحظات";

    private ReportBuilder() {
    }

    public static final class Summary {
        public int days;
        public int stay;
        public int overtime;
        public int shortage;
    }

    public static Summary summarize(List<Record> records, Config cfg) {
        Summary s = new Summary();
        for (Record r : records) {
            if (r.hasIn()) s.days++;
            int st = r.stay();
            if (st >= 0) {
                s.stay += st;
                s.overtime += r.overtime(cfg);
                s.shortage += r.shortage(cfg);
            }
        }
        return s;
    }

    /**
     * @param records كل السجلات مرتبة تصاعدياً حسب التاريخ
     * @param current الشهر الحالي: يُكتب مجموع الشهر فقط بعد انتهائه (عند بداية شهر جديد)
     */
    public static String build(List<Record> records, Config cfg, YearMonth current) {
        StringBuilder sb = new StringBuilder(BOM).append(HEADER).append("\r\n");
        List<Record> month = new ArrayList<>();
        YearMonth ym = null;
        for (Record r : records) {
            YearMonth rym = YearMonth.from(r.date);
            if (ym != null && !rym.equals(ym)) {
                appendTotal(sb, ym, month, cfg, current);
                month.clear();
            }
            ym = rym;
            month.add(r);
            appendRow(sb, r, cfg);
        }
        if (ym != null) appendTotal(sb, ym, month, cfg, current);
        return sb.toString();
    }

    private static void appendRow(StringBuilder sb, Record r, Config cfg) {
        int stay = r.stay();
        List<String> notes = new ArrayList<>();
        if (!cfg.isWorkDay(r.date)) notes.add("يوم عطلة");
        if (Record.MANUAL.equals(r.inSrc)) notes.add("حضور يدوي");
        if (Record.MANUAL.equals(r.outSrc)) notes.add("انصراف يدوي");
        if (r.note != null && !r.note.isEmpty()) notes.add(r.note);
        row(sb,
                r.date.toString(),
                Calc.dayName(r.date),
                r.hasIn() ? Calc.time(r.in) : "",
                r.hasOut() ? Calc.time(r.out) : "",
                stay >= 0 ? Calc.dur(stay) : "",
                stay >= 0 ? Calc.dur(r.overtime(cfg)) : "",
                stay >= 0 ? Calc.dur(r.shortage(cfg)) : "",
                String.join(" - ", notes));
    }

    private static void appendTotal(StringBuilder sb, YearMonth ym, List<Record> month, Config cfg,
                                    YearMonth current) {
        if (!ym.isBefore(current)) return;
        Summary s = summarize(month, cfg);
        row(sb,
                "مجموع " + Calc.monthName(ym),
                "أيام الحضور: " + s.days,
                "", "",
                Calc.dur(s.stay),
                Calc.dur(s.overtime),
                Calc.dur(s.shortage),
                "");
        sb.append("\r\n");
    }

    private static void row(StringBuilder sb, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(escape(cells[i]));
        }
        sb.append("\r\n");
    }

    static String escape(String v) {
        if (v == null) return "";
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
