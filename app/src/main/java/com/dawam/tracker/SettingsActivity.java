package com.dawam.tracker;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.time.DayOfWeek;
import java.util.Locale;

public class SettingsActivity extends Activity {
    static final DayOfWeek[] WEEK = {
            DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY};
    static final String[] WEEK_NAMES = {
            "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};
    static final String[] DETECT_OPTIONS = {
            "شبكة الوايفاي", "موقع العمل (GPS)", "أيهما (الوايفاي أو الموقع)"};

    private static final String[] TIME_LABELS = {
            "بداية نافذة الحضور", "نهاية نافذة الحضور", "يُحسب تأخيراً بعد",
            "بداية نافذة الانصراف", "نهاية نافذة الانصراف",
            "تذكير إذا لم يُسجَّل الحضور", "إعادة الضبط إذا نُسي الانصراف"};

    static final String BREAK_HELP = "تُخصم الاستراحة من مدة البقاء قبل حساب الأوفر تايم. "
            + "مثال: دوام من 8 ص إلى 5 م فيه ساعة استراحة = 8 ساعات عمل و60 دقيقة استراحة، "
            + "فالبقاء من 6 ص إلى 5 م = 10 ساعات عمل = ساعتا أوفر تايم.";

    private Ui ui;
    private Config cfg;
    private final int[] times = new int[TIME_LABELS.length];
    private final CheckBox[] dayBoxes = new CheckBox[WEEK.length];

    private Switch sAuto, sLate, sWholeHours;
    private RadioGroup sDetect;
    private EditText sSsid, sRadius, sHours, sBreak, sGrace, sName, sSalary, sOtRate, sHolidayRate;
    private RadioGroup sPayDays;
    private TextView sPayHint;
    private int fixedPayDays;
    private TextView sLocation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);
        ui = new Ui(this);
        cfg = SettingsStore.load(this);
        build();
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutDirection(LinearLayout.LAYOUT_DIRECTION_RTL);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(24));
        scroll.addView(root);
        setContentView(scroll);

        // التسجيل التلقائي
        LinearLayout c1 = ui.section(root, "التسجيل التلقائي", R.drawable.ic_wifi, R.color.t_teal);
        sAuto = ui.toggle(c1, "تشغيل الحضور والانصراف التلقائي", cfg.autoEnabled);
        ui.label(c1, "طريقة معرفة أنك في العمل");
        sDetect = ui.radios(c1, DETECT_OPTIONS, cfg.detectMode);

        ui.label(c1, "اسم شبكة الوايفاي في العمل (أكثر من شبكة: افصل بينها بفاصلة)");
        sSsid = ui.edit(c1, cfg.ssid, InputType.TYPE_CLASS_TEXT, "مثال: Company-WiFi");
        sSsid.setTextDirection(TextView.TEXT_DIRECTION_LTR);
        ui.secondary(c1, "استخدام الشبكة المتصل بها الآن", v -> useCurrentNetwork());

        ui.label(c1, "موقع العمل");
        sLocation = ui.body(c1, "");
        showLocation();
        ui.secondary(c1, "حفظ موقعي الحالي كموقع العمل", v -> captureLocation());
        ui.label(c1, "نصف قطر منطقة العمل (متر)");
        sRadius = ui.number(c1, String.valueOf(cfg.workRadius), false);

        // أوقات الدوام
        LinearLayout c2 = ui.section(root, "أوقات الدوام", R.drawable.ic_clock, R.color.t_blue);
        ui.label(c2, "ساعات العمل الرسمية يومياً بدون الاستراحة (مثال: 8 أو 8.5)");
        sHours = ui.number(c2, Calc.minutesToHours(cfg.workMinutes), true);
        ui.label(c2, "الاستراحة غير المحسوبة من العمل (دقيقة، 0 إن لم توجد)");
        sBreak = ui.number(c2, String.valueOf(cfg.breakMinutes), false);
        ui.label(c2, BREAK_HELP);
        ui.label(c2, "مهلة الانصراف بعد الخروج (دقيقة)");
        sGrace = ui.number(c2, String.valueOf(cfg.graceMinutes), false);
        sLate = ui.toggle(c2, "تسجيل الحضور المتأخر تلقائياً (بعد نافذة الحضور)", cfg.lateCheckIn);
        int[] values = {cfg.inStart, cfg.inEnd, cfg.lateAfter, cfg.outStart, cfg.outEnd, cfg.reminderAt, cfg.resetAt};
        System.arraycopy(values, 0, times, 0, times.length);
        ui.label(c2, "النوافذ والتنبيهات");
        for (int i = 0; i < TIME_LABELS.length; i++) ui.timeRow(c2, TIME_LABELS[i], times, i);

        // أيام الدوام
        LinearLayout c3 = ui.section(root, "أيام الدوام", R.drawable.ic_calendar, R.color.t_purple);
        ui.label(c3, "العمل في أيام العطلة يُحسب كله أوفر تايم");
        System.arraycopy(ui.dayChips(c3, WEEK_NAMES, workDays(cfg)), 0, dayBoxes, 0, WEEK.length);

        // الراتب
        LinearLayout c4 = ui.section(root, "قيمة الأوفر تايم", R.drawable.ic_money, R.color.t_green);
        ui.label(c4, "اسم الموظف (يظهر في التقارير)");
        sName = ui.edit(c4, cfg.employeeName, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS, "");
        ui.label(c4, "الراتب الأساسي الشهري بالريال (اتركه 0 إن لم ترد حساب المبلغ)");
        sSalary = ui.number(c4, plain(cfg.salary), true);
        ui.label(c4, "أجر الساعة = الراتب ÷ عدد أيام الشهر ÷ ساعات الدوام. عدد أيام الشهر:");
        fixedPayDays = cfg.salaryDivisorDays > 0 ? cfg.salaryDivisorDays : 30;
        sPayDays = ui.radios(c4, new String[]{
                "تلقائي: أيام الدوام الفعلية في كل شهر",
                fixedPayDays == 30 ? "ثابت: 30 يوماً لكل شهر (طريقة نظام العمل)"
                        : "ثابت: " + fixedPayDays + " يوماً لكل شهر"},
                cfg.autoPayDays() ? 0 : 1);
        sPayHint = ui.body(c4, "");
        sPayHint.setTextColor(getColor(R.color.ok));
        sPayDays.setOnCheckedChangeListener((g, id) -> updatePayHint());
        android.text.TextWatcher watcher = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) { updatePayHint(); }
        };
        sSalary.addTextChangedListener(watcher);
        sHours.addTextChangedListener(watcher);
        for (CheckBox b : dayBoxes) b.setOnCheckedChangeListener((v, c) -> updatePayHint());
        ui.label(c4, "معامل الأوفر تايم في أيام الدوام (نظام العمل: 1.5)");
        sOtRate = ui.number(c4, plain(cfg.otRate), true);
        ui.label(c4, "معامل الأوفر تايم في أيام العطلة");
        sHolidayRate = ui.number(c4, plain(cfg.holidayRate), true);
        sOtRate.addTextChangedListener(watcher);
        sWholeHours = ui.toggle(c4, "احسب الأوفر تايم بالساعات الكاملة فقط", cfg.wholeHours);
        ui.body(c4, "كسور الساعة في كل يوم لا تُحسب: 2:05 و2:50 تُحسبان ساعتين، و0:45 لا تُحسب.");
        updatePayHint();

        // النسخ الاحتياطي
        LinearLayout c5 = ui.section(root, "النسخ الاحتياطي", R.drawable.ic_save, R.color.t_amber);
        TextView backupInfo = ui.body(c5, "تُحفظ نسخة تلقائياً بعد كل تغيير في الملف:\nDownload/Dawam/"
                + ReportWriter.BACKUP_NAME + "\nبعد إعادة تثبيت التطبيق استعدها من هنا أو من معالج الإعداد.");
        backupInfo.setTextDirection(TextView.TEXT_DIRECTION_RTL);
        ui.secondary(c5, "حفظ نسخة الآن", v -> BackupActions.backupNow(this));
        ui.secondary(c5, "استعادة من نسخة احتياطية", v -> BackupActions.pickFile(this));
        ui.secondary(c5, "تشغيل معالج الإعداد من جديد", v -> {
            startActivity(new Intent(this, SetupActivity.class));
            finish();
        });

        ui.primary(root, "حفظ", v -> save());
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == BackupActions.REQ_RESTORE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            BackupActions.restore(this, data.getData(), this::finish);
        }
    }

    /* ------------------------- الشبكة والموقع ------------------------- */

    private boolean ensureLocationPermission() {
        if (WifiUtil.hasFineLocation(this)) return true;
        requestPermissions(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
        return false;
    }

    private void useCurrentNetwork() {
        if (!ensureLocationPermission()) return;
        String ssid = WifiUtil.currentSsid(this);
        if (ssid.isEmpty()) {
            Toast.makeText(this, "لست متصلاً بالوايفاي، أو خدمة الموقع مغلقة", Toast.LENGTH_LONG).show();
        } else {
            sSsid.setText(ssid);
        }
    }

    private void captureLocation() {
        if (!ensureLocationPermission()) return;
        if (!WifiUtil.isLocationEnabled(this)) {
            Toast.makeText(this, "شغّل خدمة الموقع (GPS) أولاً", Toast.LENGTH_LONG).show();
            return;
        }
        sLocation.setText("جارٍ تحديد موقعك…");
        Presence.currentLocation(this, l -> {
            if (l == null) {
                sLocation.setText("تعذّر تحديد الموقع. حاول مجدداً في مكان مفتوح.");
                return;
            }
            cfg.workLat = l.getLatitude();
            cfg.workLon = l.getLongitude();
            showLocation();
            if (l.hasAccuracy() && l.getAccuracy() > 100) {
                Toast.makeText(this, "دقة الموقع " + Math.round(l.getAccuracy()) + " م فقط. يُفضّل المحاولة مجدداً",
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showLocation() {
        sLocation.setText(cfg.hasWorkLocation()
                ? String.format(Locale.US, "محفوظ: %.5f, %.5f", cfg.workLat, cfg.workLon)
                : "غير محدد. اضغط الزر وأنت في مكان العمل.");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (!WifiUtil.hasFineLocation(this)) {
            Toast.makeText(this, "صلاحية الموقع مطلوبة لقراءة اسم الشبكة والموقع", Toast.LENGTH_LONG).show();
        }
    }

    /* ------------------------- الحفظ ------------------------- */

    private void save() {
        int work = Calc.hoursToMinutes(sHours.getText().toString(), -1);
        if (work <= 0) {
            error(sHours, "أدخل عدد ساعات صحيحاً");
            return;
        }
        int brk = parseInt(sBreak, -1);
        if (brk < 0 || brk > 240) {
            error(sBreak, "أدخل عدد دقائق بين 0 و 240");
            return;
        }
        int grace = parseInt(sGrace, -1);
        if (grace < 0 || grace > 600) {
            error(sGrace, "أدخل عدد دقائق بين 0 و 600");
            return;
        }
        int radius = parseInt(sRadius, -1);
        if (radius < 30 || radius > 5000) {
            error(sRadius, "أدخل قيمة بين 30 و 5000 متر");
            return;
        }
        double salary = parseDouble(sSalary, -1);
        int divisor = Ui.selectedIndex(sPayDays) == 0 ? Config.PAY_DAYS_AUTO : fixedPayDays;
        double otRate = parseDouble(sOtRate, -1);
        double holidayRate = parseDouble(sHolidayRate, -1);
        if (salary < 0) {
            error(sSalary, "أدخل رقماً صحيحاً");
            return;
        }
        if (otRate < 0 || otRate > 10) {
            error(sOtRate, "أدخل معاملاً مثل 1.5");
            return;
        }
        if (holidayRate < 0 || holidayRate > 10) {
            error(sHolidayRate, "أدخل معاملاً مثل 1.5");
            return;
        }
        int detect = Ui.selectedIndex(sDetect);
        String ssid = sSsid.getText().toString().trim();
        if (sAuto.isChecked()) {
            if (detect == Config.DETECT_WIFI && ssid.isEmpty()) {
                error(sSsid, "أدخل اسم شبكة العمل");
                return;
            }
            if (detect == Config.DETECT_LOCATION && !cfg.hasWorkLocation()) {
                Toast.makeText(this, "احفظ موقع العمل أولاً", Toast.LENGTH_LONG).show();
                return;
            }
            if (detect == Config.DETECT_EITHER && ssid.isEmpty() && !cfg.hasWorkLocation()) {
                Toast.makeText(this, "أدخل اسم الشبكة أو احفظ موقع العمل", Toast.LENGTH_LONG).show();
                return;
            }
        }
        int mask = 0;
        for (int i = 0; i < WEEK.length; i++) if (dayBoxes[i].isChecked()) mask |= Config.bit(WEEK[i]);

        cfg.autoEnabled = sAuto.isChecked();
        cfg.detectMode = detect;
        cfg.ssid = ssid;
        cfg.workRadius = radius;
        cfg.workMinutes = work;
        cfg.graceMinutes = grace;
        cfg.breakMinutes = brk;
        cfg.lateCheckIn = sLate.isChecked();
        cfg.inStart = times[0];
        cfg.inEnd = times[1];
        cfg.lateAfter = times[2];
        cfg.outStart = times[3];
        cfg.outEnd = times[4];
        cfg.reminderAt = times[5];
        cfg.resetAt = times[6];
        cfg.workDaysMask = mask;
        cfg.employeeName = sName.getText().toString().trim();
        cfg.salary = salary;
        cfg.salaryDivisorDays = divisor;
        cfg.otRate = otRate;
        cfg.holidayRate = holidayRate;
        cfg.wholeHours = sWholeHours.isChecked();
        SettingsStore.save(this, cfg);

        Alarms.scheduleAll(this);
        WifiMonitorService.sync(this, true);
        AttendanceEngine.recordEdited(this, null);
        Toast.makeText(this, "تم الحفظ", Toast.LENGTH_SHORT).show();
        finish();
    }

    /** يعرض أجر الساعة للشهر الحالي بالقيم المكتوبة الآن (قبل الحفظ) */
    private void updatePayHint() {
        if (sPayHint == null || sOtRate == null) return;
        Config tmp = new Config();
        tmp.salary = parseDouble(sSalary, 0);
        int work = Calc.hoursToMinutes(sHours.getText().toString(), cfg.workMinutes);
        tmp.workMinutes = work > 0 ? work : cfg.workMinutes;
        int mask = 0;
        for (int i = 0; i < WEEK.length; i++) if (dayBoxes[i].isChecked()) mask |= Config.bit(WEEK[i]);
        tmp.workDaysMask = mask;
        tmp.salaryDivisorDays = Ui.selectedIndex(sPayDays) == 0 ? Config.PAY_DAYS_AUTO : fixedPayDays;
        java.time.YearMonth ym = java.time.YearMonth.now();
        int days = tmp.payDays(ym);
        if (tmp.salary <= 0) {
            sPayHint.setText("أدخل الراتب لحساب أجر الساعة.");
            return;
        }
        if (days <= 0) {
            sPayHint.setText("اختر أيام الدوام أولاً.");
            return;
        }
        double rate = tmp.hourlyRate(ym);
        double ot = parseDouble(sOtRate, cfg.otRate);
        sPayHint.setText(Calc.monthName(ym) + ": " + days + (tmp.autoPayDays() ? " يوم دوام" : " يوماً")
                + "\nأجر الساعة " + ReportBuilder.money(rate) + " ريال، وساعة الأوفر تايم "
                + ReportBuilder.money(rate * ot) + " ريال");
    }

    private static void error(EditText e, String msg) {
        e.setError(msg);
        e.requestFocus();
    }

    static boolean[] workDays(Config cfg) {
        boolean[] b = new boolean[WEEK.length];
        for (int i = 0; i < WEEK.length; i++) b[i] = (cfg.workDaysMask & Config.bit(WEEK[i])) != 0;
        return b;
    }

    static int parseInt(EditText e, int fallback) {
        try {
            return Integer.parseInt(Calc.westernDigits(e.getText().toString()));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    static double parseDouble(EditText e, double fallback) {
        try {
            String s = Calc.westernDigits(e.getText().toString());
            return s.isEmpty() ? 0 : Double.parseDouble(s);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    static String plain(double v) {
        if (v == Math.rint(v)) return String.valueOf((long) v);
        return String.valueOf(v);
    }
}
