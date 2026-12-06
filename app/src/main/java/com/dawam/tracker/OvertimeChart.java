package com.dawam.tracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.time.YearMonth;
import java.util.List;

/**
 * رسم بياني يومي للشهر: عمود أخضر للأوفر تايم فوق الخط، وأحمر للنقص تحته.
 * اليوم الأول على اليمين (من اليمين لليسار).
 */
public class OvertimeChart extends View {
    private final Paint ot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axis = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int[] overtime = new int[0];
    private int[] shortage = new int[0];
    private int maxValue = 60;
    private final float density;

    public OvertimeChart(Context c, AttributeSet attrs) {
        super(c, attrs);
        density = c.getResources().getDisplayMetrics().density;
        ot.setColor(c.getColor(R.color.ok));
        sh.setColor(c.getColor(R.color.bad));
        axis.setColor(c.getColor(R.color.divider));
        axis.setStrokeWidth(dp(1));
        label.setColor(c.getColor(R.color.muted));
        label.setTextSize(dp(10));
        label.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(YearMonth ym, List<Record> records, Config cfg) {
        int days = ym.lengthOfMonth();
        overtime = new int[days];
        shortage = new int[days];
        maxValue = 60;
        for (Record r : records) {
            if (r.stay() < 0) continue;
            int i = r.date.getDayOfMonth() - 1;
            overtime[i] = r.overtime(cfg);
            shortage[i] = r.shortage(cfg);
            maxValue = Math.max(maxValue, Math.max(overtime[i], shortage[i]));
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int n = overtime.length;
        if (n == 0) return;
        float labelH = dp(14);
        float top = dp(4), bottom = getHeight() - labelH;
        // ثلثا الارتفاع للأوفر تايم وثلث للنقص
        float base = top + (bottom - top) * 2f / 3f;
        float upH = base - top, downH = bottom - base;
        float slot = (float) getWidth() / n;
        float bar = Math.max(dp(2), slot * 0.6f);

        for (int i = 0; i < n; i++) {
            float cx = getWidth() - slot * (i + 0.5f);
            if (overtime[i] > 0) {
                float h = Math.max(dp(2), upH * overtime[i] / maxValue);
                rect.set(cx - bar / 2, base - h, cx + bar / 2, base);
                canvas.drawRoundRect(rect, dp(2), dp(2), ot);
            }
            if (shortage[i] > 0) {
                float h = Math.max(dp(2), downH * shortage[i] / maxValue);
                rect.set(cx - bar / 2, base, cx + bar / 2, base + h);
                canvas.drawRoundRect(rect, dp(2), dp(2), sh);
            }
            int day = i + 1;
            if (day == 1 || day % 5 == 0) {
                canvas.drawText(String.valueOf(day), cx, getHeight() - dp(2), label);
            }
        }
        canvas.drawLine(0, base, getWidth(), base, axis);
    }

    private float dp(float v) {
        return v * density;
    }
}
