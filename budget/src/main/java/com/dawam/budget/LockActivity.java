package com.dawam.budget;

import android.app.Activity;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.InputType;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** شاشة القفل: الرمز، أو البصمة إن كانت مفعّلة */
public class LockActivity extends Activity {
    private Ui ui;
    private EditText pin;
    private int wrong;
    private long blockedUntil;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("ميزانيتي");
        ui = new Ui(this);
        LinearLayout col = ui.page();
        LinearLayout c = ui.card(col);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        ((LinearLayout.LayoutParams) c.getLayoutParams()).topMargin = ui.dp(40);
        c.addView(ui.iconBox(R.drawable.ic_lock, R.color.t_teal, 72, 18, true));
        TextView t = ui.title(c, "ميزانيتي مقفل");
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, ui.dp(14), 0, 0);
        TextView h = ui.hint(c, "أدخل رمز القفل");
        h.setGravity(Gravity.CENTER);
        pin = ui.edit(c, "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD, "••••");
        pin.setGravity(Gravity.CENTER);
        pin.setTextSize(26);
        pin.setImeOptions(EditorInfo.IME_ACTION_DONE);
        pin.setOnEditorActionListener((v, id, e) -> {
            tryPin();
            return true;
        });
        ui.primary(c, "فتح", v -> tryPin());
        Settings s = Store.get(this).settings;
        if (s.lockBiometric && Lock.biometricAvailable(this)) {
            Button bio = ui.secondary(c, "فتح بالبصمة", v -> biometric());
            bio.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_finger, 0, 0, 0);
            bio.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.primary)));
            pin.post(this::biometric);
        } else {
            pin.requestFocus();
        }
        TextView forgot = ui.hint(col, "نسيت الرمز؟ امسح بيانات «ميزانيتي» من إعدادات الجوال ثم استعد النسخة "
                + "الاحتياطية من مجلد Download/Mizanyati، فتعود بياناتك بدون قفل.");
        forgot.setGravity(Gravity.CENTER);
        forgot.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), 0);
    }

    private void tryPin() {
        long now = System.currentTimeMillis();
        if (now < blockedUntil) {
            pin.setError("حاول بعد " + ((blockedUntil - now) / 1000 + 1) + " ثانية");
            return;
        }
        if (Lock.check(Store.get(this).settings, pin.getText().toString().trim())) {
            done();
            return;
        }
        wrong++;
        pin.setText("");
        if (wrong % 5 == 0) {
            blockedUntil = now + 30_000;
            pin.setError("محاولات كثيرة، انتظر 30 ثانية");
        } else {
            pin.setError("رمز غير صحيح");
        }
    }

    private void biometric() {
        if (isFinishing()) return;
        new BiometricPrompt.Builder(this)
                .setTitle("فتح ميزانيتي")
                .setNegativeButton("استخدام الرمز", getMainExecutor(), (d, w) -> pin.requestFocus())
                .build()
                .authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                        done();
                    }
                });
    }

    private void done() {
        Lock.unlocked();
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    public void onBackPressed() {
        finishAffinity();
    }
}
