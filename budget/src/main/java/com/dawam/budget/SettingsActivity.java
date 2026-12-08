package com.dawam.budget;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Locale;

/** الإعدادات: الراتب، الأوفر تايم، الفئات والميزانيات، رسائل البنك، التنبيهات، والنسخ الاحتياطي */
public class SettingsActivity extends Activity {
    static final String EXTRA_SECTION = "section";
    static final int REQ_SMS = 31, REQ_RESTORE = 32, REQ_NOTIF = 33;
    /** خيارات تأخير الأوفر تايم بالترتيب المعروض */
    static final int[] DELAYS = {2, 1, 3, 0};
    static final String[] DELAY_LABELS = {
            "بعد شهرين: أوفر تايم نوفمبر مع راتب يناير",
            "بعد شهر: أوفر تايم نوفمبر مع راتب ديسمبر",
            "بعد 3 أشهر: أوفر تايم نوفمبر مع راتب فبراير",
            "مع راتب نفس الشهر"};

    private Ui ui;
    private EditText salary, payday;
    private Switch otAuto, sms, daily, alerts;
    private RadioGroup delay, percent;
    private final int[] reminder = new int[1];

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("الإعدادات");
        ui = new Ui(this);
        render();
        String section = getIntent().getStringExtra(EXTRA_SECTION);
        if (section != null) {
            View target = getWindow().getDecorView().findViewWithTag(section);
            if (target != null) {
                target.post(() -> ((ScrollView) target.getParent().getParent()).smoothScrollTo(0, target.getTop()));
            }
        }
    }

    private void render() {
        Data d = Store.get(this);
        com.dawam.budget.Settings s = d.settings;
        LinearLayout col = ui.page();

        // الراتب
        LinearLayout pay = ui.section(col, "الراتب", R.drawable.ic_wallet, R.color.t_green);
        pay.setTag("salary");
        ui.label(pay, "صافي الراتب الشهري (ريال)");
        salary = ui.money(pay, s.salary);
        ui.label(pay, "يوم نزول الراتب من كل شهر");
        payday = ui.number(pay, String.valueOf(s.payday), false);
        Cycle cy = d.cycle(LocalDate.now());
        ui.hint(pay, "الدورة الحالية: " + cy.range() + ". إذا كان اليوم أكبر من أيام الشهر يُعتبر آخر يوم فيه.");

        // الأوفر تايم
        LinearLayout ot = ui.section(col, "الأوفر تايم", R.drawable.ic_trend, R.color.t_purple);
        ot.setTag("overtime");
        int status = Overtime.refresh(this);
        ui.listRow(ot, R.drawable.ic_link, status == Overtime.LINKED ? R.color.t_green : R.color.t_slate,
                status == Overtime.LINKED ? "مرتبط" : "غير مرتبط", Overtime.statusText(status), null, 0, null);
        otAuto = ui.toggle(ot, "قراءة الأوفر تايم تلقائياً من «سجل الدوام»", s.overtimeAuto);
        ui.label(ot, "متى يُصرف الأوفر تايم؟");
        int sel = 0;
        for (int i = 0; i < DELAYS.length; i++) if (DELAYS[i] == s.overtimeDelay) sel = i;
        delay = ui.radios(ot, DELAY_LABELS, sel);
        ui.label(ot, "أوفر تايم آخر الأشهر (اضغط للإدخال اليدوي)");
        YearMonth now = YearMonth.now();
        for (int i = 0; i < 4; i++) {
            YearMonth w = now.minusMonths(i);
            Double manual = s.overtimeManual.get(w);
            Double auto = d.overtimeCache.get(w);
            String src = manual != null ? "يدوي" : auto != null && s.overtimeAuto ? "من سجل الدوام" : "لا يوجد";
            ui.listRow(ot, R.drawable.ic_trend, manual != null ? R.color.t_amber : R.color.t_purple,
                    "أوفر تايم " + Ar.monthName(w),
                    "يُصرف مع راتب " + Ar.monthName(s.overtimePaidWith(w)) + " • " + src,
                    Money.fmt(d.overtimeOf(w)), getColor(R.color.text), v -> manualOvertime(w));
        }

        // الفئات
        LinearLayout cats = ui.section(col, "الفئات والميزانيات", R.drawable.ic_pie, R.color.t_orange, "+ فئة",
                v -> editCategory(null));
        cats.setTag("categories");
        ui.hint(cats, "حدّد ميزانية شهرية لكل فئة (اختياري) ليصلك تنبيه عند الاقتراب منها أو تجاوزها.");
        for (Category c : d.categories) {
            if (c.id == Category.SAVING || c.id == Category.INCOME) continue;
            ui.listRow(cats, Icons.icon(c.icon), c.hidden ? R.color.t_slate : Icons.color(c.color),
                    c.name + (c.hidden ? " (مخفية)" : ""), c.budget > 0 ? "الميزانية الشهرية" : "بلا ميزانية",
                    c.budget > 0 ? Money.fmt(c.budget) : "—", getColor(R.color.text), v -> editCategory(c));
        }

        // رسائل البنك
        LinearLayout sm = ui.section(col, "رسائل البنك", R.drawable.ic_sms, R.color.t_blue);
        sm.setTag("sms");
        sms = ui.toggle(sm, "تسجيل المصاريف تلقائياً من رسائل البنك", s.smsCapture && smsGranted());
        ui.hint(sm, "يقرأ رسائل الشراء والسحب من الراجحي والأهلي والإنماء والرياض والبلاد و STC Pay وغيرها، "
                + "ويتجاهل رموز التحقق والعمليات المرفوضة والحوالات الواردة. لا تغادر الرسائل جوالك.");
        sms.setOnCheckedChangeListener((b, on) -> {
            if (on && !smsGranted()) requestSms();
        });
        ui.secondary(sm, "استيراد رسائل هذه الدورة", v -> importSms());

        // التنبيهات
        LinearLayout al = ui.section(col, "التنبيهات", R.drawable.ic_bell, R.color.t_amber);
        daily = ui.toggle(al, "تذكير يومي بتسجيل المصاريف", s.dailyReminder);
        reminder[0] = s.reminderMinute;
        Button time = ui.secondary(al, "وقت التذكير: " + hhmm(reminder[0]), null);
        time.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, m) -> {
            reminder[0] = h * 60 + m;
            time.setText("وقت التذكير: " + hhmm(reminder[0]));
        }, reminder[0] / 60, reminder[0] % 60, true).show());
        alerts = ui.toggle(al, "تنبيه عند الاقتراب من ميزانية فئة أو تجاوزها", s.budgetAlerts);
        ui.label(al, "التنبيه المبكر عند صرف");
        percent = ui.segments(al, new String[]{"70%", "80%", "90%"}, s.alertPercent <= 70 ? 0 : s.alertPercent >= 90 ? 2 : 1);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ui.secondary(al, "السماح بالإشعارات", v -> requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF));
        }

        // النسخ الاحتياطي
        LinearLayout bk = ui.section(col, "النسخ الاحتياطي", R.drawable.ic_shield, R.color.t_teal);
        bk.setTag("backup");
        ui.body(bk, "تُحفظ نسخة تلقائياً بعد كل تعديل في:");
        android.widget.TextView path = ui.body(bk, "Download/Mizanyati/" + Files.BACKUP_NAME);
        path.setTextDirection(View.TEXT_DIRECTION_LTR);
        path.setTextColor(getColor(R.color.primary));
        ui.hint(bk, "عند تغيير الجوال انسخ الملف ثم استعده من هنا.");
        ui.secondary(bk, "استعادة نسخة احتياطية", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try {
                startActivityForResult(i, REQ_RESTORE);
            } catch (RuntimeException e) {
                Toast.makeText(this, "لا يوجد تطبيق لاختيار الملفات", Toast.LENGTH_LONG).show();
            }
        });

        ui.primary(col, "حفظ الإعدادات", v -> {
            if (save(true)) finish();
        });
    }

    static String hhmm(int m) {
        return String.format(Locale.US, "%02d:%02d", m / 60, m % 60);
    }

    /** يحفظ الحقول الحالية بصمت ثم يعيد بناء الشاشة (حتى لا تضيع التعديلات غير المحفوظة) */
    private void refresh() {
        save(false);
        render();
    }

    private boolean save(boolean feedback) {
        Data d = Store.get(this);
        com.dawam.budget.Settings s = d.settings;
        double sal = Ui.read(salary, -1);
        int pd = Ui.readInt(payday, -1);
        if (sal < 0) {
            if (!feedback) return false;
            salary.setError("أدخل الراتب");
            salary.requestFocus();
            return false;
        }
        if (pd < 1 || pd > 31) {
            if (!feedback) return false;
            payday.setError("من 1 إلى 31");
            payday.requestFocus();
            return false;
        }
        s.salary = sal;
        s.payday = pd;
        s.overtimeAuto = otAuto.isChecked();
        s.overtimeDelay = DELAYS[Ui.selectedIndex(delay)];
        s.smsCapture = sms.isChecked() && smsGranted();
        s.dailyReminder = daily.isChecked();
        s.reminderMinute = reminder[0];
        s.budgetAlerts = alerts.isChecked();
        s.alertPercent = new int[]{70, 80, 90}[Ui.selectedIndex(percent)];
        Store.save(this);
        ActionReceiver.schedule(this);
        if (feedback) Toast.makeText(this, "تم الحفظ", Toast.LENGTH_SHORT).show();
        return true;
    }

    /* ------------------------- الأوفر تايم اليدوي ------------------------- */

    private void manualOvertime(YearMonth w) {
        Data d = Store.get(this);
        Double manual = d.settings.overtimeManual.get(w);
        Form f = new Form(this, "أوفر تايم " + Ar.monthName(w));
        f.ui.hint(f.body, "يُصرف مع راتب " + Ar.monthName(d.settings.overtimePaidWith(w)) + ". المبلغ اليدوي يتقدم على "
                + "القيمة المقروءة من «سجل الدوام».");
        f.ui.label(f.body, "المبلغ (ريال)");
        EditText amount = f.ui.money(f.body, manual != null ? manual : d.overtimeOf(w));
        if (manual != null) {
            f.extra("حذف اليدوي", () -> {
                d.settings.overtimeManual.remove(w);
                Store.save(this);
                refresh();
            });
        }
        f.show("حفظ", () -> {
            double a = Ui.read(amount, -1);
            if (a < 0) {
                amount.setError("أدخل المبلغ");
                return false;
            }
            d.settings.overtimeManual.put(w, a);
            Store.save(this);
            refresh();
            return true;
        });
    }

    /* ------------------------- الفئات ------------------------- */

    private void editCategory(Category existing) {
        Data d = Store.get(this);
        Category c = existing != null ? existing : new Category(0, "", "dots", d.categories.size() % Category.COLORS, 0);
        Form f = new Form(this, existing != null ? "فئة: " + c.name : "فئة جديدة");
        f.ui.label(f.body, "الاسم");
        EditText name = f.ui.field(f.body, c.name, "مثلاً: مدارس، سفر");
        f.ui.label(f.body, "الميزانية الشهرية (اتركها فارغة بلا حد)");
        EditText budget = f.ui.money(f.body, c.budget);
        String[] iconLabels = {"عربة", "قهوة", "وقود", "كهرباء", "سيارة", "منزل", "قلب", "حقيبة", "عائلة", "يد",
                "نقاط", "هدية", "كتاب", "طائرة", "جوال", "محفظة", "هدف", "تكرار"};
        int[] icon = {0};
        for (int i = 0; i < Category.ICONS.length; i++) if (Category.ICONS[i].equals(c.icon)) icon[0] = i;
        f.ui.choiceRow(f.body, "الأيقونة", iconLabels, icon, null);
        String[] colorLabels = {"أخضر", "برتقالي", "أزرق", "بنفسجي", "أحمر", "ذهبي", "فيروزي", "نيلي", "رمادي"};
        int[] color = {Math.floorMod(c.color, Category.COLORS)};
        f.ui.choiceRow(f.body, "اللون", colorLabels, color, null);
        Switch hidden = f.ui.toggle(f.body, "إخفاء من شاشة الإضافة", c.hidden);
        f.show("حفظ", () -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                name.setError("أدخل الاسم");
                return false;
            }
            c.name = n;
            c.budget = Math.max(0, Ui.read(budget, 0));
            c.icon = Category.ICONS[icon[0]];
            c.color = color[0];
            c.hidden = hidden.isChecked() && c.id != Category.OTHER;
            if (existing == null) {
                c.id = d.nextId();
                d.categories.add(c);
            }
            Store.save(this);
            refresh();
            return true;
        });
    }

    /* ------------------------- رسائل البنك ------------------------- */

    private boolean smsGranted() {
        return checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestSms() {
        requestPermissions(new String[]{Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS}, REQ_SMS);
    }

    private void importSms() {
        if (!smsGranted()) {
            requestSms();
            return;
        }
        int n = SmsImport.importCycle(this);
        Toast.makeText(this, n < 0 ? "تعذّرت قراءة الرسائل" : n == 0 ? "لا رسائل صرف جديدة في هذه الدورة"
                : "تم تسجيل " + n + " عملية من رسائل البنك", Toast.LENGTH_LONG).show();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req != REQ_SMS) return;
        if (smsGranted()) {
            sms.setChecked(true);
            Store.get(this).settings.smsCapture = true;
            Store.save(this);
            int n = SmsImport.importCycle(this);
            if (n > 0) Toast.makeText(this, "تم تسجيل " + n + " عملية من رسائل هذه الدورة", Toast.LENGTH_LONG).show();
        } else {
            sms.setChecked(false);
            explainRestricted(this);
        }
    }

    /** أندرويد 13+ يمنع صلاحية الرسائل للتطبيقات المثبتة من ملف حتى يُسمح بالإعدادات المقيدة */
    static void explainRestricted(Activity a) {
        new AlertDialog.Builder(a)
                .setTitle("صلاحية الرسائل")
                .setMessage("إذا لم تظهر نافذة السماح أو كان الخيار معطلاً:\n\n"
                        + "1. افتح معلومات التطبيق (الزر بالأسفل)\n"
                        + "2. اضغط النقاط الثلاث ⋮ أعلى الشاشة\n"
                        + "3. اختر «السماح بالإعدادات المقيدة»\n"
                        + "4. ادخل «الأذونات» ← «الرسائل القصيرة» ← سماح\n\n"
                        + "ثم عد وفعّل الخيار مرة أخرى.")
                .setPositiveButton("معلومات التطبيق", (x, w) -> a.startActivity(new Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()))))
                .setNegativeButton("لاحقاً", null)
                .show();
    }

    /* ------------------------- الاستعادة ------------------------- */

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != REQ_RESTORE || result != RESULT_OK || data == null || data.getData() == null) return;
        Data restored;
        try {
            restored = Data.fromJson(Files.readText(this, data.getData()));
        } catch (Exception e) {
            new AlertDialog.Builder(this).setTitle("تعذّرت الاستعادة")
                    .setMessage("اختر الملف " + Files.BACKUP_NAME + " من مجلد Download/Mizanyati.")
                    .setPositiveButton("حسناً", null).show();
            return;
        }
        Data fr = restored;
        Form.confirm(this, "استعادة " + fr.txns.size() + " حركة و" + fr.commitments.size() + " التزاماً و"
                + fr.goals.size() + " أهداف؟ ستُستبدل البيانات الحالية.", "استعادة", () -> {
            fr.settings.setupDone = true;
            Store.replace(this, fr);
            ActionReceiver.schedule(this);
            Toast.makeText(this, "تمت الاستعادة", Toast.LENGTH_LONG).show();
            render();
        });
    }
}
