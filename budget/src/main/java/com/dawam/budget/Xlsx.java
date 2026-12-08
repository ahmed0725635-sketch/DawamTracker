package com.dawam.budget;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** كاتب ملفات Excel (xlsx) بسيط بلا مكتبات: أوراق من اليمين لليسار، ومبالغ وتواريخ حقيقية */
public final class Xlsx {
    public static final int HEADER = 1, TEXT = 2, DATE = 3, MONEY = 4, TOTAL_TEXT = 5, TOTAL_MONEY = 6,
            TITLE = 7, NUM = 8, PERCENT = 9, RED_MONEY = 10, GREEN_MONEY = 11;

    private final List<String> names = new ArrayList<>();
    private final List<Sheet> sheets = new ArrayList<>();

    public Sheet sheet(String name, int[] widths, int frozenRows) {
        Sheet s = new Sheet(widths, frozenRows);
        names.add(name);
        sheets.add(s);
        return s;
    }

    public static final class Sheet {
        final int[] widths;
        final int frozen;
        final List<Row> rows = new ArrayList<>();

        Sheet(int[] widths, int frozen) {
            this.widths = widths;
            this.frozen = frozen;
        }

        public Row row() {
            Row r = new Row(rows.size() + 1);
            rows.add(r);
            return r;
        }

        public void header(String... cells) {
            Row r = row();
            for (String c : cells) r.text(c, HEADER);
        }

        String xml() {
            StringBuilder sb = new StringBuilder(4096);
            sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                    .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
                    .append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
                    .append("<sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\">");
            if (frozen > 0) {
                sb.append("<pane ySplit=\"").append(frozen).append("\" topLeftCell=\"A").append(frozen + 1)
                        .append("\" activePane=\"bottomLeft\" state=\"frozen\"/>");
            }
            sb.append("</sheetView></sheetViews><cols>");
            for (int i = 0; i < widths.length; i++) {
                sb.append("<col min=\"").append(i + 1).append("\" max=\"").append(i + 1)
                        .append("\" width=\"").append(widths[i]).append("\" customWidth=\"1\"/>");
            }
            sb.append("</cols><sheetData>");
            for (Row r : rows) sb.append("<row r=\"").append(r.index).append("\">").append(r.cells).append("</row>");
            return sb.append("</sheetData></worksheet>").toString();
        }
    }

    public static final class Row {
        final int index;
        final StringBuilder cells = new StringBuilder();
        int col;

        Row(int index) {
            this.index = index;
        }

        private String ref() {
            return colName(col++) + index;
        }

        public Row text(String v, int style) {
            cells.append("<c r=\"").append(ref()).append("\" s=\"").append(style).append("\" t=\"inlineStr\"><is><t>")
                    .append(esc(v)).append("</t></is></c>");
            return this;
        }

        private Row number(String v, int style) {
            cells.append("<c r=\"").append(ref()).append("\" s=\"").append(style).append("\"><v>").append(v)
                    .append("</v></c>");
            return this;
        }

        public Row num(long v, int style) {
            return number(String.valueOf(v), style);
        }

        public Row money(double v, int style) {
            return number(String.format(Locale.US, "%.2f", v), style);
        }

        public Row ratio(double v) {
            return number(String.format(Locale.US, "%.4f", v), PERCENT);
        }

        public Row date(LocalDate d, int style) {
            return number(String.valueOf(d.toEpochDay() - LocalDate.of(1899, 12, 30).toEpochDay()), style);
        }

        public Row blank(int style) {
            return text("", style);
        }
    }

    public byte[] build() {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bos)) {
                put(zip, "[Content_Types].xml", contentTypes(sheets.size()));
                put(zip, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                        + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                        + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                        + "</Relationships>");
                put(zip, "xl/workbook.xml", workbook());
                put(zip, "xl/_rels/workbook.xml.rels", workbookRels(sheets.size()));
                put(zip, "xl/styles.xml", STYLES);
                for (int i = 0; i < sheets.size(); i++) {
                    put(zip, "xl/worksheets/sheet" + (i + 1) + ".xml", sheets.get(i).xml());
                }
            }
            return bos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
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

    static String sheetName(String n) {
        n = n.replaceAll("[\\[\\]:*?/\\\\]", "-");
        return n.length() > 31 ? n.substring(0, 31) : n;
    }

    private static void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String contentTypes(int n) {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
        for (int i = 1; i <= n; i++) {
            sb.append("<Override PartName=\"/xl/worksheets/sheet").append(i)
                    .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        }
        return sb.append("</Types>").toString();
    }

    private String workbook() {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>");
        List<String> used = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            String n = sheetName(names.get(i));
            String base = n;
            for (int k = 2; used.contains(n); k++) n = sheetName(base + " " + k);
            used.add(n);
            sb.append("<sheet name=\"").append(esc(n)).append("\" sheetId=\"").append(i + 1)
                    .append("\" r:id=\"rId").append(i + 1).append("\"/>");
        }
        return sb.append("</sheets></workbook>").toString();
    }

    private static String workbookRels(int n) {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int i = 1; i <= n; i++) {
            sb.append("<Relationship Id=\"rId").append(i)
                    .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet")
                    .append(i).append(".xml\"/>");
        }
        sb.append("<Relationship Id=\"rId").append(n + 1)
                .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>");
        return sb.append("</Relationships>").toString();
    }

    private static final String B = "borderId=\"1\" xfId=\"0\" applyBorder=\"1\"";
    private static final String STYLES = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
            + "<numFmts count=\"3\">"
            + "<numFmt numFmtId=\"164\" formatCode=\"yyyy-mm-dd\"/>"
            + "<numFmt numFmtId=\"165\" formatCode=\"#,##0.00\"/>"
            + "<numFmt numFmtId=\"166\" formatCode=\"0%\"/>"
            + "</numFmts>"
            + "<fonts count=\"6\">"
            + "<font><sz val=\"11\"/><name val=\"Arial\"/></font>"
            + "<font><b/><sz val=\"11\"/><name val=\"Arial\"/></font>"
            + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Arial\"/></font>"
            + "<font><b/><sz val=\"14\"/><color rgb=\"FF2F74D0\"/><name val=\"Arial\"/></font>"
            + "<font><sz val=\"11\"/><color rgb=\"FFD04040\"/><name val=\"Arial\"/></font>"
            + "<font><sz val=\"11\"/><color rgb=\"FF1C9358\"/><name val=\"Arial\"/></font>"
            + "</fonts>"
            + "<fills count=\"4\">"
            + "<fill><patternFill patternType=\"none\"/></fill>"
            + "<fill><patternFill patternType=\"gray125\"/></fill>"
            + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF2F74D0\"/><bgColor indexed=\"64\"/></patternFill></fill>"
            + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFE2ECFA\"/><bgColor indexed=\"64\"/></patternFill></fill>"
            + "</fills>"
            + "<borders count=\"2\">"
            + "<border><left/><right/><top/><bottom/><diagonal/></border>"
            + "<border><left style=\"thin\"><color rgb=\"FFD1D5DB\"/></left><right style=\"thin\"><color rgb=\"FFD1D5DB\"/></right>"
            + "<top style=\"thin\"><color rgb=\"FFD1D5DB\"/></top><bottom style=\"thin\"><color rgb=\"FFD1D5DB\"/></bottom><diagonal/></border>"
            + "</borders>"
            + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
            + "<cellXfs count=\"12\">"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
            + "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"2\" " + B + " applyFont=\"1\" applyFill=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" " + B + "/>"
            + "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" " + B + " applyNumberFormat=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>"
            + "<xf numFmtId=\"165\" fontId=\"0\" fillId=\"0\" " + B + " applyNumberFormat=\"1\"/>"
            + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"3\" " + B + " applyFont=\"1\" applyFill=\"1\"/>"
            + "<xf numFmtId=\"165\" fontId=\"1\" fillId=\"3\" " + B + " applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\"/>"
            + "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"
            + "<xf numFmtId=\"1\" fontId=\"0\" fillId=\"0\" " + B + " applyNumberFormat=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>"
            + "<xf numFmtId=\"166\" fontId=\"0\" fillId=\"0\" " + B + " applyNumberFormat=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>"
            + "<xf numFmtId=\"165\" fontId=\"4\" fillId=\"0\" " + B + " applyNumberFormat=\"1\" applyFont=\"1\"/>"
            + "<xf numFmtId=\"165\" fontId=\"5\" fillId=\"0\" " + B + " applyNumberFormat=\"1\" applyFont=\"1\"/>"
            + "</cellXfs>"
            + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
            + "</styleSheet>";
}
