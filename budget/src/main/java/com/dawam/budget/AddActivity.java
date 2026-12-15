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
    private EditText amount, note, tagField;
    private LinearLayout catBox;
    private final List<View> catTiles = new ArrayList<>();
    private RadioGroup seg;
    private TextView pasteInfo;
    private android.widget.Switch cashSw, favSw, transferSw;
    /** الدفع من مدخرات هدف: 0 = من الراتب */
    private final int[] goalSel = {0};
    private final int[] itemSel = {0};
    private final List<Goal> payGoals = new ArrayList<>();
    private LinearLayout goalBox, itemBox;
    /** بصمة رسالة البنك الملصقة أو المشاركة (لمنع تكرارها) */
    private String smsKey = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        Data d = Store.get(this);
        long id = getIntent().getLongExtra(EXTRA_ID, 0);
        editing = id != 0 ? d.txn(id) : null;
        for (Goal g : d.goals) if (!g.isYearlyFund()) payGoals.add(g);
        if (editing != null) {
            type = editing.type == Txn.INCOME ? Txn.INCOME : Txn.EXPENSE;
            for (int i = 0; i < payGoals.size(); i++) if (payGoals.get(i).id == editing.goal) goalSel[0] = i + 1;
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
        if (learned != null && d.category(learned).id == learned) r.category = learned;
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
        boolean refund = editing != null && editing.source == Txn.REFUND;

        LinearLayout top = ui.card(col);
        seg = null;
        if (!locked && !refund) {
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
        if (editing == null && type == Txn.EXPENSE) favorites(top, d);

        catBox = ui.section(col, "الفئة", R.drawable.ic_dots, R.color.t_slate);
        fillCategories(d);
        catBox.setVisibility((type == Txn.EXPENSE || refund) && !locked ? View.VISIBLE : View.GONE);
        if (refund) ui.hint(top, "مبلغ مسترد: يُخصم من مصروف الفئة المختارة.");
        if (seg != null) {
            seg.setOnCheckedChangeListener((g, idx) -> {
                type = Ui.selectedIndex(g) == 1 ? Txn.INCOME : Txn.EXPENSE;
                catBox.setVisibility(type == Txn.EXPENSE ? View.VISIBLE : View.GONE);
                if (type != Txn.EXPENSE) cashSw.setChecked(false);
                ((View) cashSw.getParent()).setVisibility(type == Txn.EXPENSE
                        && (Store.get(this).cashBalance() > 0 || cashSw.isChecked()) ? View.VISIBLE : View.GONE);
                if (goalBox != null) goalBox.setVisibility(type == Txn.EXPENSE ? View.VISIBLE : View.GONE);
                if (favSw != null) ((View) favSw.getParent()).setVisibility(type == Txn.EXPENSE ? View.VISIBLE : View.GONE);
                setTitle(editing != null ? "تعديل الحركة" : type == Txn.INCOME ? "إضافة دخل" : "إضافة مصروف");
            });
        }

        LinearLayout more = ui.card(col);
        ui.title(more, "التفاصيل");
        note = ui.field(more, editing != null ? editing.note : "", "الوصف (اختياري): مثلاً مطعم، هدية…");
        tagField = ui.field(more, editing != null ? editing.tag : "", "وسم أو مناسبة (اختياري): العرس، رمضان، سفر…");
        java.util.List<String> recentTags = d.tags();
        if (!recentTags.isEmpty()) {
            LinearLayout tr = ui.row(more);
            for (int i = 0; i < Math.min(3, recentTags.size()); i++) {
                String g = recentTags.get(i);
                android.widget.Button chip = ui.newButton("#" + g, R.style.SecondaryButton);
                chip.setTextSize(13);
                chip.setOnClickListener(v -> tagField.setText(g));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.setMarginEnd(ui.dp(6));
                tr.addView(chip, lp);
            }
        }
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
        if (editing != null && (editing.type == Txn.TRANSFER || editing.type == Txn.EXPENSE && editing.source == Txn.SMS)) {
            transferSw = ui.toggle(more, "تحويل لحسابي أو شحن محفظتي (ليس مصروفاً)", editing.type == Txn.TRANSFER);
            ui.hint(more, "لا يُحسب مصروفاً ولا دخلاً، ويتذكر التطبيق هذا المستفيد للمرات القادمة.");
        }
        if (!payGoals.isEmpty() && !locked && !refund && (editing == null || editing.source != Txn.COMMITMENT)) {
            goalBox = ui.column(more);
            String[] names = new String[payGoals.size() + 1];
            names[0] = "الراتب (ميزانية الشهر)";
            for (int i = 0; i < payGoals.size(); i++) names[i + 1] = "مدخرات «" + payGoals.get(i).name + "»";
            ui.choiceRow(goalBox, "دُفع من", names, goalSel, () -> {
                itemSel[0] = 0;
                fillItems();
            });
            itemBox = ui.column(goalBox);
            fillItems();
            goalBox.setVisibility(type == Txn.EXPENSE ? View.VISIBLE : View.GONE);
        }
        if (editing == null) {
            favSw = ui.toggle(more, "احفظه في المفضلة للتسجيل بضغطة", false);
            ((View) favSw.getParent()).setVisibility(type == Txn.EXPENSE ? View.VISIBLE : View.GONE);
        }
        if (editing != null && editing.type == Txn.EXPENSE && editing.source != Txn.COMMITMENT) {
            ui.secondary(more, "تقسيم على فئة أخرى", v -> split(d));
            if (editing.source != Txn.DEBT && editing.goal == 0) {
                ui.secondary(more, "دفعتها عن آخرين: تقسيم الفاتورة معهم",
                        v -> Plans.splitWithFriends(this, editing, this::finish));
            }
        }
        if (editing != null && editing.type == Txn.EXPENSE && editing.source == Txn.SMS && !editing.note.isEmpty()) {
            ui.secondary(more, "قاعدة لهذا المتجر", v -> Plans.rule(this, null, editing.note, editing.category, this::finish));
        }

        ui.primary(col, "حفظ", v -> save());
        if (editing != null) {
            ui.danger(col, "حذف الحركة", v -> new AlertDialog.Builder(this)
                    .setMessage("حذف هذه الحركة؟")
                    .setPositiveButton("حذف", (x, w) -> {
                        Store.get(this).deleteTxn(editing.id, System.currentTimeMillis());
                        Store.save(this);
                        Notifier.cancelTxn(this, editing.id);
                        finish();
                    })
                    .setNegativeButton("إلغاء", null)
                    .show());
        }
    }

    /** أزرار المصاريف المفضلة: الضغط يعبّئ الحقول، والضغط المطوّل يحذف */
    private void favorites(LinearLayout top, Data d) {
        if (d.favorites.isEmpty()) return;
        ui.label(top, "المفضلة").setPadding(0, ui.dp(10), 0, 0);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        hs.addView(row);
        top.addView(hs, Ui.wide());
        for (int i = 0; i < d.favorites.size(); i++) {
            Data.Favorite f = d.favorites.get(i);
            android.widget.Button b = ui.newButton(f.label(), R.style.SecondaryButton);
            b.setAllCaps(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, ui.dp(44));
            lp.setMarginEnd(ui.dp(8));
            lp.topMargin = ui.dp(6);
            row.addView(b, lp);
            b.setOnClickListener(v -> {
                amount.setText(Ui.plain(f.amount));
                amount.setSelection(amount.getText().length());
                note.setText(f.name);
                category = d.category(f.category).id;
                paintCategories(d);
            });
            b.setOnLongClickListener(v -> {
                Form.confirm(this, "حذف «" + f.label() + "» من المفضلة؟", "حذف", () -> {
                    d.favorites.remove(f);
                    Store.save(this);
                    row.removeView(b);
                });
                return true;
            });
        }
    }

    /** بنود الهدف المختار للدفع منه */
    private void fillItems() {
        if (itemBox == null) return;
        itemBox.removeAllViews();
        if (goalSel[0] == 0) return;
        Goal g = payGoals.get(goalSel[0] - 1);
        Data d = Store.get(this);
        double saved = d.savedIn(g) + (editing != null && editing.goal == g.id ? editing.amount : 0);
        ui.hint(itemBox, "يُسحب من مدخرات الهدف (فيه " + Money.sar(saved) + ") ولا يُحسب على ميزانية الشهر.");
        if (g.items.isEmpty()) return;
        String[] items = new String[g.items.size() + 1];
        items[0] = "بلا بند";
        for (int i = 0; i < g.items.size(); i++) {
            items[i + 1] = g.items.get(i).name;
            if (editing != null && editing.goal == g.id && g.items.get(i).name.equals(editing.item)) itemSel[0] = i + 1;
        }
        ui.choiceRow(itemBox, "البند", items, itemSel, null);
    }

    /** تقسيم المصروف: جزء منه بفئة أخرى */
    private void split(Data d) {
        Form f = new Form(this, "تقسيم " + Money.sar(editing.amount));
        f.ui.label(f.body, "مبلغ الجزء الآخر (ريال)");
        EditText part = f.ui.money(f.body, 0);
        List<Category> cats = d.visibleCategories();
        String[] names = new String[cats.size()];
        int[] sel = {0};
        for (int i = 0; i < cats.size(); i++) {
            names[i] = cats.get(i).name;
            if (cats.get(i).id == Category.HOME) sel[0] = i;
        }
        f.ui.choiceRow(f.body, "فئته", names, sel, null);
        f.ui.hint(f.body, "مثال: فاتورة كارفور 400، منها 120 مستلزمات بيت. يبقى الباقي بالفئة الحالية.");
        f.show("تقسيم", () -> {
            double v = Ui.read(part, -1);
            if (v <= 0 || v >= editing.amount) {
                part.setError("أقل من " + Money.fmt(editing.amount));
                return false;
            }
            d.split(editing, Math.round(v * 100) / 100.0, cats.get(sel[0]).id);
            Store.save(this);
            Toast.makeText(this, "قُسّم المصروف", Toast.LENGTH_SHORT).show();
            finish();
            return true;
        });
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
        if (!isNew) d.payItem(t, -t.amount);
        t.amount = Math.round(v * 100) / 100.0;
        boolean refund = t.source == Txn.REFUND;
        if (t.type != Txn.SAVING && !refund) t.type = type;
        boolean toTransfer = transferSw != null && transferSw.isChecked() && type == Txn.EXPENSE;
        t.review = false;
        long oldCat = t.category;
        if (t.type == Txn.EXPENSE || refund) t.category = category;
        else if (t.type == Txn.INCOME) t.category = Category.INCOME;
        Goal pg = goalSel[0] > 0 && t.type == Txn.EXPENSE ? payGoals.get(goalSel[0] - 1) : null;
        t.goal = pg == null ? 0 : pg.id;
        t.item = pg != null && itemSel[0] > 0 && itemSel[0] <= pg.items.size() ? pg.items.get(itemSel[0] - 1).name : "";
        t.note = note.getText().toString().trim();
        t.tag = tagField.getText().toString().trim().replaceFirst("^#+", "").trim();
        if (isNew || !t.date().equals(date[0])) {
            LocalDateTime when = date[0].equals(LocalDate.now()) ? LocalDateTime.now()
                    : date[0].atTime(isNew ? java.time.LocalTime.NOON : t.dateTime().toLocalTime());
            t.time = Txn.millis(when);
        }
        t.cash = t.type == Txn.EXPENSE && t.goal == 0 && t.category != Category.CASH && cashSw.isChecked();
        d.payItem(t, t.amount);
        if (favSw != null && favSw.isChecked() && t.type == Txn.EXPENSE) {
            Data.Favorite f = new Data.Favorite();
            f.name = t.note.isEmpty() ? d.category(t.category).name : t.note;
            f.amount = t.amount;
            f.category = t.category;
            d.favorites.add(f);
            while (d.favorites.size() > 12) d.favorites.remove(0);
        }
        if (isNew && !smsKey.isEmpty() && t.type == Txn.EXPENSE) {
            t.source = Txn.SMS;
            t.smsKey = smsKey;
            d.markSeen(smsKey);
        }
        if (toTransfer) {
            d.markTransfer(t);
        } else if (t.type == Txn.EXPENSE && t.source == Txn.SMS && !t.note.isEmpty()) {
            d.learnMerchant(t.note, t.category);
            if (!isNew) d.fixSameMerchant(t, oldCat);
        }
        if (!isNew) BudgetWidget.updateAll(this);
        if (isNew) d.add(t);
        Store.save(this);
        Budget b = Alerts.afterExpense(this, t);
        if (isNew && t.type == Txn.EXPENSE && b.cycle.contains(LocalDate.now())) {
            Toast.makeText(this, "المتبقي " + Money.sar(b.remaining()) + " • المسموح اليوم "
                    + Money.sar(b.leftToday(d.txns, LocalDate.now())), Toast.LENGTH_LONG).show();
        }
        if (!isNew) Notifier.cancelTxn(this, t.id);
        // دخل إضافي كبير (مكافأة، بيع…): اقتراح ادخار نصفه
        Goal sg = d.surplusGoal();
        if (isNew && t.type == Txn.INCOME && t.amount >= 1000 && sg != null) {
            double half = Math.round(t.amount / 2);
            new AlertDialog.Builder(this)
                    .setTitle("دخل إضافي " + Money.sar(t.amount))
                    .setMessage("أودع نصفه (" + Money.sar(half) + ") في «" + sg.name + "» قبل أن يذوب في المصاريف؟")
                    .setPositiveButton("إيداع", (x, w) -> {
                        d.deposit(sg, half, LocalDate.now());
                        Store.save(this);
                        Toast.makeText(this, "أُودع " + Money.sar(half) + " في «" + sg.name + "»", Toast.LENGTH_SHORT).show();
                        finish();
                    })
                    .setNegativeButton("لا", (x, w) -> finish())
                    .setOnCancelListener(x -> finish())
                    .show();
            return;
        }
        finish();
    }
}
