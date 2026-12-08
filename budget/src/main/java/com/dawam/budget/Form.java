package com.dawam.budget;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.function.BooleanSupplier;

/** نافذة نموذج: محتوى قابل للتمرير وزر حفظ لا يغلق النافذة إلا إذا نجح التحقق */
final class Form {
    final Activity a;
    final Ui ui;
    final LinearLayout body;
    private final AlertDialog.Builder builder;
    private Runnable neutral;
    private String neutralText;

    Form(Activity a, String title) {
        this.a = a;
        this.ui = new Ui(a);
        ScrollView sv = new ScrollView(a);
        body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(ui.dp(20), ui.dp(4), ui.dp(20), ui.dp(12));
        sv.addView(body);
        builder = new AlertDialog.Builder(a).setTitle(title).setView(sv);
    }

    /** زر إضافي (مثل الحذف) */
    Form extra(String text, Runnable r) {
        neutralText = text;
        neutral = r;
        return this;
    }

    /** @param onSave يعيد true إذا حُفظ (فتُغلق النافذة) */
    AlertDialog show(String saveText, BooleanSupplier onSave) {
        builder.setPositiveButton(saveText, null).setNegativeButton("إلغاء", null);
        if (neutral != null) builder.setNeutralButton(neutralText, null);
        AlertDialog dlg = builder.create();
        dlg.setOnShowListener(x -> {
            Button ok = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
            ok.setOnClickListener(v -> {
                if (onSave.getAsBoolean()) dlg.dismiss();
            });
            if (neutral != null) {
                Button n = dlg.getButton(AlertDialog.BUTTON_NEUTRAL);
                n.setTextColor(a.getColor(R.color.bad));
                n.setOnClickListener(v -> {
                    dlg.dismiss();
                    neutral.run();
                });
            }
        });
        dlg.show();
        return dlg;
    }

    static void confirm(Activity a, String msg, String yes, Runnable r) {
        new AlertDialog.Builder(a).setMessage(msg).setPositiveButton(yes, (d, w) -> r.run())
                .setNegativeButton("إلغاء", null).show();
    }
}
