package com.dawam.tracker;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** معالج الإعداد عند أول تشغيل: خطوات بسيطة متتالية */
public class SetupActivity extends Activity {
    private static final int STEPS = 6;
    private static final int REQ_BASIC = 1, REQ_BACKGROUND = 2;

    private Ui ui;
    private Config cfg;
    private int step;
    private boolean askedBasic, askedBackground;

    private LinearLayout content;
    private Button back, next;
    private TextView progress;

    // حقول الخطوات
    private RadioGroup detect;
    private EditText ssid, hours, salary, name;
    private TextView locationText;
    private final CheckBox[] dayBoxes = new CheckBox[SettingsActivity.WEEK.length];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ui = new Ui(this);
        cfg = SettingsStore.load(this);
        if (savedInstanceState != null) step = savedInstanceState.getInt("step");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(LinearLayout.LAYOUT_DIRECTION_RTL);

        progress = new TextView(this);
        progress.setTextColor(getColor(R.color.muted));
        progress.setPadding(ui.dp(20), ui.dp(14), ui.dp(20), 0);
        root.addView(progress);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(20));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(16));
        bar.setGravity(Gravity.CENTER_VERTICAL);
        back = new Button(this, null, 0, R.style.SecondaryButton);
        back.setText("السابق");
        back.setOnClickListener(v -> go(step - 1));
        next = new Button(this, null, 0, R.style.PrimaryButton);
        next.setOnClickListener(v -> onNext());
        LinearLayout.LayoutParams lpBack = new LinearLayout.LayoutParams(0, ui.dp(52), 1);
        lpBack.setMarginEnd(ui.dp(8));
        bar.addView(back, lpBack);
        bar.addView(next, new LinearLayout.LayoutParams(0, ui.dp(52), 2));
        root.addView(bar);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render(); // تحديث حالة الصلاحيات بعد العودة من الإعدادات
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        collect();
        SettingsStore.save(this, cfg);
        out.putInt("step", step);
    }

    private void go(int s) {
        collect();
        step = Math.max(0, Math.min(STEPS - 1, s));
        render();
    }

    private void onNext() {
        collect();
        if (step == 2 && !validateDetection()) return;
        if (step == STEPS - 1) {
            finishSetup();
            return;
        }
        SettingsStore.save(this, cfg);
        go(step + 1);
    }

    /* ------------------------- الخطوات ------------------------- */

    private void render() {
        collect(); // حفظ ما كتبه المستخدم قبل إعادة بناء الخطوة
        content.removeAllViews();
        detect = null;
        ssid = hours = salary = name = null;
        locationText = null;
        progress.setText("الخطوة " + (step + 1) + " من " + STEPS);
        back.setVisibility(step == 0 ? android.view.View.INVISIBLE : android.view.View.VISIBLE);
        next.setText(step == 0 ? "ابدأ الإعداد" : step == STEPS - 1 ? "ابدأ الاستخدام" : "التالي");
        switch (step) {
            case 0: welcome(); break;
            case 1: permissions(); break;
            case 2: detection(); break;
            case 3: background(); break;
            case 4: work(); break;
            default: done(); break;
        }
    }

    private void welcome() {
        ui.heading(content, "مرحباً بك في سجل الدوام");
        ui.body(content, "\nيسجّل التطبيق حضورك وانصرافك تلقائياً عند وصولك إلى العمل ومغادرته، "
                + "ويحسب الأوفر تايم وقيمته، ويحفظ تقريراً شهرياً بصيغة Excel وPDF.\n\n"
                + "سنحتاج دقيقة واحدة لضبط بعض الإعدادات.");
        ui.label(content, "\nهل أعدت تثبيت التطبيق ولديك نسخة احتياطية؟");
        ui.secondary(content, "استعادة نسخة احتياطية", v -> BackupActions.pickFile(this));
    }

    private void permissions() {
        ui.heading(content, "الصلاحيات الأساسية");
        ui.body(content, "\nأندرويد يشترط صلاحية الموقع لقراءة اسم شبكة الوايفاي. "
                + "التطبيق لا يرسل موقعك إلى أي مكان؛ كل البيانات تبقى في جوالك.");
        ui.statusRow(content, WifiUtil.hasFineLocation(this), "صلاحية الموقع", "منح صلاحية الموقع",
                v -> requestBasic());
        ui.statusRow(content, notificationsOk(), "صلاحية الإشعارات", "منح صلاحية الإشعارات",
                v -> requestBasic());
    }

    private void detection() {
        ui.heading(content, "كيف نعرف أنك في العمل؟");
        detect = ui.radios(content, SettingsActivity.DETECT_OPTIONS, cfg.detectMode);

        ui.label(content, "اسم شبكة الوايفاي في العمل");
        if (!cfg.hasSsid()) {
            String cur = WifiUtil.currentSsid(this);
            if (!cur.isEmpty()) cfg.ssid = cur;
        }
        ssid = ui.edit(content, cfg.ssid, InputType.TYPE_CLASS_TEXT, "مثال: Company-WiFi");
        ssid.setTextDirection(TextView.TEXT_DIRECTION_LTR);
        ui.secondary(content, "استخدام الشبكة المتصل بها الآن", v -> {
            String cur = WifiUtil.currentSsid(this);
            if (cur.isEmpty()) toast("لست متصلاً بالوايفاي، أو الموقع مغلق");
            else ssid.setText(cur);
        });

        ui.label(content, "موقع العمل (اختياري مع الوايفاي)");
        locationText = ui.body(content, locationDescription());
        ui.secondary(content, "حفظ موقعي الحالي كموقع العمل", v -> captureLocation());
        ui.label(content, "نصيحة: إذا لم تكن في العمل الآن يمكنك إكمال هذه الخطوة لاحقاً من الإعدادات.");
    }

    private void background() {
        ui.heading(content, "ليعمل التطبيق وهو مغلق");
        ui.statusRow(content, WifiUtil.hasBackgroundLocation(this),
                "الموقع «طوال الوقت»", "السماح طوال الوقت", v -> requestBackground());
        ui.statusRow(content, WifiUtil.isLocationEnabled(this),
                "خدمة الموقع (GPS) مفعّلة", "تشغيل خدمة الموقع",
                v -> startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
        ui.statusRow(content, batteryOk(),
                "مستثنى من توفير البطارية", "استثناء التطبيق", v -> requestBattery());
        ui.label(content, "\nبدون هذه الخطوات قد لا يُسجَّل الحضور والانصراف إلا عند فتح التطبيق.");
    }

    private void work() {
        ui.heading(content, "دوامك وراتبك");
        ui.label(content, "ساعات الدوام الرسمية يومياً");
        hours = ui.number(content, Calc.minutesToHours(cfg.workMinutes), true);
        ui.label(content, "أيام الدوام");
        for (int i = 0; i < SettingsActivity.WEEK.length; i++) {
            dayBoxes[i] = ui.check(content, SettingsActivity.WEEK_NAMES[i],
                    (cfg.workDaysMask & Config.bit(SettingsActivity.WEEK[i])) != 0);
        }
        ui.label(content, "الراتب الأساسي بالريال لحساب قيمة الأوفر تايم (اختياري)");
        salary = ui.number(content, cfg.salary > 0 ? SettingsActivity.plain(cfg.salary) : "", true);
        ui.label(content, "اسمك (يظهر في التقارير، اختياري)");
        name = ui.edit(content, cfg.employeeName, InputType.TYPE_CLASS_TEXT, "");
        ui.label(content, "يمكن تعديل الأوقات ونوافذ الحضور والانصراف لاحقاً من الإعدادات.");
    }

    private void done() {
        ui.heading(content, "كل شيء جاهز ✓");
        List<String> lines = new ArrayList<>();
        if (cfg.usesWifi() && cfg.hasSsid()) lines.add("• شبكة العمل: " + cfg.ssid);
        if (cfg.usesLocation() && cfg.hasWorkLocation()) lines.add("• موقع العمل محفوظ (نصف قطر " + cfg.workRadius + " م)");
        if (!cfg.detectionConfigured()) lines.add("• لم يُحدَّد مكان العمل بعد: أكمله من الإعدادات");
        lines.add("• الدوام " + Calc.minutesToHours(cfg.workMinutes) + " ساعات");
        lines.add("• الحضور التلقائي " + Calc.time(cfg.inStart) + "–" + Calc.time(cfg.inEnd)
                + (cfg.lateCheckIn ? " (والمتأخر حتى " + Calc.time(cfg.outStart) + ")" : ""));
        lines.add("• الانصراف التلقائي " + Calc.time(cfg.outStart) + "–" + Calc.time(cfg.outEnd)
                + " بعد مهلة " + cfg.graceMinutes + " دقيقة");
        if (cfg.hourlyRate() > 0) {
            lines.add("• أجر الساعة " + ReportBuilder.money(cfg.hourlyRate()) + " ريال، والأوفر تايم × " + cfg.otRate);
        }
        ui.body(content, "\n" + String.join("\n", lines));
        ui.label(content, "\nأضف ويدجت «سجل الدوام» إلى الشاشة الرئيسية لتسجيل الحضور والانصراف بلمسة.");
    }

    /* ------------------------- جمع القيم ------------------------- */

    private void collect() {
        if (detect != null) cfg.detectMode = Ui.selectedIndex(detect);
        if (ssid != null) cfg.ssid = ssid.getText().toString().trim();
        if (hours != null) {
            int m = Calc.hoursToMinutes(hours.getText().toString(), -1);
            if (m > 0) cfg.workMinutes = m;
            int mask = 0;
            for (int i = 0; i < dayBoxes.length; i++) {
                if (dayBoxes[i] != null && dayBoxes[i].isChecked()) mask |= Config.bit(SettingsActivity.WEEK[i]);
            }
            cfg.workDaysMask = mask;
        }
        if (salary != null) {
            double s = SettingsActivity.parseDouble(salary, -1);
            if (s >= 0) cfg.salary = s;
        }
        if (name != null) cfg.employeeName = name.getText().toString().trim();
    }

    private boolean validateDetection() {
        if (cfg.detectMode == Config.DETECT_WIFI && !cfg.hasSsid()) {
            toast("أدخل اسم شبكة العمل، أو اختر «موقع العمل»");
            return false;
        }
        if (cfg.detectMode == Config.DETECT_LOCATION && !cfg.hasWorkLocation()) {
            toast("احفظ موقع العمل وأنت في مكان العمل، أو اختر «شبكة الوايفاي»");
            return false;
        }
        return true;
    }

    private void finishSetup() {
        SettingsStore.save(this, cfg);
        new State(this).setSetupDone(true);
        Alarms.scheduleAll(this);
        WifiMonitorService.sync(this, true);
        ReportWriter.write(this);
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }

    /* ------------------------- الصلاحيات ------------------------- */

    private boolean notificationsOk() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean batteryOk() {
        PowerManager pm = getSystemService(PowerManager.class);
        return pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void requestBasic() {
        if (askedBasic && !WifiUtil.hasFineLocation(this)
                && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            openAppSettings();
            return;
        }
        askedBasic = true;
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
        perms.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS);
        requestPermissions(perms.toArray(new String[0]), REQ_BASIC);
    }

    private void requestBackground() {
        if (!WifiUtil.hasFineLocation(this)) {
            toast("امنح صلاحية الموقع أولاً (الخطوة 2)");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("الموقع في الخلفية")
                .setMessage("في الصفحة التالية اختر:\n«السماح طوال الوقت»")
                .setPositiveButton("متابعة", (d, w) -> {
                    if (askedBackground) {
                        openAppSettings();
                    } else {
                        askedBackground = true;
                        requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION}, REQ_BACKGROUND);
                    }
                })
                .setNegativeButton("لاحقاً", null)
                .show();
    }

    private void requestBattery() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    private void openAppSettings() {
        toast("افتح «الأذونات» وامنح الصلاحية المطلوبة");
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        render();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == BackupActions.REQ_RESTORE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            BackupActions.restore(this, data.getData(), () -> {
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
                finish();
            });
        }
    }

    /* ------------------------- الموقع ------------------------- */

    private void captureLocation() {
        if (!WifiUtil.hasFineLocation(this)) {
            toast("امنح صلاحية الموقع أولاً (الخطوة 2)");
            return;
        }
        if (!WifiUtil.isLocationEnabled(this)) {
            toast("شغّل خدمة الموقع (GPS) أولاً");
            return;
        }
        if (locationText != null) locationText.setText("جارٍ تحديد موقعك…");
        Presence.currentLocation(this, l -> {
            if (l != null) {
                cfg.workLat = l.getLatitude();
                cfg.workLon = l.getLongitude();
                SettingsStore.save(this, cfg);
            } else {
                toast("تعذّر تحديد الموقع، حاول مجدداً");
            }
            if (locationText != null) locationText.setText(locationDescription());
        });
    }

    private String locationDescription() {
        return cfg.hasWorkLocation()
                ? String.format(Locale.US, "✓ محفوظ (%.5f, %.5f)", cfg.workLat, cfg.workLon)
                : "غير محدد";
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
