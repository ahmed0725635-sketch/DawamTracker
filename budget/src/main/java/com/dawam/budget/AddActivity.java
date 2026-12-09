package com.dawam.budget;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** إضافة أو تعديل حركة بسرعة: المبلغ، ثم الضغط على مربع الفئة، ثم حفظ */
public class AddActivity extends BaseActivity {
    static final String EXTRA_ID = "id";
    static final String EXTRA_TYPE = "type";
    static final String EXTRA_PASTE = "paste";
    /** نص رسالة بنك لم يتعرف عليها الاستقبال التلقائي (من الإشعار) */
    static final String EXTRA_BANK_TEXT = "bank_text";

    private Ui ui;
    private Txn editing;
    private int type = Txn.EXPENSE;
    private long category = Category.FOOD;
    private final LocalDate[] date = {LocalDate.now()};
    private EditText amount, note;
    private LinearLayout catBox;
    private final List<View> catTiles = new ArrayList<>();
    private RadioGroup seg;
    private TextView pasteInfo;
    private android.widget.Switch cashSw;
    /** بصمة رسالة البنك الملصقة أو المشاركة (لمنع تكرارها) */
    private String smsKey = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        Data d = Store.get(this);
        long id = getIntent().getLongExtra(EXTRA_ID, 0);
        editing = id != 0 ? d.txn(id) : null;
        if (editing != null) {
            type = editing.type == Txn.INCOME ? Txn.INCOME : Txn.EXPENSE;
            category = editing.category;
            date[0] = editing.date();
        } else {
            type = getIntent().getIntExtra(EXTRA_TYPE, Txn.EXPENSE) == Txn.INCOME ? Txn.INCOME : Txn.EXPENSE;
            category = lastCategory(d);
        }
        setTitle(editing != null ? "تعديل الحركة" : type == Txn.INCOME ? "إضافة دخل" : "إضافة مصروف");
        build(d);
        if (editing == null) getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        Intent in = getIntent();
        if (editing == null && Intent.ACTION_SEND.equals(in.getAction())) {
            CharSequence shared = in.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (shared != null) applyText(shared.toString());
        } else if (editing == null && in.getBooleanExtra(EXTRA_PASTE, false)) {
            amount.post(this::paste);
        } else if (editing == null && in.getStringExtra(EXTRA_BANK_TEXT) != null) {
            applyText(in.getStringExtra(EXTRA_BANK_TEXT));
            Notifier.cancel(this, Notifier.ID_UNREAD);
        }
    }

    /** يقرأ نص رسالة البنك من الحافظة */
    private void paste() {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        ClipData clip = cm == null ? null : cm.getPrimaryClip();
        CharSequence text = clip != null && clip.getItemCount() > 0 ? clip.getItemAt(0).coerceToText(this) : null;
        if (text == null || text.toString().trim().isEmpty()) {
            Toast.makeText(this, "انسخ رسالة البنك أولاً ثم اضغط لصق", Toast.LENGTH_LONG).show();
            return;
        }
        applyText(text.toString());
    }

    /** يملأ المبلغ والفئة والوصف من نص رسالة البنك */
    private void applyText(String text) {
        SmsParser.Result r = SmsParser.parse(text);
        if (r == null) {
            double loose = SmsParser.looseAmount(text);
            if (loose <= 0 || SmsParser.explain(text) == SmsParser.IGNORED) {
                Toast.makeText(this, "لم أجد عملية صرف في هذا النص", Toast.LENGTH_LONG).show();
                return;
            }
            // فيه مبلغ لكن نوع العملية غير معروف: نعبّئ المبلغ ويختار المستخدم الفئة
            r = new SmsParser.Result();
            r.amount = loose;
            r.kind = "عملية";
            r.category = Category.OTHER;
        }
        Data d = Store.get(this);
        Long learned = r.merchant.isEmpty() ? null : d.merchantCats.get(Data.merchantKey(r.merchant));
        if (learned != null) r.category = learned;
        type = Txn.EXPENSE;
        if (seg != null) seg.check(seg.getChildAt(0).getId());
        catBox.setVisibility(View.VISIBLE);
        amount.setText(Ui.plain(r.amount));
        amount.setSelection(amount.getText().length());
        category = d.category(r.category).id;
        paintCategories(d);
        note.setText(r.merchant.isEmpty() ? r.kind : r.merchant);
        smsKey = SmsParser.key(text);
        pasteInfo.setVisibility(View.VISIBLE);
        if (d.seen(smsKey)) {
            pasteInfo.setText("⚠ سبق تسجيل هذه الرسالة. احفظ فقط إذا كانت عملية جديدة.");
            pasteInfo.setTextColor(getColor(R.color.bad));
        } else {
            pasteInfo.setText("قُرئت من رسالة البنك: " + r.kind + " " + Money.sar(r.amount)
                    + ". راجع الفئة ثم اضغط حفظ.");
            pasteInfo.setTextColor(getColor(R.color.ok));
        }
    }

    /** آخر فئة مستخدمة يدوياً تُقترح أولاً */
    private static long lastCategory(Data d) {
        for (int i = d.txns.size() - 1; i >= 0; i--) {
            Txn t = d.txns.get(i);
            if (t.type == Txn.EXPENSE && t.source == Txn.MANUAL) return t.category;
        }
        return Category.FOOD;
    }

    private void build(Data d) {
        LinearLayout col = ui.page();
        boolean locked = editing != null && editing.type == Txn.SAVING;

        LinearLayout top = ui.card(col);
        seg = null;
        if (!locked) {
            seg = ui.segments(top, new String[]{"مصروف", "دخل إضافي"}, type == Txn.INCOME ? 1 : 0);
            ((LinearLayout.LayoutParams) seg.getLayoutParams()).topMargin = 0;
        }
        amount = ui.number(top, editing != null ? Ui.plain(editing.amount) : "", true);
        amount.setHint("0");
        amount.setTextSize(34);
        amount.setTypeface(Typeface.DEFAULT_BOLD);
        amount.setGravity(Gravity.CENTER);
        amount.setMinHeight(ui.dp(76));
        ((LinearLayout.LayoutParams) amount.getLayoutParams()).topMargin = ui.dp(12);
        TextView cur = ui.hint(top, "المبلغ بالريال");
        cur.setGravity(Gravity.CENTER);
        if (editing == null) amount.requestFocus();
        pasteInfo = ui.hint(top, "");
        pasteInfo.setVisibility(View.GONE);
        if (editing == null) ui.secondary(top, "لصق رسالة البنك", v -> paste());

        catBox = ui.section(col, "الفئة", R.drawable.ic_dots, R.color.t_slate);
        fillCategories(d);
        catBox.setVisibility(type == Txn.EXPENSE && !locked ? View.VISIBLE : View.GONE);
        if (seg != null) {
            seg.setOnCheckedChangeListener((g, idx) -> {
                type = Ui.selectedIndex(g) == 1 ? Txn.INCOME : Txn.EXPENSE;
                catBox.setVisibility(type == Txn.EXPENSE ? View.VISIBLE : View.GONE);
                if (type != Txn.EXPENSE) cashSw.setChecked(false);
                ((View) cashSw.getParent()).setVisibility(type == Txn.EXPENSE
                        && (Store.get(this).cashBalance() > 0 || cashSw.isChecked()) ? View.VISIBLE : View.GONE);
                setTitle(editing != null ? "تعديل الحركة" : type == Txn.INCOME ? "إضافة دخل" : "إضافة مصروف");
            });
        }

        LinearLayout more = ui.card(col);
        ui.title(more, "التفاصيل");
        note = ui.field(more, editing != null ? editing.note : "", "الوصف (اختياري): مثلاً مطعم، هدية…");
        ui.dateRow(more, "التاريخ", date, null);
        double cash = d.cashBalance();
        boolean wasCash = editing != null && editing.cash;
        cashSw = ui.toggle(more, "دفعت نقداً من الكاش" + (cash > 0 ? " (معك " + Money.sar(cash + (wasCash ? editing.amount : 0)) + ")" : ""),
                wasCash);
        ((View) cashSw.getParent()).setVisibility(type == Txn.EXPENSE && !locked && (cash > 0 || wasCash)
                ? View.VISIBLE : View.GONE);
        if (editing != null && editing.source == Txn.SMS) {
            ui.hint(more, "سُجّلت من رسالة البنك. إذا غيّرت الفئة يتذكرها التطبيق لهذا المتجر في المرات القادمة.");
        }

        ui.primary(col, "حفظ", v -> save());
        if (editing != null) {
            ui.danger(col, "حذف الحركة", v -> new AlertDialog.Builder(this)
                    .setMessage("حذف هذه الحركة؟")
                    .setPositiveButton("حذف", (x, w) -> {
                        Store.get(this).removeTxn(editing.id);
                        Store.save(this);
                        Notifier.cancelTxn(this, editing.id);
                        finish();
                    })
                    .setNegativeButton("إلغاء", null)
                    .show());
        }
    }

    /** مربعات الفئات: 4 في كل صف، والمختار بلونه الكامل وعلامة صح */
    private void fillCategories(Data d) {
        List<Category> cats = d.visibleCategories();
        LinearLayout row = null;
        catTiles.clear();
        for (int i = 0; i < cats.size(); i++) {
            Category c = cats.get(i);
            if (i % 4 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = Ui.wide();
                rlp.topMargin = ui.dp(10);
                catBox.addView(row, rlp);
            }
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setGravity(Gravity.CENTER_HORIZONTAL);
            t.setBackgroundResource(R.drawable.tile_bg);
            t.setForeground(getDrawable(R.drawable.tile_ripple));
            t.setPadding(ui.dp(4), ui.dp(10), ui.dp(4), ui.dp(8));
            ImageView iv = new ImageView(this);
            iv.setImageResource(Icons.icon(c.icon));
            iv.setImageTintList(ColorStateList.valueOf(getColor(R.color.on_tile)));
            t.addView(iv, new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));
            TextView tv = new TextView(this);
            tv.setText(c.name);
            tv.setTextColor(getColor(R.color.on_tile));
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(2);
            tv.setTextSize(12);
            tv.setAutoSizeTextTypeUniformWithConfiguration(9, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            LinearLayout.LayoutParams tlp = Ui.wide();
            tlp.topMargin = ui.dp(6);
            t.addView(tv, tlp);
            t.setTag(c.id);
            t.setContentDescription(c.name);
            t.setOnClickListener(v -> {
                category = (Long) v.getTag();
                paintCategories(d);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            if (i % 4 != 0) lp.setMarginStart(ui.dp(8));
            row.addView(t, lp);
            catTiles.add(t);
        }
        int rest = (4 - cats.size() % 4) % 4;
        for (int i = 0; i < rest && row != null; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.setMarginStart(ui.dp(8));
            row.addView(new android.widget.Space(this), lp);
        }
        paintCategories(d);
    }

    private void paintCategories(Data d) {
        for (View t : catTiles) {
            long id = (Long) t.getTag();
            boolean sel = id == category;
            Category c = d.category(id);
            t.setBackgroundTintList(ColorStateList.valueOf(getColor(sel ? Icons.color(c.color) : R.color.field)));
            ImageView iv = (ImageView) ((LinearLayout) t).getChildAt(0);
            TextView tv = (TextView) ((LinearLayout) t).getChildAt(1);
            int fg = sel ? getColor(R.color.on_tile) : getColor(Icons.color(c.color));
            iv.setImageTintList(ColorStateList.valueOf(fg));
            tv.setTextColor(sel ? getColor(R.color.on_tile) : getColor(R.color.text));
            t.setSelected(sel);
        }
    }

    private void save() {
        double v = Ui.read(amount, -1);
        if (v <= 0) {
            amount.setError("أدخل المبلغ");
            amount.requestFocus();
            return;
        }
        Data d = Store.get(this);
        Txn t = editing != null ? editing : new Txn();
        boolean isNew = editing == null;
        t.amount = Math.round(v * 100) / 100.0;
        if (t.type != Txn.SAVING) t.type = type;
        if (t.type == Txn.EXPENSE) t.category = category;
        else if (t.type == Txn.INCOME) t.category = Category.INCOME;
        t.note = note.getText().toString().trim();
        if (isNew || !t.date().equals(date[0])) {
            LocalDateTime when = date[0].equals(LocalDate.now()) ? LocalDateTime.now()
                    : date[0].atTime(isNew ? java.time.LocalTime.NOON : t.dateTime().toLocalTime());
            t.time = Txn.millis(when);
        }
        t.cash = t.type == Txn.EXPENSE && t.category != Category.CASH && cashSw.isChecked();
        if (isNew && !smsKey.isEmpty() && t.type == Txn.EXPENSE) {
            t.source = Txn.SMS;
            t.smsKey = smsKey;
            d.markSeen(smsKey);
        }
        if (t.type == Txn.EXPENSE && t.source == Txn.SMS && !t.note.isEmpty()) d.learnMerchant(t.note, t.category);
        if (isNew) d.add(t);
        Store.save(this);
        Budget b = Alerts.afterExpense(this, t);
        if (isNew && t.type == Txn.EXPENSE && b.cycle.contains(LocalDate.now())) {
            Toast.makeText(this, "المتبقي " + Money.sar(b.remaining()) + " • المسموح اليوم "
                    + Money.sar(b.dailyAllowance(LocalDate.now())), Toast.LENGTH_LONG).show();
        }
        if (!isNew) Notifier.cancelTxn(this, t.id);
        finish();
    }
}
