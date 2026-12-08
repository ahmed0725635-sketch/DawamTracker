package com.dawam.budget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** تقرير دورة راتب بصيغة PDF (A4): الملخص، الصرف حسب الفئة، والحركات */
final class CyclePdf {
    private static final int W = 595, H = 842, M = 32, ROW = 18;
    private static final int BLUE = 0xFF2F74D0, TEXT = 0xFF1F2937, MUTED = 0xFF6B7280;
    private static final int[] TX_W = {70, 40, 100, 0, 70};

    private final Data d;
    private final Cycle cycle;
    private final TextPaint title = paint(18, true, BLUE);
    private final TextPaint body = paint(9.5f, false, TEXT);
    private final TextPaint bold = paint(10, true, TEXT);
    private final TextPaint white = paint(9, true, Color.WHITE);
    private final TextPaint small = paint(8, false, MUTED);
    private final TextPaint big = paint(13, true, BLUE);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private PdfDocument doc;
    private PdfDocument.Page page;
    private Canvas cv;
    private int y, pageNo;

    private CyclePdf(Data d, Cycle cycle) {
        this.d = d;
        this.cycle = cycle;
    }

    static Uri write(Context c, Cycle cy) {
        try {
            byte[] pdf = new CyclePdf(Store.get(c), cy).render();
            return Files.write(c, "Mizanyati-" + cy.month + ".pdf", "application/pdf", pdf);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private byte[] render() {
        doc = new PdfDocument();
        try {
            Budget b = d.budget(cycle);
            newPage();
            y += text("ميزانيتي — " + cycle.label(), title, M, y, W - 2 * M, Layout.Alignment.ALIGN_NORMAL);
            y += 4 + text("الدورة من " + cycle.start + " إلى " + cycle.end, small, M, y + 4, W - 2 * M,
                    Layout.Alignment.ALIGN_NORMAL);
            y += 12;
            boxes(new String[][]{{Money.fmt(b.income()), "الدخل"}, {Money.fmt(b.commitments), "الالتزامات"},
                    {Money.fmt(b.spent), "المصاريف"}, {Money.fmt(b.saved), "الادخار"},
                    {Money.fmt(b.remaining()), "المتبقي"}});
            StringBuilder inc = new StringBuilder("الراتب " + Money.fmt(b.salary));
            if (b.overtime > 0) inc.append(" • أوفر تايم ").append(Ar.monthName(b.overtimeMonth)).append(" ")
                    .append(Money.fmt(b.overtime));
            if (b.jamiyaPayout > 0) inc.append(" • استلام جمعية ").append(Money.fmt(b.jamiyaPayout));
            if (b.extraIncome > 0) inc.append(" • دخل إضافي ").append(Money.fmt(b.extraIncome));
            y += text(inc.toString(), body, M, y, W - 2 * M, Layout.Alignment.ALIGN_NORMAL) + 14;

            y += text("الصرف حسب الفئة", bold, M, y, W - 2 * M, Layout.Alignment.ALIGN_NORMAL) + 6;
            int[] cw = {160, 90, 90, 70, W - 2 * M - 410};
            header(new String[]{"الفئة", "المصروف", "الميزانية", "النسبة", ""}, cw);
            int i = 0;
            for (Budget.CatState s : b.byCategorySorted()) {
                row(new String[]{s.category.name, Money.fmt(s.spent), s.budget() > 0 ? Money.fmt(s.budget()) : "—",
                        b.spent > 0 ? Math.round(s.spent / b.spent * 100) + "%" : "", ""}, cw, i++);
            }
            y += 16;

            int[] tw = TX_W.clone();
            tw[3] = W - 2 * M - (tw[0] + tw[1] + tw[2] + tw[4]);
            List<Txn> txns = d.txnsIn(cycle);
            y += text("الحركات (" + txns.size() + ")", bold, M, y, W - 2 * M, Layout.Alignment.ALIGN_NORMAL) + 6;
            String[] th = {"التاريخ", "الوقت", "الفئة", "الوصف", "المبلغ"};
            header(th, tw);
            i = 0;
            for (Txn t : txns) {
                if (y + ROW > H - M - 20) {
                    finishPage();
                    newPage();
                    header(th, tw);
                }
                String cat = t.type == Txn.EXPENSE ? d.category(t.category).name : t.type == Txn.SAVING ? "ادخار" : "دخل";
                row(new String[]{t.date().toString(), String.format(Locale.US, "%02d:%02d", t.dateTime().getHour(),
                        t.dateTime().getMinute()), cat, t.note,
                        (t.type == Txn.INCOME ? "+" : "") + Money.fmt(t.amount)}, tw, i++);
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

    private void newPage() {
        pageNo++;
        page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create());
        cv = page.getCanvas();
        y = M;
    }

    private void finishPage() {
        text("صفحة " + pageNo + "  •  أُنشئ بواسطة تطبيق ميزانيتي في " + LocalDate.now(), small, M, H - M + 6,
                W - 2 * M, Layout.Alignment.ALIGN_CENTER);
        doc.finishPage(page);
    }

    private void boxes(String[][] boxes) {
        int gap = 6, h = 46;
        float bw = (W - 2 * M - gap * (boxes.length - 1)) / (float) boxes.length;
        float right = W - M;
        fill.setColor(0xFFEDF3FC);
        for (String[] b : boxes) {
            float left = right - bw;
            cv.drawRoundRect(new RectF(left, y, right, y + h), 8, 8, fill);
            text(b[0], big, (int) left, y + 7, (int) bw, Layout.Alignment.ALIGN_CENTER);
            text(b[1], small, (int) left, y + 28, (int) bw, Layout.Alignment.ALIGN_CENTER);
            right = left - gap;
        }
        y += h + 10;
    }

    private void header(String[] cells, int[] widths) {
        fill.setColor(BLUE);
        cv.drawRect(M, y, W - M, y + ROW + 2, fill);
        cells(cells, widths, white, y + 1);
        y += ROW + 2;
    }

    private void row(String[] cells, int[] widths, int index) {
        fill.setColor(index % 2 == 1 ? 0xFFF3F4F6 : Color.WHITE);
        cv.drawRect(M, y, W - M, y + ROW, fill);
        cells(cells, widths, body, y);
        y += ROW;
    }

    private void cells(String[] values, int[] widths, TextPaint p, int top) {
        float right = W - M;
        for (int i = 0; i < values.length; i++) {
            int w = widths[i];
            Layout l = layout(values[i], p, w - 6, Layout.Alignment.ALIGN_CENTER);
            cv.save();
            cv.translate(right - w + 3, top + (ROW - l.getHeight()) / 2f);
            l.draw(cv);
            cv.restore();
            right -= w;
        }
    }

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
