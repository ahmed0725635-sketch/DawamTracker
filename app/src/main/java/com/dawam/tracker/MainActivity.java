package com.dawam.tracker;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    static final String EXTRA_EDIT_DATE = "edit_date";
    private static final int REQ_BASIC = 1;
    private static final int REQ_BACKGROUND = 2;
    private static final int REQ_NOTIFY = 3;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 30_000);
        }
    };

    private YearMonth month = YearMonth.now();
    private boolean askedBasic;
    private boolean askedBackground;

    private LinearLayout setupCard, recordList;
    private TextView setupText, todayDate, status, todayIn, todayOut, todayStay, todayStayLabel,
            todayOt, todayOtLabel, todayOtSub, todayWorked, todayLate, wifiStatus, monthTitle,
            sumDays, sumOt, sumShort, sumLate, sumPay, emptyText;
    private OvertimeChart chart;
    private View hero, otTile, payRow, btnOut, btnNext;
    private ImageView presenceIcon;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        setupCard = findViewById(R.id.setupCard);
        setupText = findViewById(R.id.setupText);
        todayDate = findViewById(R.id.todayDate);
        status = findViewById(R.id.status);
        todayIn = findViewById(R.id.todayIn);
        todayOut = findViewById(R.id.todayOut);
        todayStay = findViewById(R.id.todayStay);
        todayStayLabel = findViewById(R.id.todayStayLabel);
        todayOt = findViewById(R.id.todayOt);
        todayOtLabel = findViewById(R.id.todayOtLabel);
        todayOtSub = findViewById(R.id.todayOtSub);
        todayWorked = findViewById(R.id.todayWorked);
        otTile = findViewById(R.id.otTile);
        hero = findViewById(R.id.hero);
        presenceIcon = findViewById(R.id.presenceIcon);
        payRow = findViewById(R.id.payRow);
        todayLate = findViewById(R.id.todayLate);
        sumLate = findViewById(R.id.sumLate);
        sumPay = findViewById(R.id.sumPay);
        chart = findViewById(R.id.chart);
        wifiStatus = findViewById(R.id.wifiStatus);
        monthTitle = findViewById(R.id.monthTitle);
        sumDays = findViewById(R.id.sumDays);
        sumOt = findViewById(R.id.sumOt);
        sumShort = findViewById(R.id.sumShort);
        recordList = findViewById(R.id.recordList);
        emptyText = findViewById(R.id.emptyText);
        btnOut = findViewById(R.id.btnOut);
        btnNext = findViewById(R.id.btnNext);

        findViewById(R.id.btnIn).setOnClickListener(v -> onCheckIn());
        btnOut.setOnClickListener(v -> onCheckOut());
        findViewById(R.id.btnPrev).setOnClickListener(v -> {
            month = month.minusMonths(1);
            refresh();
        });
        btnNext.setOnClickListener(v -> {
            month = month.plusMonths(1);
            refresh();
        });
        findViewById(R.id.btnAddDay).setOnClickListener(v -> pickDay());
        findViewById(R.id.btnShare).setOnClickListener(v -> ReportWriter.share(this));
        findViewById(R.id.btnPdf).setOnClickListener(v -> ReportWriter.sharePdf(this, month));
        findViewById(R.id.btnSetup).setOnClickListener(v -> nextSetupStep());
        findViewById(R.id.btnSettings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        Notifier.ensureChannels(this);
        Alarms.scheduleAll(this);

        if (!new State(this).setupDone()) {
            startActivity(new Intent(this, SetupActivity.class));
        }
        handleEditIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleEditIntent(intent);
    }

    /** فتح نافذة تعديل يوم معيّن (من الإشعارات) */
    private void handleEditIntent(Intent intent) {
        String date = intent == null ? null : intent.getStringExtra(EXTRA_EDIT_DATE);
        if (date == null) return;
        intent.removeExtra(EXTRA_EDIT_DATE);
        try {
            LocalDate d = LocalDate.parse(date);
            month = YearMonth.from(d);
            handler.post(() -> openEditor(d));
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        AttendanceEngine.setListener(this::refresh);
        WifiMonitorService.sync(this, false);
        ReportWriter.writeIfMonthChanged(this);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        AttendanceEngine.setListener(null);
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.menu_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        if (item.getItemId() == R.id.menu_share) {
            ReportWriter.share(this);
            return true;
        }
        if (item.getItemId() == R.id.menu_backup) {
            BackupActions.backupNow(this);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /* ------------------------- الأزرار ------------------------- */

    private void onCheckIn() {
        if (AttendanceEngine.manualCheckIn(this)) {
            toast("تم تسجيل الحضور");
        } else {
            toast("الحضور مسجّل مسبقاً، ويمكنك تعديله بالضغط على اليوم في السجل");
        }
        refresh();
    }

    private void onCheckOut() {
        Record r = Db.get(this).find(LocalDate.now());
        if (r != null && r.hasOut()) {
            new AlertDialog.Builder(this)
                    .setMessage("الانصراف مسجّل الساعة " + Calc.time(r.out) + ". هل تريد تحديثه إلى الآن؟")
                    .setPositiveButton("تحديث", (d, w) -> doCheckOut())
                    .setNegativeButton("إلغاء", null)
                    .show();
        } else {
            doCheckOut();
        }
    }

    private void doCheckOut() {
        if (AttendanceEngine.manualCheckOut(this)) toast("تم تسجيل الانصراف");
        else toast("سجّل الحضور أولاً");
        refresh();
    }

    /* ------------------------- العرض ------------------------- */

    private void refresh() {
        Config cfg = SettingsStore.load(this);
        LocalDate today = LocalDate.now();
        Record r = Db.get(this).find(today);

        todayDate.setText(Calc.dayName(today) + "، " + today.getDayOfMonth() + " "
                + Calc.monthName(YearMonth.from(today)));
        status.setText(AttendanceEngine.statusText(this));
        todayIn.setText(r != null && r.hasIn() ? Calc.time(r.in) : "--:--");
        todayOut.setText(r != null && r.hasOut() ? Calc.time(r.out) : "--:--");

        int required = cfg.requiredMinutes(today);
        todayOtSub.setVisibility(View.GONE);
        todayWorked.setVisibility(View.GONE);
        int otColor = R.color.t_purple;
        if (r != null && r.isOpen()) {
            int live = Calc.stay(r.in, Calc.minuteOfDay(LocalDateTime.now()));
            int worked = cfg.workedMinutes(live);
            todayStayLabel.setText("البقاء حتى الآن");
            todayStay.setText(Calc.dur(live));
            showWorked(cfg, live);
            if (worked >= required) {
                todayOtLabel.setText("أوفر تايم حتى الآن");
                todayOt.setText(Calc.dur(worked - required));
            } else {
                int needed = cfg.stayNeeded(required);
                otColor = R.color.t_slate;
                todayOtLabel.setText("متبقٍ على نهاية الدوام");
                todayOt.setText(Calc.dur(Math.max(0, needed - live)));
                todayOtSub.setText("حتى " + Calc.time((r.in + needed) % 1440));
                todayOtSub.setVisibility(View.VISIBLE);
            }
        } else if (r != null && r.stay() >= 0) {
            todayStayLabel.setText("مدة البقاء");
            todayStay.setText(Calc.dur(r.stay()));
            showWorked(cfg, r.stay());
            int ot = r.overtime(cfg), sh = r.shortage(cfg);
            if (sh > 0) {
                otColor = R.color.t_red;
                todayOtLabel.setText("نقص اليوم");
                todayOt.setText(Calc.dur(sh));
            } else {
                todayOtLabel.setText("أوفر تايم اليوم");
                todayOt.setText(Calc.dur(ot));
            }
        } else {
            todayStayLabel.setText("مدة البقاء");
            todayStay.setText("--");
            todayOtLabel.setText("الأوفر تايم");
            todayOt.setText("--");
        }
        tint(otTile, otColor);
        tint(hero, r != null && r.isOpen() ? R.color.t_green
                : r != null && r.hasOut() ? R.color.t_indigo : R.color.t_slate);
        int late = r != null ? r.late(cfg) : 0;
        todayLate.setVisibility(late > 0 ? View.VISIBLE : View.GONE);
        todayLate.setText("متأخر " + Calc.dur(late));
        boolean canOut = r != null && r.hasIn();
        btnOut.setEnabled(canOut);
        btnOut.setAlpha(canOut ? 1f : 0.45f);
        presenceIcon.setImageResource(cfg.detectMode == Config.DETECT_LOCATION ? R.drawable.ic_pin : R.drawable.ic_wifi);
        wifiStatus.setText(Presence.describe(this, cfg));

        renderMonth(cfg);
        renderSetup(cfg);
    }

    private void renderMonth(Config cfg) {
        monthTitle.setText(Calc.monthName(month));
        btnNext.setEnabled(month.isBefore(YearMonth.now()));
        btnNext.setAlpha(btnNext.isEnabled() ? 1f : 0.3f);

        List<Record> records = Db.get(this).month(month);
        ReportBuilder.Summary s = ReportBuilder.summarize(records, cfg);
        sumDays.setText(String.valueOf(s.days));
        sumOt.setText(Calc.dur(s.overtime));
        sumShort.setText(Calc.dur(s.shortage));
        sumLate.setText(Calc.dur(s.late));
        payRow.setVisibility(cfg.hourlyRate() > 0 ? View.VISIBLE : View.GONE);
        sumPay.setText("قيمة الأوفر تايم: " + ReportBuilder.money(s.overtimePay) + " ريال");
        chart.setData(month, records, cfg);

        recordList.removeAllViews();
        emptyText.setVisibility(records.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inf = getLayoutInflater();
        List<Record> newestFirst = new ArrayList<>(records);
        java.util.Collections.reverse(newestFirst);
        for (Record r : newestFirst) {
            View row = inf.inflate(R.layout.item_record, recordList, false);
            ((TextView) row.findViewById(R.id.rDay)).setText(Calc.dayName(r.date));
            ((TextView) row.findViewById(R.id.rDate)).setText(String.valueOf(r.date.getDayOfMonth()));
            ((TextView) row.findViewById(R.id.rTimes)).setText(
                    "حضور\u00A0" + Calc.time(r.in) + "   •   انصراف\u00A0" + Calc.time(r.out));

            List<String> notes = new ArrayList<>();
            if (!cfg.isWorkDay(r.date)) notes.add("يوم عطلة");
            if (r.late(cfg) > 0) notes.add("متأخر " + Calc.dur(r.late(cfg)));
            if (Record.MANUAL.equals(r.inSrc) || Record.MANUAL.equals(r.outSrc)) notes.add("يدوي");
            if (r.note != null && !r.note.isEmpty()) notes.add(r.note);
            TextView note = row.findViewById(R.id.rNote);
            note.setText(String.join(" • ", notes));
            note.setVisibility(notes.isEmpty() ? View.GONE : View.VISIBLE);

            TextView badge = row.findViewById(R.id.rBadge);
            if (r.isOpen()) {
                badge.setText("مفتوح");
                badge.setTextColor(getColor(R.color.warn));
                badge.getBackground().mutate().setTint(getColor(R.color.setup_bg));
            } else if (r.stay() >= 0) {
                int ot = r.overtime(cfg), sh = r.shortage(cfg);
                if (sh > 0) {
                    badge.setText("‎-" + Calc.dur(sh));
                    badge.setTextColor(getColor(R.color.bad));
                    badge.getBackground().mutate().setTint(getColor(R.color.chip_short));
                } else {
                    badge.setText("‎+" + Calc.dur(ot));
                    badge.setTextColor(getColor(R.color.ok));
                    badge.getBackground().mutate().setTint(getColor(R.color.chip_ot));
                }
            } else {
                badge.setText("—");
                badge.setTextColor(getColor(R.color.muted));
                badge.getBackground().mutate().setTint(getColor(R.color.bg));
            }
            row.setOnClickListener(v -> openEditor(r.date));
            recordList.addView(row);
        }
    }

    /* ------------------------- تعديل يوم ------------------------- */

    private void pickDay() {
        LocalDate t = LocalDate.now();
        DatePickerDialog dlg = new DatePickerDialog(this,
                (v, y, m, d) -> openEditor(LocalDate.of(y, m + 1, d)),
                t.getYear(), t.getMonthValue() - 1, t.getDayOfMonth());
        dlg.getDatePicker().setMaxDate(System.currentTimeMillis());
        dlg.show();
    }

    private void openEditor(LocalDate date) {
        Db db = Db.get(this);
        Config cfg = SettingsStore.load(this);
        Record existing = db.find(date);
        Record r = existing != null ? existing : new Record(date);
        final int[] in = {r.in};
        final int[] out = {r.out};

        View v = getLayoutInflater().inflate(R.layout.dialog_record, null);
        Button bIn = v.findViewById(R.id.dIn);
        Button bOut = v.findViewById(R.id.dOut);
        TextView summary = v.findViewById(R.id.dSummary);
        EditText note = v.findViewById(R.id.dNote);
        note.setText(r.note);

        Runnable update = () -> {
            bIn.setText(in[0] >= 0 ? Calc.time(in[0]) : "اختر الوقت");
            bOut.setText(out[0] >= 0 ? Calc.time(out[0]) : "اختر الوقت");
            Record tmp = new Record(date);
            tmp.in = in[0];
            tmp.out = out[0];
            if (tmp.stay() >= 0) {
                String pay = cfg.hourlyRate() > 0
                        ? " • " + ReportBuilder.money(tmp.overtimePay(cfg)) + " ريال" : "";
                int worked = tmp.worked(cfg);
                summary.setText("مدة البقاء " + Calc.dur(tmp.stay())
                        + (worked != tmp.stay() ? " • عمل فعلي " + Calc.dur(worked) : "") + "\nأوفر تايم "
                        + Calc.dur(tmp.overtime(cfg)) + pay + " • نقص " + Calc.dur(tmp.shortage(cfg)));
            } else {
                summary.setText(cfg.isWorkDay(date) ? "" : "يوم عطلة: كل مدة العمل أوفر تايم");
            }
            summary.setVisibility(summary.length() > 0 ? View.VISIBLE : View.GONE);
        };
        update.run();

        bIn.setOnClickListener(x -> pickTime(in[0] >= 0 ? in[0] : cfg.inEnd - 60, m -> {
            in[0] = m;
            update.run();
        }));
        bOut.setOnClickListener(x -> pickTime(out[0] >= 0 ? out[0] : cfg.outStart, m -> {
            out[0] = m;
            update.run();
        }));
        v.findViewById(R.id.dInClear).setOnClickListener(x -> {
            in[0] = Calc.NONE;
            update.run();
        });
        v.findViewById(R.id.dOutClear).setOnClickListener(x -> {
            out[0] = Calc.NONE;
            update.run();
        });

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(Calc.dayName(date) + " " + date)
                .setView(v)
                .setPositiveButton("حفظ", null)
                .setNegativeButton("إلغاء", null);
        if (existing != null) {
            b.setNeutralButton("حذف اليوم", (d, w) -> new AlertDialog.Builder(this)
                    .setMessage("حذف سجل يوم " + date + "؟")
                    .setPositiveButton("حذف", (d2, w2) -> {
                        db.delete(date);
                        AttendanceEngine.recordEdited(this, date);
                        refresh();
                    })
                    .setNegativeButton("إلغاء", null)
                    .show());
        }
        AlertDialog dlg = b.create();
        dlg.setOnShowListener(x -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(y -> {
            if (out[0] >= 0 && in[0] < 0) {
                toast("أدخل وقت الحضور أولاً");
                return;
            }
            if (in[0] != r.in) r.inSrc = Record.MANUAL;
            if (out[0] != r.out) r.outSrc = Record.MANUAL;
            r.in = in[0];
            r.out = out[0];
            r.note = note.getText().toString().trim();
            if (r.hasOut()) r.removeNote(AttendanceEngine.NOTE_FORGOT);
            if (!r.hasIn() && !r.hasOut() && r.note.isEmpty()) db.delete(date);
            else db.save(r);
            AttendanceEngine.recordEdited(this, date);
            month = YearMonth.from(date);
            refresh();
            dlg.dismiss();
        }));
        dlg.show();
    }

    private interface MinuteCallback {
        void onMinute(int minute);
    }

    private void pickTime(int initial, MinuteCallback cb) {
        new TimePickerDialog(this, (tp, h, m) -> cb.onMinute(h * 60 + m),
                initial / 60, initial % 60, true).show();
    }

    /* ------------------------- الإعداد والصلاحيات ------------------------- */

    private boolean granted(String perm) {
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean notificationsOk() {
        return Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS);
    }

    private boolean batteryOk() {
        PowerManager pm = getSystemService(PowerManager.class);
        return pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void renderSetup(Config cfg) {
        if (!cfg.autoEnabled) {
            setupCard.setVisibility(View.GONE);
            return;
        }
        List<String> missing = new ArrayList<>();
        if (!WifiUtil.hasFineLocation(this)) missing.add("• صلاحية الموقع (لازمة لقراءة اسم شبكة الوايفاي)");
        if (!notificationsOk()) missing.add("• صلاحية الإشعارات");
        if (!cfg.detectionConfigured()) missing.add("• تحديد شبكة العمل أو موقع العمل");
        if (!WifiUtil.hasBackgroundLocation(this)) missing.add("• السماح بالموقع «طوال الوقت» ليعمل التسجيل والتطبيق مغلق");
        if (!WifiUtil.isLocationEnabled(this)) missing.add("• تشغيل خدمة الموقع (GPS) في الجوال");
        if (!batteryOk()) missing.add("• استثناء التطبيق من توفير البطارية حتى لا يوقفه النظام");
        setupCard.setVisibility(missing.isEmpty() ? View.GONE : View.VISIBLE);
        setupText.setText(String.join("\n", missing));
    }

    private void nextSetupStep() {
        Config cfg = SettingsStore.load(this);
        if (!WifiUtil.hasFineLocation(this)) {
            if (askedBasic && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
                openAppSettings();
                return;
            }
            askedBasic = true;
            List<String> perms = new ArrayList<>();
            perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
            perms.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS);
            requestPermissions(perms.toArray(new String[0]), REQ_BASIC);
        } else if (!notificationsOk()) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
        } else if (!cfg.detectionConfigured()) {
            startActivity(new Intent(this, SettingsActivity.class));
        } else if (!WifiUtil.hasBackgroundLocation(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("الموقع في الخلفية")
                    .setMessage("ليعرف التطبيق أنك اتصلت بشبكة العمل وهو مغلق، اختر في الصفحة التالية:\n«السماح طوال الوقت»"
                            + "\n\nالتطبيق لا يتتبّع موقعك؛ أندرويد يشترط هذه الصلاحية لقراءة اسم شبكة الوايفاي فقط.")
                    .setPositiveButton("متابعة", (d, w) -> {
                        if (askedBackground) {
                            openAppSettings();
                        } else {
                            askedBackground = true;
                            requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION},
                                    REQ_BACKGROUND);
                        }
                    })
                    .setNegativeButton("لاحقاً", null)
                    .show();
        } else if (!WifiUtil.isLocationEnabled(this)) {
            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        } else if (!batteryOk()) {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
            } catch (RuntimeException e) {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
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
        WifiMonitorService.sync(this, true);
        refresh();
    }

    /** سطر «عمل فعلي» تحت مدة البقاء إذا كانت هناك استراحة مخصومة */
    private void showWorked(Config cfg, int stay) {
        int worked = cfg.workedMinutes(stay);
        if (worked >= 0 && worked != stay) {
            todayWorked.setText("عمل فعلي " + Calc.dur(worked));
            todayWorked.setVisibility(View.VISIBLE);
        }
    }

    private void tint(View v, int colorRes) {
        v.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(colorRes)));
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
