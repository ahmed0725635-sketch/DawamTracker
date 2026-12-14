package com.dawam.budget;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** «ما هذه العملية؟»: تصنيف عملية من رسالة البنك بضغطة حتى لا تُحسب خطأً أو مرتين */
final class Review {
    private Review() {
    }

    /** سبب طلب المراجعة (سطر قصير) */
    static String reason(Data d, Txn t) {
        String low = t.note.toLowerCase(java.util.Locale.ROOT);
        if (t.note.contains("(") && t.note.matches(".*\\((USD|EUR|GBP|AED|KWD|BHD|QAR|OMR|JOD|EGP|TRY) .*"))
            return "بعملة أجنبية: المبلغ بالريال تقديري، عدّله إذا اختلف";
        for (String w : new String[]{"tabby", "tamara", "تابي", "تمارا", "mispay", "tamam"})
            if (low.contains(w)) return "شراء بالتقسيط؟";
        if (low.contains("حوالة") || low.contains("تحويل") || low.contains("transfer")) return "حوالة: لمن كانت؟";
        if (low.contains("شحن") || low.contains("محفظة")) return "شحن محفظة: غالباً ليس مصروفاً";
        if (t.amount >= d.settings.reviewAbove) return "مبلغ كبير: تأكد أنه ليس التزاماً أو ادخاراً";
        return "تأكد من نوعها";
    }

    /** نافذة الاختيار */
    static void show(Activity a, Txn t, Runnable done) {
        Data d = Store.get(a);
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        Runnable finish = () -> {
            Store.save(a);
            Notifier.cancelTxn(a, t.id);
            if (done != null) done.run();
        };
        labels.add("مصروف (" + d.category(t.category).name + ")");
        acts.add(() -> {
            d.confirmExpense(t, t.category);
            finish.run();
        });
        labels.add("مصروف بفئة أخرى أو مبلغ مختلف…");
        acts.add(() -> {
            t.review = false;
            Store.save(a);
            Notifier.cancelTxn(a, t.id);
            a.startActivity(new android.content.Intent(a, AddActivity.class).putExtra(AddActivity.EXTRA_ID, t.id));
            if (done != null) done.run();
        });
        labels.add("تحويل لحسابي أو شحن محفظتي (ليس مصروفاً)");
        acts.add(() -> {
            d.markTransfer(t);
            finish.run();
            Toast.makeText(a, "لن يُحسب مصروفاً، وسيتذكر التطبيق هذا المستفيد", Toast.LENGTH_SHORT).show();
        });
        for (Debt db : d.debts) {
            if (db.direction != Debt.I_OWE || db.rest() <= 0) continue;
            labels.add("سداد دين: " + db.person + " (باقي " + Money.fmt(db.rest()) + ")");
            acts.add(() -> {
                d.resolveDebt(t, db);
                finish.run();
            });
        }
        Cycle cy = d.cycle(t.date());
        Budget b = d.budget(cy);
        for (Budget.Due due : b.dues) {
            if (due.paid) continue;
            Commitment c = due.commitment;
            labels.add("التزام: " + c.name + " (" + Money.fmt(c.amount) + ")");
            acts.add(() -> {
                d.resolveCommitment(t, c);
                finish.run();
            });
        }
        for (Goal g : d.goals) {
            labels.add("ادخار في: " + g.name);
            acts.add(() -> {
                d.resolveGoal(t, g);
                finish.run();
            });
        }
        labels.add("شراء بالتقسيط (تابي، تمارا…)");
        acts.add(() -> installment(a, t, finish));
        new AlertDialog.Builder(a)
                .setTitle(Money.sar(t.amount) + " • " + (t.note.isEmpty() ? "ما هذه العملية؟" : t.note))
                .setItems(labels.toArray(new String[0]), (dlg, which) -> acts.get(which).run())
                .setNegativeButton("لاحقاً", null)
                .show();
    }

    private static void installment(Activity a, Txn t, Runnable finish) {
        Data d = Store.get(a);
        Form f = new Form(a, "تقسيط " + Money.sar(t.amount));
        f.ui.label(f.body, "كم قسطاً باقياً بعد هذا؟");
        EditText n = f.ui.number(f.body, "3", false);
        f.ui.label(f.body, "الاسم");
        EditText name = f.ui.field(f.body, "تقسيط: " + t.note, "");
        f.ui.hint(f.body, "يُنشأ التزام شهري بنفس المبلغ ينتهي بآخر قسط، وتُربط به رسائل الأقساط القادمة.");
        f.show("حفظ", () -> {
            int k = Ui.readInt(n, -1);
            if (k < 1 || k > 24) {
                n.setError("من 1 إلى 24");
                return false;
            }
            d.installment(t, k, name.getText().toString());
            finish.run();
            return true;
        });
    }

    /** يحدد عملية من الإشعار مباشرة */
    static boolean quick(Data d, Txn t, boolean transfer) {
        if (t == null || !t.review) return false;
        if (transfer) d.markTransfer(t);
        else d.confirmExpense(t, t.category);
        return true;
    }
}
