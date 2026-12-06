package com.dawam.tracker;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;

/** أدوات صغيرة لبناء الواجهات برمجياً (الإعدادات ومعالج الإعداد) بنفس تصميم الشاشة الرئيسية */
final class Ui {
    private final Activity a;

    Ui(Activity a) {
        this.a = a;
    }

    int dp(float v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    private int color(int res) {
        return a.getColor(res);
    }

    private static LinearLayout.LayoutParams wide() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    LinearLayout card(ViewGroup parent) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundResource(R.drawable.card_bg);
        l.setPadding(dp(16), dp(14), dp(16), dp(16));
        LinearLayout.LayoutParams lp = wide();
        lp.bottomMargin = dp(12);
        parent.addView(l, lp);
        return l;
    }

    /** بطاقة لها عنوان بأيقونة داخل مربع ملوّن */
    LinearLayout section(ViewGroup parent, String title, int icon, int colorRes) {
        LinearLayout c = card(parent);
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(iconBox(icon, colorRes, 36, 8, false));
        TextView t = new TextView(a);
        t.setText(title);
        t.setTextSize(17);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(color(R.color.text));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMarginStart(dp(12));
        row.addView(t, lp);
        c.addView(row, wide());
        return c;
    }

    /** أيقونة بيضاء داخل مربع (أو دائرة) ملوّن */
    ImageView iconBox(int icon, int colorRes, int sizeDp, int padDp, boolean round) {
        ImageView iv = new ImageView(a);
        iv.setImageResource(icon);
        iv.setImageTintList(ColorStateList.valueOf(color(R.color.on_tile)));
        iv.setBackgroundResource(round ? R.drawable.circle_bg : R.drawable.tile_bg);
        iv.setBackgroundTintList(ColorStateList.valueOf(color(colorRes)));
        iv.setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp));
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return iv;
    }

    /** رأس خطوة في معالج الإعداد: دائرة ملوّنة بأيقونة كبيرة وعنوان */
    void hero(ViewGroup p, int icon, int colorRes, String title) {
        ImageView iv = iconBox(icon, colorRes, 76, 18, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(76), dp(76));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(8);
        p.addView(iv, lp);
        TextView t = heading(p, title);
        t.setGravity(Gravity.CENTER);
        ((LinearLayout.LayoutParams) t.getLayoutParams()).topMargin = dp(14);
    }

    TextView title(ViewGroup p, String s) {
        TextView t = text(p, s, 17, R.color.text);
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
        ((LinearLayout.LayoutParams) t.getLayoutParams()).topMargin = dp(14);
        return t;
    }

    TextView body(ViewGroup p, String s) {
        TextView t = text(p, s, 15, R.color.text);
        t.setLineSpacing(dp(4), 1f);
        ((LinearLayout.LayoutParams) t.getLayoutParams()).topMargin = dp(6);
        return t;
    }

    TextView text(ViewGroup p, String s, float sp, int colorRes) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color(colorRes));
        p.addView(t, wide());
        return t;
    }

    EditText edit(ViewGroup p, String value, int inputType, String hint) {
        EditText e = new EditText(a, null, 0, R.style.Field);
        e.setText(value);
        e.setInputType(inputType);
        e.setHint(hint);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        // تأكيد أن الحقل قابل للكتابة مهما كان النمط
        e.setFocusable(true);
        e.setFocusableInTouchMode(true);
        e.setClickable(true);
        e.setLongClickable(true);
        e.setEnabled(true);
        LinearLayout.LayoutParams lp = wide();
        lp.topMargin = dp(6);
        p.addView(e, lp);
        return e;
    }

    /**
     * حقل رقمي يقبل الأرقام الإنجليزية والعربية معاً، لأن لوحة المفاتيح في الجوال العربي
     * قد ترسل أيّاً منهما (القيمة تُحوَّل عند الحفظ بـ Calc.westernDigits).
     */
    EditText number(ViewGroup p, String value, boolean decimal) {
        int type = InputType.TYPE_CLASS_NUMBER | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0);
        EditText e = edit(p, value, type, "");
        e.setKeyListener(android.text.method.DigitsKeyListener.getInstance(
                decimal ? "0123456789٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹.,٫" : "0123456789٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹"));
        e.setRawInputType(type); // إبقاء لوحة الأرقام
        return e;
    }

    Button primary(ViewGroup p, String s, View.OnClickListener l) {
        return button(p, s, l, R.style.PrimaryButton);
    }

    Button secondary(ViewGroup p, String s, View.OnClickListener l) {
        return button(p, s, l, R.style.SecondaryButton);
    }

    /** زر بلا ارتفاع ثابت: يكبر مع النص فلا يُقص */
    Button newButton(String s, int style) {
        Button b = new Button(a, null, 0, style);
        b.setText(s);
        return b;
    }

    private Button button(ViewGroup p, String s, View.OnClickListener l, int style) {
        Button b = newButton(s, style);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = wide();
        lp.topMargin = dp(10);
        p.addView(b, lp);
        return b;
    }

    Switch toggle(ViewGroup p, String s, boolean checked) {
        Switch sw = new Switch(a);
        sw.setText(s);
        sw.setTextSize(15);
        sw.setTextColor(color(R.color.text));
        sw.setChecked(checked);
        sw.setPadding(0, dp(8), 0, dp(8));
        sw.setSwitchPadding(dp(12));
        LinearLayout.LayoutParams lp = wide();
        lp.topMargin = dp(8);
        p.addView(sw, lp);
        return sw;
    }

    /** خيارات بشكل بطاقات صغيرة قابلة للاختيار */
    RadioGroup radios(ViewGroup p, String[] options, int selected) {
        RadioGroup g = new RadioGroup(a);
        for (int i = 0; i < options.length; i++) {
            RadioButton rb = new RadioButton(a);
            rb.setId(View.generateViewId());
            rb.setText(options[i]);
            rb.setTextSize(15);
            rb.setTextColor(color(R.color.text));
            rb.setBackgroundResource(R.drawable.option_bg);
            rb.setPadding(dp(8), dp(10), dp(12), dp(10));
            rb.setTag(i);
            RadioGroup.LayoutParams lp = new RadioGroup.LayoutParams(-1, -2);
            lp.topMargin = dp(8);
            g.addView(rb, lp);
            if (i == selected) g.check(rb.getId());
        }
        LinearLayout.LayoutParams lp = wide();
        lp.topMargin = dp(2);
        p.addView(g, lp);
        return g;
    }

    static int selectedIndex(RadioGroup g) {
        View v = g.findViewById(g.getCheckedRadioButtonId());
        return v == null ? 0 : (Integer) v.getTag();
    }

    /** أيام الأسبوع كأزرار صغيرة متجاورة (4 ثم 3) */
    CheckBox[] dayChips(ViewGroup p, String[] names, boolean[] checked) {
        CheckBox[] boxes = new CheckBox[names.length];
        LinearLayout row = null;
        for (int i = 0; i < names.length; i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = wide();
                rlp.topMargin = dp(8);
                p.addView(row, rlp);
            }
            CheckBox cb = new CheckBox(a);
            cb.setButtonDrawable(null);
            cb.setBackgroundResource(R.drawable.option_bg);
            cb.setText(names[i]);
            cb.setGravity(Gravity.CENTER);
            cb.setTextColor(new ColorStateList(
                    new int[][]{{android.R.attr.state_checked}, {}},
                    new int[]{color(R.color.primary), color(R.color.muted)}));
            cb.setTypeface(Typeface.DEFAULT_BOLD);
            cb.setMaxLines(1);
            cb.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, TypedValue.COMPLEX_UNIT_SP);
            cb.setPadding(dp(4), dp(10), dp(4), dp(10));
            cb.setChecked(checked[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1);
            if (i % 4 != 0) lp.setMarginStart(dp(6));
            row.addView(cb, lp);
            boxes[i] = cb;
        }
        // خانة فارغة لتبقى الأزرار متساوية في الصف الأخير
        int rest = (4 - names.length % 4) % 4;
        for (int i = 0; i < rest && row != null; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1);
            lp.setMarginStart(dp(6));
            row.addView(new View(a), lp);
        }
        return boxes;
    }

    /** صف: عنوان + زر وقت. القيمة في holder[index] */
    Button timeRow(ViewGroup p, String label, int[] holder, int index) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextSize(15);
        t.setTextColor(color(R.color.text));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1);
        tlp.setMarginEnd(dp(10));
        row.addView(t, tlp);
        Button b = newButton(Calc.time(holder[index]), R.style.SecondaryButton);
        b.setTextSize(16);
        b.setMinWidth(dp(92));
        b.setMinHeight(dp(44));
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setOnClickListener(v -> new TimePickerDialog(a, (tp, h, m) -> {
            holder[index] = h * 60 + m;
            b.setText(Calc.time(holder[index]));
        }, holder[index] / 60, holder[index] % 60, true).show());
        row.addView(b, new LinearLayout.LayoutParams(-2, -2));
        p.addView(row, wide());
        return b;
    }

    /** صف حالة: علامة ✓ خضراء أو ✗ رمادية، مع زر إجراء إذا لم يكتمل */
    void statusRow(ViewGroup p, boolean ok, String label, String action, View.OnClickListener l) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.card_bg);
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams blp = wide();
        blp.topMargin = dp(12);
        p.addView(box, blp);

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(iconBox(ok ? R.drawable.ic_check : R.drawable.ic_close,
                ok ? R.color.t_green : R.color.t_slate, 30, 6, true));
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(color(ok ? R.color.ok : R.color.text));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMarginStart(dp(12));
        row.addView(t, lp);
        box.addView(row, wide());
        if (!ok && action != null) secondary(box, action, l);
    }
}
