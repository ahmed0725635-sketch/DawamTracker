package com.dawam.tracker;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * يبني ملف Excel حقيقي (xlsx) بدون مكتبات خارجية:
 * ورقة "الملخص" لكل الأشهر، ثم ورقة لكل شهر، من اليمين لليسار،
 * والمدد أرقام حقيقية بصيغة [h]:mm لتعمل عليها معادلات Excel.
 */
public final class XlsxBuilder {
    // أنماط الخلايا (فهارس cellXfs في styles.xml)
    private static final int S_HEADER = 1, S_TEXT = 2, S_DATE = 3, S_TIME = 4, S_DUR = 5, S_MONEY = 6,
            S_TOTAL_TEXT = 7, S_TOTAL_DUR = 8, S_TOTAL_MONEY = 9, S_TITLE = 10, S_NUM = 11, S_TOTAL_NUM = 12;

    private static final String[] MONTH_HEADER = {
            "التاريخ", "اليوم", "الحضور", "الانصراف", "مدة البقاء", "الأوفر تايم", "النقص", "التأخير",
            "قيمة الأوفر تايم", "ملاحظات"};
    private static final int[] MONTH_WIDTHS = {13, 11, 9, 9, 11, 11, 9, 9, 15, 40};

    private static final String[] SUMMARY_HEADER = {
            "الشهر", "أيام الحضور", "مدة البقاء", "الأوفر تايم", "النقص", "أيام التأخير", "التأخير",
            "قيمة الأوفر تايم"};
    private static final int[] SUMMARY_WIDTHS = {18, 12, 12, 12, 10, 12, 10, 16};

    private XlsxBuilder() {
    }

    /** @param records كل السجلات مرتبة تصاعدياً */
    public static byte[] build(List<Record> records, Config cfg, YearMonth current) {
        Map<YearMonth, List<Record>> months = ReportBuilder.byMonth(records);
        List<String> names = new ArrayList<>();
        List<String> sheets = new ArrayList<>();

        names.add("الملخص");
        sheets.add(summarySheet(months, cfg, current));
        // أحدث شهر أولاً بعد الملخص
        List<YearMonth> keys = new ArrayList<>(months.keySet());
        java.util.Collections.reverse(keys);
        for (YearMonth ym : keys) {
            names.add(Calc.monthName(ym));
            sheets.add(monthSheet(ym, months.get(ym), cfg, current));
        }

        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bos)) {
                put(zip, "[Content_Types].xml", contentTypes(sheets.size()));
                put(zip, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                        + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                        + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                        + "</Relationships>");
                put(zip, "xl/workbook.xml", workbook(names));
                put(zip, "xl/_rels/workbook.xml.rels", workbookRels(sheets.size()));
                put(zip, "xl/styles.xml", STYLES);
                for (int i = 0; i < sheets.size(); i++) {
                    put(zip, "xl/worksheets/sheet" + (i + 1) + ".xml", sheets.get(i));
                }
            }
            return bos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /* ------------------------- الأوراق ------------------------- */

    private static String summarySheet(Map<YearMonth, List<Record>> months, Config cfg, YearMonth current) {
        Sheet sh = new Sheet(SUMMARY_WIDTHS);
        String title = "تقرير الدوام" + (cfg.employeeName.isEmpty() ? "" : " — " + cfg.employeeName);
        sh.row().text(title, S_TITLE);
        sh.row();
        sh.headerRow(SUMMARY_HEADER);
        ReportBuilder.Summary all = new ReportBuilder.Summary();
        for (Map.Entry<YearMonth, List<Record>> e : months.entrySet()) {
            ReportBuilder.Summary s = ReportBuilder.summarize(e.getValue(), cfg);
            String name = Calc.monthName(e.getKey()) + (e.getKey().equals(current) ? " (حتى الآن)" : "");
            sh.row().text(name, S_TEXT).num(s.days, S_NUM).dur(s.stay, S_DUR).dur(s.overtime, S_DUR)
                    .dur(s.shortage, S_DUR).num(s.lateDays, S_NUM).dur(s.late, S_DUR)
                    .money(s.overtimePay, S_MONEY);
            all.days += s.days;
            all.stay += s.stay;
            all.overtime += s.overtime;
            all.shortage += s.shortage;
            all.lateDays += s.lateDays;
            all.late += s.late;
            all.overtimePay += s.overtimePay;
        }
        sh.row().text("الإجمالي", S_TOTAL_TEXT).num(all.days, S_TOTAL_NUM).dur(all.stay, S_TOTAL_DUR)
                .dur(all.overtime, S_TOTAL_DUR).dur(all.shortage, S_TOTAL_DUR).num(all.lateDays, S_TOTAL_NUM)
                .dur(all.late, S_TOTAL_DUR).money(all.overtimePay, S_TOTAL_MONEY);
        if (cfg.hourlyRate() > 0) {
            sh.row();
            String days = cfg.autoPayDays()
                    ? "أجر الساعة = الراتب ÷ أيام الدوام في كل شهر ÷ ساعات الدوام (هذا الشهر: "
                    + ReportBuilder.money(cfg.hourlyRate()) + ")"
                    : "أجر الساعة: " + ReportBuilder.money(cfg.hourlyRate());
            sh.row().text(days + " • معامل الأوفر تايم: " + cfg.otRate + " • في العطل: " + cfg.holidayRate, S_TEXT);
        }
        return sh.xml(3);
    }

    private static String monthSheet(YearMonth ym, List<Record> records, Config cfg, YearMonth current) {
        Sheet sh = new Sheet(MONTH_WIDTHS);
        sh.headerRow(MONTH_HEADER);
        for (Record r : records) {
            int stay = r.stay();
            Row row = sh.row().date(r.date, S_DATE).text(Calc.dayName(r.date), S_TEXT);
            if (r.hasIn()) row.time(r.in, S_TIME); else row.text("", S_TEXT);
            if (r.hasOut()) row.time(r.out, S_TIME); else row.text("", S_TEXT);
            if (stay >= 0) {
                row.dur(stay, S_DUR).dur(r.overtime(cfg), S_DUR).dur(r.shortage(cfg), S_DUR);
            } else {
                row.text("", S_TEXT).text("", S_TEXT).text("", S_TEXT);
            }
            row.dur(r.late(cfg), S_DUR);
            if (stay >= 0) row.money(r.overtimePay(cfg), S_MONEY); else row.text("", S_TEXT);
            row.text(ReportBuilder.notes(r, cfg), S_TEXT);
        }
        ReportBuilder.Summary s = ReportBuilder.summarize(records, cfg);
        String label = ym.equals(current) ? "المجموع حتى الآن" : "مجموع الشهر";
        sh.row().text(label, S_TOTAL_TEXT).text("أيام الحضور: " + s.days, S_TOTAL_TEXT)
                .text("", S_TOTAL_TEXT).text("", S_TOTAL_TEXT)
                .dur(s.stay, S_TOTAL_DUR).dur(s.overtime, S_TOTAL_DUR).dur(s.shortage, S_TOTAL_DUR)
                .dur(s.late, S_TOTAL_DUR).money(s.overtimePay, S_TOTAL_MONEY).text("", S_TOTAL_TEXT);
        return sh.xml(1);
    }

    /* ------------------------- أدوات الورقة ------------------------- */

    private static final class Sheet {
        final int[] widths;
        final List<Row> rows = new ArrayList<>();

        Sheet(int[] widths) {
            this.widths = widths;
        }

        Row row() {
            Row r = new Row(rows.size() + 1);
            rows.add(r);
            return r;
        }

        void headerRow(String[] cells) {
            Row r = row();
            for (String c : cells) r.text(c, S_HEADER);
        }

        /** @param frozenRows عدد الصفوف المثبتة أعلى الورقة */
        String xml(int frozenRows) {
            StringBuilder sb = new StringBuilder(4096);
            sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                    .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
                    .append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
                    .append("<sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\">")
                    .append("<pane ySplit=\"").append(frozenRows).append("\" topLeftCell=\"A")
                    .append(frozenRows + 1).append("\" activePane=\"bottomLeft\" state=\"frozen\"/>")
                    .append("</sheetView></sheetViews><cols>");
            for (int i = 0; i < widths.length; i++) {
                sb.append("<col min=\"").append(i + 1).append("\" max=\"").append(i + 1)
                        .append("\" width=\"").append(widths[i]).append("\" customWidth=\"1\"/>");
            }
            sb.append("</cols><sheetData>");
            for (Row r : rows) r.xml(sb);
            sb.append("</sheetData></worksheet>");
            return sb.toString();
        }
    }

    private static final class Row {
        final int index;
        final StringBuilder cells = new StringBuilder();
        int col;

        Row(int index) {
            this.index = index;
        }

        private String ref() {
            return colName(col++) + index;
        }

        Row text(String v, int style) {
            cells.append("<c r=\"").append(ref()).append("\" s=\"").append(style).append("\" t=\"inlineStr\"><is><t>")
                    .append(esc(v)).append("</t></is></c>");
            return this;
        }

        private Row number(String v, int style) {
            cells.append("<c r=\"").append(ref()).append("\" s=\"").append(style).append("\"><v>")
                    .append(v).append("</v></c>");
            return this;
        }

        Row num(int v, int style) {
            return number(String.valueOf(v), style);
        }

        Row money(double v, int style) {
            return number(String.format(java.util.Locale.US, "%.2f", v), style);
        }

        /** مدة بالدقائق ← كسر من اليوم */
        Row dur(int minutes, int style) {
            return number(String.format(java.util.Locale.US, "%.10f", minutes / 1440.0), style);
        }

        Row time(int minute, int style) {
            return dur(minute, style);
        }

        /** التاريخ برقم Excel التسلسلي */
        Row date(LocalDate d, int style) {
            long serial = d.toEpochDay() - LocalDate.of(1899, 12, 30).toEpochDay();
            return number(String.valueOf(serial), style);
        }

        void xml(StringBuilder sb) {
            sb.append("<row r=\"").append(index).append("\">").append(cells).append("</row>");
        }
    }

    static String colName(int i) {
        StringBuilder s = new StringBuilder();
        i++;
        while (i > 0) {
            int m = (i - 1) % 26;
            s.insert(0, (char) ('A' + m));
            i = (i - 1) / 26;
        }
        return s.toString();
    }

    static String esc(String v) {
        if (v == null) return "";
        StringBuilder sb = new StringBuilder(v.length());
        for (int i = 0; i < v.length(); i++) {
            char ch = v.charAt(i);
            switch (ch) {
                case '&': sb.append("&amp;"); break;
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '"': sb.append("&quot;"); break;
                default:
                    if (ch >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') sb.append(ch);
            }
        }
        return sb.toString();
    }

    /** أسماء الأوراق: 31 حرفاً كحد أقصى وبدون رموز ممنوعة */
    static String sheetName(String n) {
        n = n.replaceAll("[\\[\\]:*?/\\\\]", "-");
        return n.length() > 31 ? n.substring(0, 31) : n;
    }

    /* ------------------------- ملفات الحزمة ------------------------- */

    private static void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String contentTypes(int sheets) {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
        for (int i = 1; i <= sheets; i++) {
            sb.append("<Override PartName=\"/xl/worksheets/sheet").append(i)
                    .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        }
        return sb.append("</Types>").toString();
    }

    private static String workbook(List<String> names) {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>");
        for (int i = 0; i < names.size(); i++) {
            sb.append("<sheet name=\"").append(esc(sheetName(names.get(i)))).append("\" sheetId=\"")
                    .append(i + 1).append("\" r:id=\"rId").append(i + 1).append("\"/>");
        }
        return sb.append("</sheets></workbook>").toString();
    }

    private static String workbookRels(int sheets) {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int i = 1; i <= sheets; i++) {
            sb.append("<Relationship Id=\"rId").append(i)
                    .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet")
                    .append(i).append(".xml\"/>");
        }
        sb.append("<Relationship Id=\"rId").append(sheets + 1)
                .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>");
        return sb.append("</Relationships>").toString();
    }

    private static final String STYLES = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
            + "<numFmts count=\"4\">"
            + "<numFmt numFmtId=\"164\" formatCode=\"yyyy-mm-dd\"/>"
            + "<numFmt numFmtId=\"165\" formatCode=\"hh:mm\"/>"
            + "<numFmt numFmtId=\"166\" formatCode=\"[h]:mm\"/>"
            + "<numFmt numFmtId=\"167\" formatCode=\"#,##0.00\"/>"
            + "</numFmts>"
            + "<fonts count=\"4\">"
            + "<font><sz val=\"11\"/><name val=\"Arial\"/></font>"
            + "<font><b/><sz val=\"11\"/><name val=\"Arial\"/></font>"
            + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Arial\"/></font>"
            + "<font><b/><sz val=\"14\"/><color rgb=\"FF0F766E\"/><name val=\"Arial\"/></font>"
            + "</fonts>"
            + "<fills count=\"4\">"
            + "<fill><patternFill patternType=\"none\"/></fill>"
            + "<fill><patternFill patternType=\"gray125\"/></fill>"
            + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF0F766E\"/><bgColor indexed=\"64\"/></patternFill></fill>"
            + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFDCFCE7\"/><bgColor indexed=\"64\"/></patternFill></fill>"
            + "</fills>"
            + "<borders count=\"2\">"
            + "<border><left/><right/><top/><bottom/><diagonal/></border>"
            + "<border><left style=\"thin\"><color rgb=\"FFD1D5DB\"/></left><right style=\"thin\"><color rgb=\"FFD1D5DB\"/></right>"
            + "<top style=\"thin\"><color rgb=\"FFD1D5DB\"/></top><bottom style=\"thin\"><color rgb=\"FFD1D5DB\"/></bottom><diagonal/></border>"
            + "</borders>"
            + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
            + "<cellXfs count=\"13\">"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"                                     // 0
            + "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>" // 1 header
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\"/>"                    // 2 text
            + "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>" // 3 date
            + "<xf numFmtId=\"165\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>" // 4 time
            + "<xf numFmtId=\"166\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>" // 5 duration
            + "<xf numFmtId=\"167\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\"/>" // 6 money
            + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>" // 7 total text
            + "<xf numFmtId=\"166\" fontId=\"1\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>" // 8 total dur
            + "<xf numFmtId=\"167\" fontId=\"1\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>" // 9 total money
            + "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"                      // 10 title
            + "<xf numFmtId=\"1\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>" // 11 number
            + "<xf numFmtId=\"1\" fontId=\"1\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>" // 12 total number
            + "</cellXfs>"
            + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
            + "</styleSheet>";
}
