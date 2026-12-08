package com.dawam.budget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** رسوم بسيطة: حلقة توزيع الفئات، وأعمدة الدخل مقابل الصرف */
final class Charts {
    private Charts() {
    }

    /** حلقة نسب الفئات مع المجموع في المنتصف */
    static final class Donut extends View {
        private final float[] values;
        private final int[] colors;
        private final String top, bottom;
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Donut(Context c, float[] values, int[] colors, String top, String bottom) {
            super(c);
            this.values = values;
            this.colors = colors;
            this.top = top;
            this.bottom = bottom;
            float d = c.getResources().getDisplayMetrics().density;
            arc.setStyle(Paint.Style.STROKE);
            arc.setStrokeWidth(22 * d);
            big.setTextAlign(Paint.Align.CENTER);
            big.setTypeface(Typeface.DEFAULT_BOLD);
            big.setTextSize(20 * d * c.getResources().getConfiguration().fontScale);
            big.setColor(c.getColor(R.color.text));
            small.setTextAlign(Paint.Align.CENTER);
            small.setTextSize(12 * d * c.getResources().getConfiguration().fontScale);
            small.setColor(c.getColor(R.color.muted));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setContentDescription(bottom + " " + top);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float sw = arc.getStrokeWidth();
            float size = Math.min(getWidth(), getHeight()) - sw - 2;
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            r.set(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2);
            float total = 0;
            for (float v : values) total += v;
            if (total <= 0) {
                arc.setColor(getContext().getColor(R.color.divider));
                cv.drawArc(r, 0, 360, false, arc);
            } else {
                float start = -90;
                float gap = values.length > 1 ? 1.6f : 0;
                for (int i = 0; i < values.length; i++) {
                    float sweep = values[i] / total * 360f;
                    if (sweep <= 0) continue;
                    arc.setColor(colors[i]);
                    cv.drawArc(r, start + gap / 2, Math.max(0.5f, sweep - gap), false, arc);
                    start += sweep;
                }
            }
            cv.drawText(top, cx, cy + big.getTextSize() * 0.15f, big);
            cv.drawText(bottom, cx, cy + big.getTextSize() * 0.15f + small.getTextSize() * 1.5f, small);
        }
    }

    /** أعمدة متجاورة لكل دورة: الدخل والصرف */
    static final class Bars extends View {
        private final String[] labels;
        private final float[] income, spent;
        private final int incomeColor, spentColor;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint grid = new Paint();
        private final float d;
        private final RectF r = new RectF();

        Bars(Context c, String[] labels, float[] income, float[] spent) {
            super(c);
            this.labels = labels;
            this.income = income;
            this.spent = spent;
            d = c.getResources().getDisplayMetrics().density;
            incomeColor = c.getColor(R.color.t_green);
            spentColor = c.getColor(R.color.t_orange);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTextSize(11 * d * c.getResources().getConfiguration().fontScale);
            text.setColor(c.getColor(R.color.muted));
            grid.setColor(c.getColor(R.color.divider));
            grid.setStrokeWidth(Math.max(1, d));
            setContentDescription("الدخل والصرف لآخر الدورات");
        }

        @Override
        protected void onDraw(Canvas cv) {
            int n = labels.length;
            if (n == 0) return;
            float max = 1;
            for (int i = 0; i < n; i++) max = Math.max(max, Math.max(income[i], spent[i]));
            float bottom = getHeight() - text.getTextSize() * 1.8f;
            float topPad = 6 * d;
            float h = bottom - topPad;
            cv.drawLine(0, bottom, getWidth(), bottom, grid);
            cv.drawLine(0, topPad + h / 2, getWidth(), topPad + h / 2, grid);
            float slot = getWidth() / (float) n;
            float bw = Math.min(16 * d, slot * 0.3f);
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            for (int i = 0; i < n; i++) {
                // الأحدث في جهة البداية (اليمين في العربية)
                int pos = rtl ? n - 1 - i : i;
                float cx = slot * pos + slot / 2;
                float hi = income[i] / max * h, hs = spent[i] / max * h;
                float rad = 4 * d;
                p.setColor(incomeColor);
                r.set(cx - bw - 1.5f * d, bottom - hi, cx - 1.5f * d, bottom);
                cv.drawRoundRect(r, rad, rad, p);
                p.setColor(spentColor);
                r.set(cx + 1.5f * d, bottom - hs, cx + bw + 1.5f * d, bottom);
                cv.drawRoundRect(r, rad, rad, p);
                cv.drawText(labels[i], cx, getHeight() - text.getTextSize() * 0.4f, text);
            }
        }
    }
}
