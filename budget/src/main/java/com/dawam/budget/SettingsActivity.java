package com.dawam.budget;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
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
public class SettingsActivity extends BaseActivity {
    static final String EXTRA_SECTION = "section";
    /** من إشعار التذكير الشهري: يفتح مشاركة ملف النسخة الاحتياطية مباشرة */
    static final String EXTRA_SHARE_BACKUP = "share_backup";
    static final String EXTRA_MATCH = "match_balance";
    static final int REQ_RESTORE = 32, REQ_NOTIF = 33;
    /** خيارات تأخير الأوفر تايم بالترتيب المعروض */
    static final int[] DELAYS = {2, 1, 3, 0};
    static final String[] DELAY_LABELS = {
            "بعد شهرين: أوفر تايم نوفمبر مع راتب يناير",
            "بعد شهر: أوفر تايم نوفمبر مع راتب ديسمبر",
            "بعد 3 أشهر: أوفر تايم نوفمبر مع راتب فبراير",
            "مع راتب نفس الشهر"};

    private Ui ui;
    private EditText salary, payday;
    private Switch otAuto, sms, daily, alerts, requireKey, planRem, summary, dayAlert, surplus, backupRem,
            reviewSw, digestSw, weeklySw, waitSw;
    private EditText gold, reviewAbove;
    private RadioGroup delay, percent;
    private final int[] reminder = new int[1];

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("الإعدادات");
        ui = new Ui(this);
        render();
        if (b == null && getIntent().getBooleanExtra(EXTRA_SHARE_BACKUP, false)) {
            getWindow().getDecorView().post(this::shareBackup);
        }
        if (b == null && getIntent().getBooleanExtra(EXTRA_MATCH, false)) {
            getWindow().getDecorView().post(this::matchBalance);
        }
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
        ui.secondary(pay, "مطابقة المتبقي مع رصيد حسابي", v -> matchBalance());
        ui.hint(pay, "استخدمه إذا بدأت التطبيق في منتصف الشهر أو نسيت تسجيل مصاريف: أدخل رصيدك الفعلي "
                + "ويُسجَّل الفرق حركة تسوية.");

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

        // قواعد التصنيف
        LinearLayout rl = ui.section(col, "قواعد التصنيف", R.drawable.ic_tune, R.color.t_purple, "+ قاعدة",
                v -> Plans.rule(this, null, "", Category.FOOD, this::refresh));
        rl.setTag("rules");
        ui.hint(rl, "مثلاً: أي متجر فيه KAFE ← «مطاعم وقهوة»، و«SASCO Dirab 18» يظهر باسم «ساسكو». "
                + "تسبق القواعد التصنيف التلقائي.");
        for (Data.Rule r : d.rules) {
            ui.listRow(rl, Icons.icon(d.category(r.category).icon), Icons.color(d.category(r.category).color),
                    "«" + r.match + "» ← " + d.category(r.category).name,
                    r.rename.isEmpty() ? null : "يظهر باسم: " + r.rename, null, 0, v -> Plans.rule(this, r, "", 0, this::refresh));
        }

        // رسائل البنك
        LinearLayout sm = ui.section(col, "رسائل البنك", R.drawable.ic_sms, R.color.t_blue);
        sm.setTag("sms");
        ui.hint(sm, "لا يطلب «ميزانيتي» إذن قراءة الرسائل أو الإشعارات. يقرأ رسائل الشراء والسحب والسداد "
                + "(الراجحي، الأهلي، الإنماء، الرياض، البلاد، STC Pay وغيرها) بإحدى طريقتين:");
        ui.title(sm, "1. يدوياً بضغطتين").setPadding(0, ui.dp(12), 0, 0);
        ui.hint(sm, "اضغط مطولاً على رسالة البنك ← مشاركة ← «ميزانيتي»، أو انسخها ثم اضغط الزر:");
        ui.secondary(sm, "لصق رسالة البنك", v -> startActivity(new Intent(this, AddActivity.class)
                .putExtra(AddActivity.EXTRA_PASTE, true)));
        ui.title(sm, "2. تلقائياً عبر MacroDroid").setPadding(0, ui.dp(14), 0, 0);
        sms = ui.toggle(sm, "استقبال رسائل البنك من MacroDroid", s.smsCapture);
        ui.hint(sm, "MacroDroid يقرأ رسالة البنك ويرسلها إلى «ميزانيتي» فيُسجَّل المصروف ويصلك إشعار لتعديله أو حذفه. "
                + "إذا كانت العملية التزاماً أو إيداعاً أو سداد دين مسجلاً، تُربط به ولا تُخصم مرتين.");
        if (s.lastBankAt > 0) {
            java.time.LocalDateTime when = java.time.LocalDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(s.lastBankAt), java.time.ZoneId.systemDefault());
            String sub = Ui.dateText(when.toLocalDate()) + String.format(Locale.US, " %02d:%02d", when.getHour(),
                    when.getMinute()) + " • " + BankTextReceiver.statusText(s.lastBankStatus)
                    + (s.lastBankNote.isEmpty() ? "" : "\n" + s.lastBankNote);
            boolean good = s.lastBankStatus == BankTextReceiver.S_ADDED || s.lastBankStatus == BankTextReceiver.S_LINKED
                    || s.lastBankStatus == BankTextReceiver.S_DUPLICATE || s.lastBankStatus == BankTextReceiver.S_NOT_SPEND;
            ui.listRow(sm, R.drawable.ic_sms, good ? R.color.t_green : R.color.t_red, "آخر رسالة وصلت من MacroDroid",
                    sub, null, 0, null);
        } else {
            ui.listRow(sm, R.drawable.ic_sms, R.color.t_slate, "لم تصل أي رسالة من MacroDroid بعد",
                    "بعد الإعداد تظهر هنا نتيجة آخر رسالة، فتعرف أن الربط يعمل", null, 0, null);
        }
        ui.secondary(sm, "طريقة الإعداد خطوة بخطوة", v -> macroDroidHelp());
        ui.secondary(sm, "نسخ اسم الإجراء", v -> copy(BankTextReceiver.ACTION));
        ui.title(sm, "مراجعة العمليات").setPadding(0, ui.dp(14), 0, 0);
        reviewSw = ui.toggle(sm, "اسألني عن الحوالات وشحن المحافظ والتقسيط والعملات الأجنبية", s.reviewOn);
        ui.label(sm, "واسألني أيضاً عن أي عملية من (ريال، 0 = لا)");
        reviewAbove = ui.money(sm, s.reviewAbove);
        ui.hint(sm, "يصلك إشعار «ما هذه العملية؟» بأزرار: مصروف، تحويل لحسابي، أو سداد دين أو التزام أو ادخار. "
                + "هكذا لا تُحسب الحوالة لحسابك أو سداد الدين مصروفاً مرتين. والمشتريات العادية تبقى تلقائية.");
        waitSw = ui.toggle(sm, "إذا تأخر الراتب: تبقى الدورة الحالية حتى تصل رسالته", s.waitSalary);
        ui.hint(sm, "يعمل بعد أن تصل رسالة راتب واحدة على الأقل. يصلك إشعار فيه «وصل الراتب» إن نزل دون رسالة.");
        requireKey = ui.toggle(sm, "اشتراط رمز الأمان", s.requireKey);
        ui.hint(sm, "يمنع أي تطبيق آخر من إضافة مصاريف وهمية. أضف في «أرسل هدف» إضافة ثانية اسمها key وقيمتها:");
        android.widget.TextView key = ui.title(sm, s.bankKey());
        key.setTextDirection(View.TEXT_DIRECTION_LTR);
        key.setTextColor(getColor(R.color.primary));
        key.setTextIsSelectable(true);
        ui.secondary(sm, "نسخ رمز الأمان", v -> copy(s.bankKey()));

        // التنبيهات
        LinearLayout al = ui.section(col, "التنبيهات", R.drawable.ic_bell, R.color.t_amber);
        daily = ui.toggle(al, "تذكير يومي بتسجيل المصاريف", s.dailyReminder);
        reminder[0] = s.reminderMinute;
        Button time = ui.secondary(al, "وقت التذكير: " + hhmm(reminder[0]), null);
        time.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, m) -> {
            reminder[0] = h * 60 + m;
            time.setText("وقت التذكير: " + hhmm(reminder[0]));
        }, reminder[0] / 60, reminder[0] % 60, true).show());
        digestSw = ui.toggle(al, "ملخص يومي واحد بدلاً من إشعار لكل مصروف", s.digest);
        ui.hint(al, "يصلك الملخص في وقت التذكير. العمليات التي تحتاج مراجعة يبقى لها إشعار.");
        weeklySw = ui.toggle(al, "مراجعة أسبوعية: هل رصيد البنك مطابق؟", s.weeklyCheck);
        alerts = ui.toggle(al, "تنبيه عند الاقتراب من ميزانية فئة أو تجاوزها", s.budgetAlerts);
        ui.label(al, "التنبيه المبكر عند صرف");
        percent = ui.segments(al, new String[]{"70%", "80%", "90%"}, s.alertPercent <= 70 ? 0 : s.alertPercent >= 90 ? 2 : 1);
        planRem = ui.toggle(al, "خطة الادخار يوم الراتب (مع زر إيداع)", s.planReminder);
        summary = ui.toggle(al, "ملخص الدورة المنتهية يوم الراتب", s.cycleSummary);
        dayAlert = ui.toggle(al, "تنبيه عند تجاوز المسموح اليوم", s.dailyAlert);
        surplus = ui.toggle(al, "اقتراح إيداع الفائض قبل الراتب بيوم أو يومين", s.surplusPrompt);
        backupRem = ui.toggle(al, "تذكير شهري بحفظ نسخة خارج الجوال", s.backupReminder);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ui.secondary(al, "السماح بالإشعارات", v -> requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF));
        }

        // الزكاة
        LinearLayout zk = ui.section(col, "تذكير الزكاة", R.drawable.ic_coins, R.color.t_amber);
        zk.setTag("zakat");
        ui.hint(zk, "إذا بلغت مدخراتك في الأهداف النصاب (قيمة 85 جراماً من الذهب) وحال عليها الحول الهجري، "
                + "يذكّرك التطبيق ويحسب الزكاة (2.5%). أدخل سعر جرام الذهب عيار 24 اليوم، واتركه فارغاً لإيقاف التذكير.");
        ui.label(zk, "سعر جرام الذهب عيار 24 (ريال)");
        gold = ui.money(zk, s.goldGram);
        if (s.goldGram > 0) {
            String st = "النصاب " + Money.sar(s.nisab()) + " • مدخراتك " + Money.sar(d.totalSaved());
            if (s.zakatStart != null) {
                st += "\nبدأ الحول " + Ar.shortDate(s.zakatStart) + " " + s.zakatStart.getYear()
                        + " ويتم " + Ar.shortDate(Data.hawlEnd(s.zakatStart)) + " " + Data.hawlEnd(s.zakatStart).getYear();
            }
            ui.hint(zk, st);
        }

        // قفل التطبيق
        LinearLayout lk = ui.section(col, "قفل التطبيق", R.drawable.ic_lock, R.color.t_indigo);
        lk.setTag("lock");
        ui.hint(lk, "يُطلب الرمز عند فتح «ميزانيتي» وبعد دقيقة من الخروج منه. إشعارات المصاريف وأداة الشاشة "
                + "الرئيسية تبقى ظاهرة.");
        if (s.lockOn()) {
            ui.listRow(lk, R.drawable.ic_lock, R.color.t_green, "القفل مفعّل", "برمز سري"
                    + (s.lockBiometric && Lock.biometricAvailable(this) ? " وبالبصمة" : ""), null, 0, null);
            ui.secondary(lk, "تغيير الرمز", v -> newPin());
            if (Lock.biometricAvailable(this)) {
                Switch bio = ui.toggle(lk, "الفتح بالبصمة", s.lockBiometric);
                Ui.onToggle(bio, () -> {
                    s.lockBiometric = bio.isChecked();
                    Store.save(this);
                });
            }
            ui.danger(lk, "إيقاف القفل", v -> Form.confirm(this, "إيقاف قفل التطبيق؟", "إيقاف", () -> {
                Lock.clear(s);
                Store.save(this);
                refresh();
            }));
        } else {
            ui.secondary(lk, "تفعيل القفل برمز", v -> newPin());
        }

        // النسخ الاحتياطي
        LinearLayout bk = ui.section(col, "النسخ الاحتياطي", R.drawable.ic_shield, R.color.t_teal);
        bk.setTag("backup");
        ui.body(bk, "تُحفظ نسخة تلقائياً بعد كل تعديل في:");
        android.widget.TextView path = ui.body(bk, "Download/Mizanyati/" + Files.BACKUP_NAME);
        path.setTextDirection(View.TEXT_DIRECTION_LTR);
        path.setTextColor(getColor(R.color.primary));
        ui.hint(bk, "عند تغيير الجوال انسخ الملف ثم استعده من هنا. احفظ نسخة خارج الجوال (Drive أو بريدك) كل شهر.");
        ui.secondary(bk, "إرسال النسخة إلى Drive أو واتساب", v -> shareBackup());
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

    private void shareBackup() {
        Data d = Store.get(this);
        android.net.Uri uri = Files.write(this, Files.BACKUP_NAME, "application/json",
                d.toJsonString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        d.settings.backupRemindedAt = LocalDate.now();
        Store.save(this);
        Notifier.cancel(this, Notifier.ID_BACKUP);
        Files.share(this, uri, "application/json", "نسخة ميزانيتي " + LocalDate.now());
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
        s.smsCapture = sms.isChecked();
        s.dailyReminder = daily.isChecked();
        s.reminderMinute = reminder[0];
        s.budgetAlerts = alerts.isChecked();
        s.alertPercent = new int[]{70, 80, 90}[Ui.selectedIndex(percent)];
        s.requireKey = requireKey.isChecked();
        s.planReminder = planRem.isChecked();
        s.cycleSummary = summary.isChecked();
        s.dailyAlert = dayAlert.isChecked();
        s.surplusPrompt = surplus.isChecked();
        s.backupReminder = backupRem.isChecked();
        s.reviewOn = reviewSw.isChecked();
        s.reviewAbove = Math.max(0, Ui.read(reviewAbove, s.reviewAbove));
        s.digest = digestSw.isChecked();
        s.weeklyCheck = weeklySw.isChecked();
        s.waitSalary = waitSw.isChecked();
        d.bindStarts(LocalDate.now());
        double g = Ui.read(gold, 0);
        if (Math.abs(g - s.goldGram) > 0.004) {
            s.goldGram = Math.max(0, g);
            if (s.goldGram <= 0) s.zakatStart = null;
        }
        if (s.goldGram > 0) d.zakatDue(LocalDate.now());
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
        Switch roll = f.ui.toggle(f.body, "رحّل ما يبقى من ميزانيتها للشهر التالي", c.rollover);
        f.ui.hint(f.body, "مثلاً: بقي 100 من ميزانية المطاعم، فتصبح ميزانيتها الشهر القادم 100 زيادة.");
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
            c.rollover = roll.isChecked();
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

    private void copy(String text) {
        android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
        cm.setPrimaryClip(android.content.ClipData.newPlainText("ميزانيتي", text));
        Toast.makeText(this, "نُسخ: " + text, Toast.LENGTH_SHORT).show();
    }

    private void macroDroidHelp() {
        com.dawam.budget.Settings s = Store.get(this).settings;
        String msg = "الأسماء كما تظهر في واجهة MacroDroid العربية:\n\n"
                + "① المحفّز: اضغط + في «المحفّزات» وابحث عن sms، ثم اختر «استلام رسالة قصيرة (SMS)».\n"
                + "• من: «أي رقم» (اسم المرسل مثل AlRajhiBank ليس رقماً فلا يطابق خيار «اختر رقم»).\n"
                + "• المحتوى: «يحتوي» واكتب SR، وحدّد «غير حساس لحالة الحروف».\n"
                + "(إذا كان بنكك يرسل إشعاراً من تطبيقه بدل SMS: اختر «استلام إشعار» وتطبيق البنك.)\n\n"
                + "② الإجراء: اضغط + في «الإجراءات»، قسم «إجراءات الجهاز»، واختر «أرسل هدف»:\n"
                + "• الهدف: Broadcast\n"
                + "• الإجراء: " + BankTextReceiver.ACTION + "\n"
                + "• حزمة: com.dawam.budget\n"
                + "• فئة والبيانات ونوع MIME: فارغة\n"
                + "• إضافة 1: الاسم text، والقيمة من زر … ← «رسالة SMS واردة» فتصبح {sms_message} "
                + "(أو {notification} للإشعار)، والنوع «سلسلة نصية».\n"
                + (s.requireKey ? "• إضافة 2: الاسم key، والقيمة " + s.bankKey() + " (سلسلة نصية).\n" : "")
                + "\n③ سمِّ الماكرو واحفظه بزر ✓، ثم فعّل «استقبال رسائل البنك من MacroDroid» هنا واحفظ.\n\n"
                + "للتجربة: أرسل لنفسك SMS نصها «شراء بـSR 1 لـتجربة» فيصلك إشعار بتسجيل 1 ريال، واحذفه منه. "
                + "تظهر نتيجة آخر رسالة في هذا القسم.";
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("الإعداد في MacroDroid")
                .setMessage(msg)
                .setPositiveButton("نسخ اسم الإجراء", (x, w) -> copy(BankTextReceiver.ACTION))
                .setNegativeButton("إغلاق", null);
        if (s.requireKey) b.setNeutralButton("نسخ رمز الأمان", (x, w) -> copy(s.bankKey()));
        b.show();
    }

    /* ------------------------- تسوية الرصيد ------------------------- */

    private void matchBalance() {
        Data d = Store.get(this);
        LocalDate today = LocalDate.now();
        Budget b = d.budget(d.cycle(today));
        Form f = new Form(this, "مطابقة مع رصيد حسابك");
        f.ui.hint(f.body, "أدخل الرصيد الحالي في حساب الراتب (بدون المبالغ التي نقلتها للادخار). "
                + "التطبيق يتوقع " + Money.sar(b.remaining() + b.reserved)
                + (b.reserved > 0 ? " (منها " + Money.fmt(b.reserved) + " لالتزامات لم تُدفع بعد)" : "") + ".");
        f.ui.label(f.body, "رصيدك الآن (ريال)");
        EditText bal = f.ui.money(f.body, 0);
        bal.requestFocus();
        f.show("مطابقة", () -> {
            double v = Ui.read(bal, -1);
            if (v < 0) {
                bal.setError("أدخل الرصيد");
                return false;
            }
            Txn t = d.adjustTo(v, today);
            Store.save(this);
            Toast.makeText(this, t == null ? "الرصيد مطابق، لا حاجة لتسوية"
                    : (t.type == Txn.EXPENSE ? "سُجّلت مصاريف سابقة " : "سُجّل دخل تسوية ") + Money.sar(t.amount),
                    Toast.LENGTH_LONG).show();
            return true;
        });
    }

    /* ------------------------- القفل ------------------------- */

    private void newPin() {
        Form f = new Form(this, "رمز القفل");
        f.ui.label(f.body, "الرمز (4 إلى 8 أرقام)");
        int type = android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        EditText p1 = f.ui.edit(f.body, "", type, "••••");
        f.ui.label(f.body, "أعد كتابة الرمز");
        EditText p2 = f.ui.edit(f.body, "", type, "••••");
        f.ui.hint(f.body, "احفظ الرمز جيداً. إن نسيته تحتاج لمسح بيانات التطبيق واستعادة النسخة الاحتياطية.");
        p1.requestFocus();
        f.show("حفظ", () -> {
            String a = p1.getText().toString().trim();
            if (!a.matches("[0-9]{4,8}")) {
                p1.setError("من 4 إلى 8 أرقام");
                return false;
            }
            if (!a.equals(p2.getText().toString().trim())) {
                p2.setError("غير مطابق");
                return false;
            }
            save(false);
            Lock.setPin(Store.get(this).settings, a);
            Store.save(this);
            Toast.makeText(this, "تم تفعيل القفل", Toast.LENGTH_SHORT).show();
            render();
            return true;
        });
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
            // القفل يبقى كما هو على هذا الجوال (لا يُستعاد رمز قديم قد يكون منسياً)
            com.dawam.budget.Settings cur = Store.get(this).settings;
            fr.settings.pinHash = cur.pinHash;
            fr.settings.pinSalt = cur.pinSalt;
            Store.replace(this, fr);
            ActionReceiver.schedule(this);
            Toast.makeText(this, "تمت الاستعادة", Toast.LENGTH_LONG).show();
            render();
        });
    }
}
