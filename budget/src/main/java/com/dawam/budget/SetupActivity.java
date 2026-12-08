package com.dawam.budget;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.YearMonth;

/** معالج الإعداد: الراتب ويومه، موعد صرف الأوفر تايم، ثم رسائل البنك والإشعارات */
public class SetupActivity extends Activity {
    private static final int STEPS = 3;
    private Ui ui;
    private int step;
    private EditText salary, payday;
    private RadioGroup delay;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("إعداد ميزانيتي");
        ui = new Ui(this);
        show();
    }

    private void show() {
        com.dawam.budget.Settings s = Store.get(this).settings;
        LinearLayout col = ui.page();
        dots(col);
        LinearLayout c = ui.card(col);
        switch (step) {
            case 0:
                ui.hero(c, R.drawable.ic_wallet, R.color.t_green, "راتبك");
                ui.body(c, "يبدأ حساب الميزانية من يوم نزول الراتب حتى اليوم الذي قبل الراتب التالي.")
                        .setGravity(Gravity.CENTER);
                ui.label(c, "صافي الراتب الشهري (ريال)");
                salary = ui.money(c, s.salary);
                ui.label(c, "يوم نزول الراتب");
                payday = ui.number(c, String.valueOf(s.payday), false);
                ui.primary(col, "التالي", v -> {
                    double sal = Ui.read(salary, -1);
                    int pd = Ui.readInt(payday, -1);
                    if (sal <= 0) {
                        salary.setError("أدخل الراتب");
                        return;
                    }
                    if (pd < 1 || pd > 31) {
                        payday.setError("من 1 إلى 31");
                        return;
                    }
                    s.salary = sal;
                    s.payday = pd;
                    Store.save(this);
                    next();
                });
                break;
            case 1:
                ui.hero(c, R.drawable.ic_trend, R.color.t_purple, "الأوفر تايم");
                int status = Overtime.refresh(this);
                ui.body(c, status == Overtime.LINKED
                        ? "تم الربط مع «سجل الدوام»: يُقرأ مبلغ الأوفر تايم لكل شهر تلقائياً."
                        : "ثبّت «سجل الدوام» ليُقرأ الأوفر تايم تلقائياً، أو أدخله يدوياً من الإعدادات.")
                        .setGravity(Gravity.CENTER);
                ui.label(c, "متى يُصرف الأوفر تايم؟");
                int sel = 0;
                for (int i = 0; i < SettingsActivity.DELAYS.length; i++) {
                    if (SettingsActivity.DELAYS[i] == s.overtimeDelay) sel = i;
                }
                delay = ui.radios(c, SettingsActivity.DELAY_LABELS, sel);
                YearMonth cur = Store.get(this).cycle(LocalDate.now()).month;
                ui.hint(c, "مثال: راتب " + Ar.monthName(cur.plusMonths(1)) + " يوم " + s.payday
                        + " يشمل أوفر تايم الشهر المختار أعلاه.");
                ui.primary(col, "التالي", v -> {
                    s.overtimeDelay = SettingsActivity.DELAYS[Ui.selectedIndex(delay)];
                    Store.save(this);
                    next();
                });
                break;
            default:
                ui.hero(c, R.drawable.ic_sms, R.color.t_blue, "رسائل البنك والتنبيهات");
                ui.body(c, "اختياري: يسجّل التطبيق مصاريفك تلقائياً من رسائل الشراء التي تصلك من البنك، "
                        + "ويذكّرك بالالتزامات وتجاوز الميزانيات.").setGravity(Gravity.CENTER);
                boolean smsOk = checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
                        && checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
                status(c, smsOk, "قراءة رسائل البنك", "السماح بالرسائل",
                        v -> requestPermissions(new String[]{Manifest.permission.RECEIVE_SMS,
                                Manifest.permission.READ_SMS}, SettingsActivity.REQ_SMS));
                if (Build.VERSION.SDK_INT >= 33) {
                    boolean nOk = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                            == PackageManager.PERMISSION_GRANTED;
                    status(c, nOk, "الإشعارات", "السماح بالإشعارات", v -> requestPermissions(
                            new String[]{Manifest.permission.POST_NOTIFICATIONS}, SettingsActivity.REQ_NOTIF));
                }
                ui.primary(col, "ابدأ", v -> {
                    s.setupDone = true;
                    Store.save(this);
                    ActionReceiver.schedule(this);
                    finish();
                });
        }
        if (step > 0) ui.secondary(col, "السابق", v -> {
            step--;
            show();
        });
    }

    private void status(LinearLayout p, boolean ok, String label, String action, View.OnClickListener l) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.option_bg);
        box.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        LinearLayout.LayoutParams blp = Ui.wide();
        blp.topMargin = ui.dp(12);
        p.addView(box, blp);
        LinearLayout row = ui.row(box);
        row.addView(ui.iconBox(ok ? R.drawable.ic_check : R.drawable.ic_close, ok ? R.color.t_green : R.color.t_slate,
                30, 6, true));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(15);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setTextColor(getColor(ok ? R.color.ok : R.color.text));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMarginStart(ui.dp(12));
        row.addView(t, lp);
        if (!ok) ui.secondary(box, action, l);
    }

    private void dots(LinearLayout col) {
        LinearLayout row = ui.row(col);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, ui.dp(4), 0, ui.dp(14));
        for (int i = 0; i < STEPS; i++) {
            View dot = new View(this);
            dot.setBackgroundResource(R.drawable.circle_bg);
            dot.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    getColor(i <= step ? R.color.primary : R.color.divider)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(i == step ? 26 : 10), ui.dp(10));
            lp.setMarginStart(ui.dp(4));
            lp.setMarginEnd(ui.dp(4));
            row.addView(dot, lp);
        }
    }

    private void next() {
        step = Math.min(STEPS - 1, step + 1);
        show();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == SettingsActivity.REQ_SMS) {
            boolean ok = res.length > 0;
            for (int r : res) ok &= r == PackageManager.PERMISSION_GRANTED;
            Store.get(this).settings.smsCapture = ok;
            Store.save(this);
            if (ok) SmsImport.importCycle(this);
            else SettingsActivity.explainRestricted(this);
        }
        show();
    }

    @Override
    public void onBackPressed() {
        if (step > 0) {
            step--;
            show();
        } else {
            super.onBackPressed();
        }
    }
}
