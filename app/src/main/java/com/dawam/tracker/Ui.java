package com.dawam.tracker;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;

/** أدوات صغيرة لبناء الواجهات برمجياً (الإعدادات ومعالج الإعداد) */
final class Ui {
    private final Activity a;

    Ui(Activity a) {
        this.a = a;
    }

    int dp(float v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    LinearLayout column(ViewGroup parent) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        parent.addView(l, new LinearLayout.LayoutParams(-1, -2));
        return l;
    }

    LinearLayout card(ViewGroup parent) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundResource(R.drawable.card_bg);
        l.setElevation(dp(2));
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        parent.addView(l, lp);
        return l;
    }

    TextView title(ViewGroup p, String s) {
        TextView t = text(p, s, 17, R.color.primary);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    TextView heading(ViewGroup p, String s) {
        TextView t = text(p, s, 22, R.color.text);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    TextView label(ViewGroup p, String s) {
        TextView t = text(p, s, 13, R.color.muted);
        ((LinearLayout.LayoutParams) t.getLayoutParams()).topMargin = dp(10);
        return t;
    }

    TextView body(ViewGroup p, String s) {
        TextView t = text(p, s, 15, R.color.text);
        t.setLineSpacing(dp(3), 1f);
        return t;
    }

    TextView text(ViewGroup p, String s, float sp, int colorRes) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(a.getColor(colorRes));
        p.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    EditText edit(ViewGroup p, String value, int inputType, String hint) {
        EditText e = new EditText(a);
        e.setText(value);
        e.setInputType(inputType);
        e.setHint(hint);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        p.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    EditText number(ViewGroup p, String value, boolean decimal) {
        return edit(p, value, InputType.TYPE_CLASS_NUMBER
                | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0), "");
    }

    Button primary(ViewGroup p, String s, View.OnClickListener l) {
        return button(p, s, l, R.style.PrimaryButton, 52);
    }

    Button secondary(ViewGroup p, String s, View.OnClickListener l) {
        return button(p, s, l, R.style.SecondaryButton, 48);
    }

    private Button button(ViewGroup p, String s, View.OnClickListener l, int style, int heightDp) {
        Button b = new Button(a, null, 0, style);
        b.setText(s);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(heightDp));
        lp.topMargin = dp(8);
        p.addView(b, lp);
        return b;
    }

    Switch toggle(ViewGroup p, String s, boolean checked) {
        Switch sw = new Switch(a);
        sw.setText(s);
        sw.setTextSize(15);
        sw.setTextColor(a.getColor(R.color.text));
        sw.setChecked(checked);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        p.addView(sw, lp);
        return sw;
    }

    CheckBox check(ViewGroup p, String s, boolean checked) {
        CheckBox cb = new CheckBox(a);
        cb.setText(s);
        cb.setTextSize(15);
        cb.setChecked(checked);
        p.addView(cb, new LinearLayout.LayoutParams(-1, -2));
        return cb;
    }

    RadioGroup radios(ViewGroup p, String[] options, int selected) {
        RadioGroup g = new RadioGroup(a);
        for (int i = 0; i < options.length; i++) {
            RadioButton rb = new RadioButton(a);
            rb.setId(View.generateViewId());
            rb.setText(options[i]);
            rb.setTextSize(15);
            rb.setTag(i);
            g.addView(rb);
            if (i == selected) g.check(rb.getId());
        }
        p.addView(g, new LinearLayout.LayoutParams(-1, -2));
        return g;
    }

    static int selectedIndex(RadioGroup g) {
        View v = g.findViewById(g.getCheckedRadioButtonId());
        return v == null ? 0 : (Integer) v.getTag();
    }

    /** صف: عنوان + زر وقت. القيمة في holder[index] */
    Button timeRow(ViewGroup p, String label, int[] holder, int index) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextSize(15);
        t.setTextColor(a.getColor(R.color.text));
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        Button b = new Button(a, null, 0, R.style.SecondaryButton);
        b.setText(Calc.time(holder[index]));
        b.setOnClickListener(v -> new TimePickerDialog(a, (tp, h, m) -> {
            holder[index] = h * 60 + m;
            b.setText(Calc.time(holder[index]));
        }, holder[index] / 60, holder[index] % 60, true).show());
        row.addView(b, new LinearLayout.LayoutParams(dp(96), dp(44)));
        p.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return b;
    }

    /** صف حالة: ✓ أو ✗ مع زر إجراء إذا لم يكتمل */
    void statusRow(ViewGroup p, boolean ok, String label, String action, View.OnClickListener l) {
        TextView t = text(p, (ok ? "✓  " : "✗  ") + label, 15, ok ? R.color.ok : R.color.text);
        ((LinearLayout.LayoutParams) t.getLayoutParams()).topMargin = dp(12);
        if (!ok && action != null) secondary(p, action, l);
    }
}
