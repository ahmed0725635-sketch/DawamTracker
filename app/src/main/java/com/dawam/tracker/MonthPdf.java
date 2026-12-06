package com.dawam.tracker;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** تقرير شهري بصيغة PDF (A4) جاهز للطباعة أو الإرسال */
final class MonthPdf {
    private static final int W = 595, H = 842, M = 32, ROW = 18;
    private static final int TEAL = 0xFF0F766E, TEXT = 0xFF1F2937, MUTED = 0xFF6B7280;

    private final Config cfg;
    private final YearMonth ym;
    private final boolean withPay;
    private final String[] headers;
    private final int[] widths;

    private final TextPaint title = paint(18, true, TEAL);
    private final TextPaint body = paint(9.5f, false, TEXT);
    private final TextPaint bold = paint(9.5f, true, TEXT);
    private final TextPaint white = paint(9, true, Color.WHITE);
    private final TextPaint small = paint(8, false, MUTED);
    private final TextPaint big = paint(13, true, TEAL);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private PdfDocument doc;
    private PdfDocument.Page page;
    private Canvas cv;
    private int y;
    private int pageNo;

    private MonthPdf(Config cfg, YearMonth ym) {
        this.cfg = cfg;
        this.ym = ym;
        this.withPay = cfg.hourlyRate() > 0;
        List<String> h = new ArrayList<>(Arrays.asList(
                "التاريخ", "اليوم", "الحضور", "الانصراف", "البقاء", "الأوفر تايم", "النقص", "التأخير"));
        List<Integer> w = new ArrayList<>(Arrays.asList(62, 52, 44, 48, 44, 50, 42, 42));
        if (withPay) {
            h.add("القيمة");
            w.add(52);
        }
        int used = 0;
        for (int x : w) used += x;
        h.add("ملاحظات");
        w.add(W - 2 * M - used);
        headers = h.toArray(new String[0]);
        widths = w.stream().mapToInt(Integer::intValue).toArray();
    }

    static byte[] build(List<Record> records, Config cfg, YearMonth ym) {
        return new MonthPdf(cfg, ym).render(records);
    }

    private byte[] render(List<Record> records) {
        doc = new PdfDocument();
        try {
            newPage();
            header();
            summary(ReportBuilder.summarize(records, cfg));
            tableHeader();
            int i = 0;
            for (Record r : records) {
                if (y + ROW > H - M - 20) {
                    finishPage();
                    newPage();
                    tableHeader();
                }
                row(r, i++);
            }
            if (records.isEmpty()) {
                text("لا توجد سجلات في هذا الشهر", body, M, y + 8, W - 2 * M, Layout.Alignment.ALIGN_CENTER);
            }
            finishPage();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.writeTo(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            doc.close();
        }
    }

    /* ------------------------- الأجزاء ------------------------- */

    private void newPage() {
        pageNo++;
        page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create());
        cv = page.getCanvas();
        y = M;
    }

    private void finishPage() {
        String footer = "صفحة " + pageNo + "  •  أُنشئ بواسطة تطبيق سجل الدوام في " + LocalDate.now();
        text(footer, small, M, H - M + 6, W - 2 * M, Layout.Alignment.ALIGN_CENTER);
        doc.finishPage(page);
    }

    private void header() {
        y += text("تقرير الدوام — " + Calc.monthName(ym), title, M, y, W - 2 * M, Layout.Alignment.ALIGN_NORMAL);
        if (!cfg.employeeName.isEmpty()) {
            y += 2 + text("الموظف: " + cfg.employeeName, bold, M, y + 2, W - 2 * M, Layout.Alignment.ALIGN_NORMAL);
        }
        y += 2 + text("ساعات العمل الرسمية: " + Calc.minutesToHours(cfg.workMinutes) + " ساعات يومياً"
                + (cfg.breakMinutes > 0 ? " • الاستراحة " + cfg.breakMinutes + " دقيقة (تُخصم من البقاء)" : ""),
                small, M, y + 2, W - 2 * M, Layout.Alignment.ALIGN_NORMAL);
        y += 10;
    }

    private void summary(ReportBuilder.Summary s) {
        List<String[]> boxes = new ArrayList<>();
        boxes.add(new String[]{String.valueOf(s.days), "أيام الحضور"});
        boxes.add(new String[]{Calc.dur(s.stay), "مدة البقاء"});
        boxes.add(new String[]{Calc.dur(s.overtime), "الأوفر تايم"});
        boxes.add(new String[]{Calc.dur(s.shortage), "النقص"});
        boxes.add(new String[]{Calc.dur(s.late) + " (" + s.lateDays + ")", "التأخير (أيام)"});
        if (withPay) boxes.add(new String[]{ReportBuilder.money(s.overtimePay), "قيمة الأوفر تايم (ريال)"});

        int gap = 6, h = 46;
        float bw = (W - 2 * M - gap * (boxes.size() - 1)) / (float) boxes.size();
        float right = W - M;
        fill.setColor(0xFFF1F5F4);
        for (String[] b : boxes) {
            float left = right - bw;
            cv.drawRoundRect(new RectF(left, y, right, y + h), 8, 8, fill);
            text(b[0], big, (int) left, y + 7, (int) bw, Layout.Alignment.ALIGN_CENTER);
            text(b[1], small, (int) left, y + 28, (int) bw, Layout.Alignment.ALIGN_CENTER);
            right = left - gap;
        }
        y += h + 14;
    }

    private void tableHeader() {
        fill.setColor(TEAL);
        cv.drawRect(M, y, W - M, y + ROW + 2, fill);
        cells(headers, white, y + 1, ROW);
        y += ROW + 2;
    }

    private void row(Record r, int index) {
        boolean off = !cfg.isWorkDay(r.date);
        int bg = off ? 0xFFFEF3C7 : (index % 2 == 1 ? 0xFFF3F4F6 : Color.WHITE);
        fill.setColor(bg);
        cv.drawRect(M, y, W - M, y + ROW, fill);

        int stay = r.stay();
        List<String> v = new ArrayList<>();
        v.add(r.date.toString());
        v.add(Calc.dayName(r.date));
        v.add(r.hasIn() ? Calc.time(r.in) : "—");
        v.add(r.hasOut() ? Calc.time(r.out) : "—");
        v.add(stay >= 0 ? Calc.dur(stay) : "");
        v.add(stay >= 0 ? Calc.dur(r.overtime(cfg)) : "");
        v.add(stay >= 0 ? Calc.dur(r.shortage(cfg)) : "");
        int late = r.late(cfg);
        v.add(late > 0 ? Calc.dur(late) : "");
        if (withPay) v.add(stay >= 0 ? ReportBuilder.money(r.overtimePay(cfg)) : "");
        v.add(ReportBuilder.notes(r, cfg));
        cells(v.toArray(new String[0]), body, y, ROW);
        y += ROW;
    }

    /** خلايا صف من اليمين إلى اليسار */
    private void cells(String[] values, TextPaint p, int top, int height) {
        float right = W - M;
        for (int i = 0; i < values.length; i++) {
            int w = widths[i];
            boolean notes = i == values.length - 1;
            Layout l = layout(values[i], p, w - 6, notes ? Layout.Alignment.ALIGN_NORMAL : Layout.Alignment.ALIGN_CENTER);
            cv.save();
            cv.translate(right - w + 3, top + (height - l.getHeight()) / 2f);
            l.draw(cv);
            cv.restore();
            right -= w;
        }
    }

    /* ------------------------- أدوات ------------------------- */

    /** يرسم نصاً ويعيد ارتفاعه */
    private int text(String s, TextPaint p, int left, int top, int width, Layout.Alignment align) {
        Layout l = layout(s, p, width, align);
        cv.save();
        cv.translate(left, top);
        l.draw(cv);
        cv.restore();
        return l.getHeight();
    }

    private static Layout layout(String s, TextPaint p, int width, Layout.Alignment align) {
        String t = s == null ? "" : s;
        return StaticLayout.Builder.obtain(t, 0, t.length(), p, Math.max(1, width))
                .setAlignment(align)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                .setMaxLines(1)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false)
                .build();
    }

    private static TextPaint paint(float size, boolean isBold, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size);
        p.setColor(color);
        if (isBold) p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        return p;
    }
}
