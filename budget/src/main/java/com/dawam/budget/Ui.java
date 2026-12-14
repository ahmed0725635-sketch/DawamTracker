package com.dawam.budget;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.time.LocalDate;

/** بناء الواجهات برمجياً بتصميم مربعات ملوّنة (مثل الشاشة الرئيسية في «سجل الدوام») */
final class Ui {
    final Activity a;

    Ui(Activity a) {
        this.a = a;
    }

    int dp(float v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    int color(int res) {
        return a.getColor(res);
    }

    static LinearLayout.LayoutParams wide() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    /** صفحة قابلة للتمرير؛ يُعاد العمود الذي تُضاف إليه العناصر */
    LinearLayout page() {
        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        sv.setBackgroundColor(color(R.color.bg));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), dp(14), dp(14), dp(24));
        sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
        a.setContentView(sv);
        return col;
    }

    LinearLayout column(ViewGroup parent) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        parent.addView(l, wide());
        return l;
    }

    LinearLayout row(ViewGroup parent) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(l, wide());
        return l;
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

    /** بطاقة لها عنوان بأيقونة داخل مربع ملوّن، مع زر نصي اختياري في الطرف */
    LinearLayout section(ViewGroup parent, String title, int icon, int colorRes) {
        return section(parent, title, icon, colorRes, null, null);
    }

    LinearLayout section(ViewGroup parent, String title, int icon, int colorRes, String action, View.OnClickListener l) {
        LinearLayout c = card(parent);
        LinearLayout row = row(c);
        row.addView(iconBox(icon, colorRes, 36, 8, false));
        TextView t = new TextView(a);
        t.setText(title);
        t.setTextSize(17);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(color(R.color.text));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMarginStart(dp(12));
        row.addView(t, lp);
        if (action != null) {
            TextView b = new TextView(a);
            b.setText(action);
            b.setTextSize(14);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setTextColor(color(R.color.primary));
            b.setBackgroundResource(R.drawable.btn_secondary);
            b.setPadding(dp(12), dp(7), dp(12), dp(7));
            b.setOnClickListener(l);
            row.addView(b, new LinearLayout.LayoutParams(-2, -2));
        }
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

    TextView hint(ViewGroup p, String s) {
        TextView t = text(p, s, 13, R.color.muted);
        t.setLineSpacing(dp(3), 1f);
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

    EditText field(ViewGroup p, String value, String hint) {
        return edit(p, value, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, hint);
    }

    /** حقل رقمي يقبل الأرقام الإنجليزية والعربية معاً (تُحوَّل عند القراءة بـ Money.parse) */
    EditText number(ViewGroup p, String value, boolean decimal) {
        int type = InputType.TYPE_CLASS_NUMBER | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0);
        EditText e = edit(p, value, type, "");
        e.setKeyListener(android.text.method.DigitsKeyListener.getInstance(
                decimal ? "0123456789٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹.,٫" : "0123456789٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹"));
        e.setRawInputType(type);
        return e;
    }

    /** حقل مبلغ (فارغ إذا كانت القيمة صفراً) */
    EditText money(ViewGroup p, double value) {
        return number(p, value > 0 ? plain(value) : "", true);
    }

    static String plain(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(Math.round(v * 100) / 100.0);
    }

    static double read(EditText e, double fallback) {
        return Money.parse(e.getText().toString(), fallback);
    }

    static int readInt(EditText e, int fallback) {
        return (int) Math.round(Money.parse(e.getText().toString(), fallback));
    }

    Button primary(ViewGroup p, String s, View.OnClickListener l) {
        return button(p, s, l, R.style.PrimaryButton);
    }

    Button secondary(ViewGroup p, String s, View.OnClickListener l) {
        return button(p, s, l, R.style.SecondaryButton);
    }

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

    /** زر أحمر (حذف) */
    Button danger(ViewGroup p, String s, View.OnClickListener l) {
        Button b = secondary(p, s, l);
        b.setTextColor(color(R.color.bad));
        b.setBackgroundTintList(ColorStateList.valueOf(color(R.color.chip_short)));
        return b;
    }

    /** مفتاح تشغيل مع سطر «مفعّل / متوقف» تحته حتى لا يلتبس اتجاه المفتاح في الواجهة العربية */
    Switch toggle(ViewGroup p, String s, boolean checked) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        Switch sw = new Switch(a);
        sw.setText(s);
        sw.setTextSize(15);
        sw.setTextColor(color(R.color.text));
        sw.setChecked(checked);
        sw.setPadding(0, dp(8), 0, 0);
        sw.setSwitchPadding(dp(12));
        box.addView(sw, wide());
        TextView st = new TextView(a);
        st.setTextSize(12.5f);
        st.setTypeface(Typeface.DEFAULT_BOLD);
        st.setPadding(0, 0, 0, dp(6));
        box.addView(st, wide());
        Runnable paint = () -> {
            st.setText(sw.isChecked() ? "● مفعّل" : "○ متوقف");
            st.setTextColor(color(sw.isChecked() ? R.color.ok : R.color.muted));
        };
        paint.run();
        sw.setTag(paint);
        sw.setOnCheckedChangeListener((b, c) -> paint.run());
        LinearLayout.LayoutParams lp = wide();
        lp.topMargin = dp(8);
        p.addView(box, lp);
        return sw;
    }

    /** إجراء عند تغيير المفتاح مع الإبقاء على سطر الحالة */
    static void onToggle(Switch sw, Runnable r) {
        Runnable paint = sw.getTag() instanceof Runnable ? (Runnable) sw.getTag() : null;
        sw.setOnCheckedChangeListener((b, c) -> {
            if (paint != null) paint.run();
            r.run();
        });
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

    /** خيارات متجاورة في صف واحد (مثل: مصروف / دخل) */
    RadioGroup segments(ViewGroup p, String[] options, int selected) {
        RadioGroup g = new RadioGroup(a);
        g.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < options.length; i++) {
            RadioButton rb = new RadioButton(a);
            rb.setId(View.generateViewId());
            rb.setButtonDrawable(null);
            rb.setText(options[i]);
            rb.setTextSize(15);
            rb.setTypeface(Typeface.DEFAULT_BOLD);
            rb.setGravity(Gravity.CENTER);
            rb.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                    new int[]{color(R.color.primary), color(R.color.muted)}));
            rb.setBackgroundResource(R.drawable.option_bg);
            rb.setPadding(dp(6), dp(11), dp(6), dp(11));
            rb.setTag(i);
            RadioGroup.LayoutParams lp = new RadioGroup.LayoutParams(0, -2, 1);
            if (i > 0) lp.setMarginStart(dp(8));
            g.addView(rb, lp);
            if (i == selected) g.check(rb.getId());
        }
        LinearLayout.LayoutParams lp = wide();
        lp.topMargin = dp(8);
        p.addView(g, lp);
        return g;
    }

    static int selectedIndex(RadioGroup g) {
        View v = g.findViewById(g.getCheckedRadioButtonId());
        return v == null ? 0 : (Integer) v.getTag();
    }

    /** شريط تقدم دائري الحواف */
    ProgressBar progress(ViewGroup p, double ratio, int colorRes, int trackRes) {
        ProgressBar pb = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        pb.setProgressDrawable(a.getDrawable(R.drawable.progress));
        pb.setMax(1000);
        pb.setProgress((int) Math.round(Math.max(0, Math.min(1, ratio)) * 1000));
        pb.setProgressTintList(ColorStateList.valueOf(color(colorRes)));
        pb.setProgressBackgroundTintList(ColorStateList.valueOf(color(trackRes)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(10));
        lp.topMargin = dp(8);
        p.addView(pb, lp);
        return pb;
    }

    /** مربع ملوّن صغير بقيمة وعنوان (للإحصاءات) */
    LinearLayout mini(LinearLayout row, String value, String label, int colorRes) {
        LinearLayout t = new LinearLayout(a, null, 0, R.style.MiniTile);
        t.setBackgroundTintList(ColorStateList.valueOf(color(colorRes)));
        TextView v = new TextView(a, null, 0, R.style.MiniValue);
        v.setText(value);
        t.addView(v, wide());
        TextView l = new TextView(a, null, 0, R.style.MiniLabel);
        l.setText(label);
        t.addView(l, wide());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        if (row.getChildCount() > 0) lp.setMarginStart(dp(8));
        row.addView(t, lp);
        return t;
    }

    /** مربع إحصاء كبير: أيقونة وعنوان، قيمة كبيرة، وسطر فرعي */
    TextView[] stat(LinearLayout row, int icon, int colorRes, String label, String value, String sub) {
        LinearLayout t = new LinearLayout(a, null, 0, R.style.Tile);
        t.setBackgroundTintList(ColorStateList.valueOf(color(colorRes)));
        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(a, null, 0, R.style.TileIcon);
        iv.setImageResource(icon);
        head.addView(iv, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView l = new TextView(a, null, 0, R.style.TileLabel);
        l.setText(label);
        l.setMaxLines(2);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, -2, 1);
        llp.setMarginStart(dp(8));
        head.addView(l, llp);
        t.addView(head, wide());
        TextView v = new TextView(a, null, 0, R.style.TileValue);
        v.setText(value);
        v.setTextSize(22);
        v.setAutoSizeTextTypeUniformWithConfiguration(12, 22, 1, TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams vlp = wide();
        vlp.topMargin = dp(8);
        t.addView(v, vlp);
        TextView s = new TextView(a, null, 0, R.style.TileSub);
        s.setText(sub);
        s.setVisibility(sub == null || sub.isEmpty() ? View.GONE : View.VISIBLE);
        t.addView(s, wide());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        if (row.getChildCount() > 0) lp.setMarginStart(dp(10));
        row.addView(t, lp);
        return new TextView[]{v, s};
    }

    /** زر كبير ملوّن بأيقونة ونص */
    LinearLayout action(LinearLayout row, int icon, int colorRes, String label, View.OnClickListener l) {
        LinearLayout t = new LinearLayout(a, null, 0, R.style.ActionTile);
        t.setBackgroundTintList(ColorStateList.valueOf(color(colorRes)));
        ImageView iv = new ImageView(a);
        iv.setImageResource(icon);
        iv.setImageTintList(ColorStateList.valueOf(color(R.color.on_tile)));
        t.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView tv = new TextView(a, null, 0, R.style.ActionLabel);
        tv.setText(label);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.setMarginStart(dp(8));
        t.addView(tv, tlp);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() > 0) lp.setMarginStart(dp(10));
        row.addView(t, lp);
        return t;
    }

    /** صف مربعات متساوية الارتفاع */
    LinearLayout tileRow(ViewGroup p) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = wide();
        lp.topMargin = dp(10);
        p.addView(r, lp);
        return r;
    }

    /** مربع أداة بأيقونة واسم */
    LinearLayout tool(LinearLayout row, int icon, int colorRes, String label, View.OnClickListener l) {
        LinearLayout t = new LinearLayout(a, null, 0, R.style.ToolTile);
        t.setBackgroundTintList(ColorStateList.valueOf(color(colorRes)));
        t.setMinimumHeight(dp(88));
        ImageView iv = new ImageView(a, null, 0, R.style.ToolIcon);
        iv.setImageResource(icon);
        t.addView(iv, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView tv = new TextView(a, null, 0, R.style.ToolLabel);
        tv.setText(label);
        tv.setMaxLines(2);
        tv.setTextSize(14);
        t.addView(tv, wide());
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        if (row.getChildCount() > 0) lp.setMarginStart(dp(10));
        row.addView(t, lp);
        return t;
    }

    /** خانة فارغة لإكمال صف المربعات */
    void filler(LinearLayout row) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        lp.setMarginStart(dp(10));
        row.addView(new android.widget.Space(a), lp);
    }

    /**
     * صف قائمة: أيقونة ملوّنة، عنوان وسطر فرعي، وقيمة في الطرف.
     */
    LinearLayout listRow(ViewGroup p, int icon, int colorRes, String title, String sub, String value, int valueColor,
                         View.OnClickListener l) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));
        row.addView(iconBox(icon, colorRes, 40, 9, true));
        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(a);
        t.setText(title);
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(color(R.color.text));
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        mid.addView(t, wide());
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(a);
            s.setText(sub);
            s.setTextSize(12.5f);
            s.setTextColor(color(R.color.muted));
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setTextDirection(View.TEXT_DIRECTION_LOCALE);
            mid.addView(s, wide());
        }
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, -2, 1);
        mlp.setMarginStart(dp(12));
        mlp.setMarginEnd(dp(8));
        row.addView(mid, mlp);
        if (value != null) {
            TextView v = new TextView(a);
            v.setText(value);
            v.setTextSize(15);
            v.setTypeface(Typeface.DEFAULT_BOLD);
            v.setTextColor(valueColor);
            v.setTextDirection(View.TEXT_DIRECTION_LTR);
            v.setMaxLines(1);
            row.addView(v, new LinearLayout.LayoutParams(-2, -2));
        }
        if (l != null) {
            row.setOnClickListener(l);
            TypedValue tv = new TypedValue();
            a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            row.setBackgroundResource(tv.resourceId);
        }
        p.addView(row, wide());
        return row;
    }

    void divider(ViewGroup p) {
        View v = new View(a);
        v.setBackgroundColor(color(R.color.divider));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        p.addView(v, lp);
    }

    /** صف: عنوان + زر تاريخ. القيمة في holder[0] */
    Button dateRow(ViewGroup p, String label, LocalDate[] holder, Runnable onChange) {
        LinearLayout row = row(p);
        row.setPadding(0, dp(6), 0, dp(2));
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextSize(15);
        t.setTextColor(color(R.color.text));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1);
        tlp.setMarginEnd(dp(10));
        row.addView(t, tlp);
        Button b = newButton(dateText(holder[0]), R.style.SecondaryButton);
        b.setTextSize(15);
        b.setMinHeight(dp(44));
        b.setPadding(dp(14), dp(6), dp(14), dp(6));
        b.setOnClickListener(v -> new DatePickerDialog(a, (dp, y, m, d) -> {
            holder[0] = LocalDate.of(y, m + 1, d);
            b.setText(dateText(holder[0]));
            if (onChange != null) onChange.run();
        }, holder[0].getYear(), holder[0].getMonthValue() - 1, holder[0].getDayOfMonth()).show());
        row.addView(b, new LinearLayout.LayoutParams(-2, -2));
        return b;
    }

    /** صف: عنوان + زر يعرض القيمة المختارة؛ الضغط يفتح قائمة. الفهرس في holder[0] */
    Button choiceRow(ViewGroup p, String label, String[] items, int[] holder, Runnable onChange) {
        LinearLayout row = row(p);
        row.setPadding(0, dp(6), 0, dp(2));
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextSize(15);
        t.setTextColor(color(R.color.text));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1);
        tlp.setMarginEnd(dp(10));
        row.addView(t, tlp);
        Button b = newButton(items[Math.max(0, Math.min(items.length - 1, holder[0]))], R.style.SecondaryButton);
        b.setTextSize(15);
        b.setMinHeight(dp(44));
        b.setMaxWidth(dp(210));
        b.setPadding(dp(14), dp(6), dp(14), dp(6));
        b.setOnClickListener(v -> new android.app.AlertDialog.Builder(a).setTitle(label)
                .setSingleChoiceItems(items, holder[0], (d, which) -> {
                    holder[0] = which;
                    b.setText(items[which]);
                    d.dismiss();
                    if (onChange != null) onChange.run();
                }).show());
        row.addView(b, new LinearLayout.LayoutParams(-2, -2));
        return b;
    }

    /**
     * «كيف دفعت؟»: من الحساب (يُربط برسالة البنك تلقائياً)، أو حركة بنك مسجلة بعينها، أو نقداً من الكاش،
     * أو (اختياري) مسجّل سابقاً. يعيد holder[0] = الطريقة، والحركة المختارة في bankSel[0].
     */
    void payMethod(ViewGroup p, Data d, double amount, boolean allowNone, int[] method, Txn[] bankSel,
                   java.util.function.Consumer<Double> onAmount) {
        java.util.List<Txn> banks = d.unlinkedBank(LocalDate.now(), 10);
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<int[]> map = new java.util.ArrayList<>(); // {method, index in banks}
        labels.add("تحويل أو بطاقة (يُربط بالرسالة تلقائياً)");
        map.add(new int[]{Data.PAY_ACCOUNT, -1});
        int pre = 0;
        for (int k = 0; k < banks.size() && k < 8; k++) {
            Txn t = banks.get(k);
            if (pre == 0 && Math.abs(t.amount - amount) < 0.01) pre = labels.size();
            labels.add("هي حركة البنك: " + Money.sar(t.amount) + " · "
                    + (t.note.isEmpty() ? "بدون اسم" : t.note) + " · " + dateText(t.date()));
            map.add(new int[]{Data.PAY_BANK_TXN, k});
        }
        labels.add("نقداً من الكاش (معك " + Money.sar(Math.max(0, d.cashBalance())) + ")");
        map.add(new int[]{Data.PAY_CASH, -1});
        if (allowNone) {
            labels.add("سُجّل سابقاً، لا تسجّله مرة ثانية");
            map.add(new int[]{Data.PAY_NONE, -1});
        }
        int[] sel = {pre};
        Runnable apply = () -> {
            int[] m = map.get(sel[0]);
            method[0] = m[0];
            bankSel[0] = m[1] >= 0 ? banks.get(m[1]) : null;
            if (bankSel[0] != null && onAmount != null) onAmount.accept(bankSel[0].amount);
        };
        apply.run();
        choiceRow(p, "كيف دفعت؟", labels.toArray(new String[0]), sel, apply);
        hint(p, banks.isEmpty()
                ? "إذا دفعت من الكاش الذي سحبته اختر «نقداً» حتى لا يُحسب المبلغ مرتين."
                : "إذا وصلتك رسالة بنك بهذا الدفع اختر حركتها، وإذا دفعت من كاش سحبته اختر «نقداً»، حتى لا يُحسب مرتين.");
    }

    /**
     * صف لاختيار شهر (من سنة مضت إلى 4 سنوات قادمة)، مع خيار «بدون» إن كان اختيارياً.
     */
    Button monthRow(ViewGroup p, String label, java.time.YearMonth[] holder, String noneText) {
        java.time.YearMonth base = java.time.YearMonth.now().minusMonths(12);
        int count = 12 * 5;
        boolean optional = noneText != null;
        String[] items = new String[count + (optional ? 1 : 0)];
        int off = optional ? 1 : 0;
        if (optional) items[0] = noneText;
        for (int i = 0; i < count; i++) items[i + off] = Ar.monthName(base.plusMonths(i));
        int sel = holder[0] == null ? 0 : (int) base.until(holder[0], java.time.temporal.ChronoUnit.MONTHS) + off;
        int[] idx = {Math.max(0, Math.min(items.length - 1, sel))};
        if (holder[0] != null && (sel < off || sel >= items.length)) {
            idx[0] = off + 12;
            holder[0] = base.plusMonths(12);
        }
        return choiceRow(p, label, items, idx, () ->
                holder[0] = optional && idx[0] == 0 ? null : base.plusMonths(idx[0] - off));
    }

    static String dateText(LocalDate d) {
        LocalDate today = LocalDate.now();
        if (d.equals(today)) return "اليوم";
        if (d.equals(today.minusDays(1))) return "أمس";
        return Ar.shortDate(d) + (d.getYear() != today.getYear() ? " " + d.getYear() : "");
    }

    /** نص المبلغ بلون حسب الإشارة */
    int moneyColor(double v) {
        return color(v < 0 ? R.color.bad : R.color.ok);
    }
}
