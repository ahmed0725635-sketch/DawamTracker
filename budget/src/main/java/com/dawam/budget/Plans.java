package com.dawam.budget;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.widget.EditText;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** نوافذ مشتركة: نقل ميزانية بين الفئات، قواعد التصنيف، تقسيم الفاتورة مع آخرين */
final class Plans {
    private Plans() {
    }

    /** خيارات فئة في الشاشة الرئيسية: عرض مشترياتها، أو نقل مبلغ إليها أو منها */
    static void categoryMenu(Activity a, Budget.CatState s, Runnable done) {
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        labels.add("عرض مشترياتها");
        acts.add(() -> a.startActivity(new Intent(a, ReportsActivity.class)
                .putExtra(ReportsActivity.EXTRA_CATEGORY, s.category.id)));
        double over = s.spent - s.budget();
        labels.add(over > 0.5 ? "غطِّ التجاوز (" + Money.fmt(over) + ") من فئة أخرى" : "أضف لها مبلغاً من فئة أخرى");
        acts.add(() -> move(a, s, true, over > 0.5 ? over : 0, done));
        double left = s.budget() - s.spent;
        if (left > 0.5) {
            labels.add("انقل من باقيها (" + Money.fmt(left) + ") إلى فئة أخرى");
            acts.add(() -> move(a, s, false, 0, done));
        }
        new AlertDialog.Builder(a).setTitle(s.category.name)
                .setItems(labels.toArray(new String[0]), (d, w) -> acts.get(w).run()).show();
    }

    /** @param into true: إلى هذه الفئة من غيرها، false: من هذه الفئة إلى غيرها */
    static void move(Activity a, Budget.CatState s, boolean into, double suggest, Runnable done) {
        Data d = Store.get(a);
        Cycle cy = d.cycle(java.time.LocalDate.now());
        Budget b = d.budget(cy);
        List<Budget.CatState> others = new ArrayList<>();
        for (Category c : d.visibleCategories()) {
            if (c.id == s.category.id || c.id == Category.CASH) continue;
            Budget.CatState o = b.categories.get(c.id);
            if (o == null) continue;
            if (into && o.budget() - o.spent <= 0.5) continue; // لا باقي فيها
            others.add(o);
        }
        if (others.isEmpty()) {
            Toast.makeText(a, into ? "لا توجد فئة فيها باقٍ من ميزانيتها. حدّد ميزانيات الفئات أولاً."
                    : "لا توجد فئات أخرى", Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = new String[others.size()];
        for (int i = 0; i < names.length; i++) {
            Budget.CatState o = others.get(i);
            names[i] = o.category.name + (o.budget() > 0 ? " (باقي " + Money.fmt(Math.max(0, o.budget() - o.spent)) + ")" : "");
        }
        Form f = new Form(a, into ? "إلى «" + s.category.name + "»" : "من «" + s.category.name + "»");
        int[] sel = {0};
        f.ui.choiceRow(f.body, into ? "من فئة" : "إلى فئة", names, sel, null);
        f.ui.label(f.body, "المبلغ (ريال)");
        double def = into ? suggest : Math.max(0, s.budget() - s.spent);
        EditText amount = f.ui.money(f.body, Math.round(def));
        f.ui.hint(f.body, "النقل لهذه الدورة فقط، ولا يغيّر المتبقي من الراتب: يغيّر توزيعه بين الفئات.");
        f.show("نقل", () -> {
            double v = Ui.read(amount, -1);
            if (v <= 0) {
                amount.setError("أدخل المبلغ");
                return false;
            }
            long other = others.get(sel[0]).category.id;
            if (into) d.moveBudget(cy, other, s.category.id, v);
            else d.moveBudget(cy, s.category.id, other, v);
            Store.save(a);
            if (done != null) done.run();
            return true;
        });
    }

    /** إضافة قاعدة أو تعديلها */
    static void rule(Activity a, Data.Rule existing, String match, long category, Runnable done) {
        Data d = Store.get(a);
        Data.Rule r = existing != null ? existing : new Data.Rule();
        Form f = new Form(a, existing != null ? "تعديل القاعدة" : "قاعدة تصنيف");
        f.ui.label(f.body, "إذا احتوى اسم المتجر على");
        EditText m = f.ui.field(f.body, existing != null ? r.match : match, "مثلاً: KAFE أو SASCO");
        m.setTextDirection(android.view.View.TEXT_DIRECTION_ANY_RTL);
        List<Category> cats = new ArrayList<>(d.visibleCategories());
        String[] names = new String[cats.size()];
        int[] sel = {0};
        long want = existing != null ? r.category : category;
        for (int i = 0; i < names.length; i++) {
            names[i] = cats.get(i).name;
            if (cats.get(i).id == want) sel[0] = i;
        }
        f.ui.choiceRow(f.body, "تصبح فئته", names, sel, null);
        f.ui.label(f.body, "ويظهر باسم (اختياري)");
        EditText rename = f.ui.field(f.body, r.rename, "مثلاً: ساسكو");
        f.ui.hint(f.body, "تنطبق على رسائل البنك القادمة، وعلى مشتريات هذه الدورة التي تطابقها.");
        if (existing != null) {
            f.extra("حذف", () -> {
                d.rules.remove(existing);
                Store.save(a);
                if (done != null) done.run();
            });
        }
        f.show("حفظ", () -> {
            String t = m.getText().toString().trim();
            if (t.length() < 2) {
                m.setError("حرفان على الأقل");
                return false;
            }
            r.match = t;
            r.category = cats.get(sel[0]).id;
            r.rename = rename.getText().toString().trim();
            if (existing == null) d.rules.add(0, r);
            int n = d.applyRule(r, d.cycle(java.time.LocalDate.now()));
            Store.save(a);
            Toast.makeText(a, n > 0 ? "حُفظت القاعدة وطُبّقت على " + Ar.ops(n) + " في هذه الدورة" : "حُفظت القاعدة",
                    Toast.LENGTH_SHORT).show();
            if (done != null) done.run();
            return true;
        });
    }

    /** تقسيم فاتورة دفعتها عن آخرين: نصيبك مصروف، ونصيبهم سلفة لك */
    static void splitWithFriends(Activity a, Txn t, Runnable done) {
        Data d = Store.get(a);
        Form f = new Form(a, "تقسيم " + Money.sar(t.amount) + " مع آخرين");
        f.ui.label(f.body, "أسماء الآخرين (افصل بينها بفاصلة)");
        EditText names = f.ui.field(f.body, "", "مثلاً: خالد، فهد");
        f.ui.label(f.body, "نصيبي (ريال)");
        EditText mine = f.ui.money(f.body, Math.round(t.amount / 2 * 100) / 100.0);
        f.ui.hint(f.body, "يُقسم الباقي بالتساوي عليهم ويُسجَّل سلفة لك عند كل واحد، وعند سدادهم اضغط «استلام» في الديون والسلف.");
        names.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) {
            }

            public void onTextChanged(CharSequence s, int x, int y, int z) {
            }

            public void afterTextChanged(android.text.Editable e) {
                int n = names(e.toString()).size();
                if (n > 0) mine.setText(Ui.plain(Math.round(t.amount / (n + 1) * 100) / 100.0));
            }
        });
        f.show("تقسيم", () -> {
            double v = Ui.read(mine, -1);
            if (v < 0 || v >= t.amount) {
                mine.setError("أقل من " + Money.fmt(t.amount));
                return false;
            }
            List<Debt> made = d.splitWithFriends(t, v, names(names.getText().toString()));
            Store.save(a);
            Toast.makeText(a, "نصيبك " + Money.sar(v) + "، وسُجّلت " + made.size() + " سلفة لك", Toast.LENGTH_LONG).show();
            if (done != null) done.run();
            return true;
        });
    }

    static List<String> names(String s) {
        List<String> l = new ArrayList<>();
        for (String p : s.split("[،,؛;]")) if (!p.trim().isEmpty()) l.add(p.trim());
        return l;
    }
}
