package com.dawam.tracker;

import android.Manifest;
import android.app.Activity;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.time.DayOfWeek;

public class SettingsActivity extends Activity {
    private static final String[] TIME_LABELS = {
            "بداية نافذة الحضور",
            "نهاية نافذة الحضور",
            "بداية نافذة الانصراف",
            "نهاية نافذة الانصراف",
            "تذكير إذا لم يُسجَّل الحضور",
            "إعادة الضبط إذا نُسي الانصراف",
    };
    private static final DayOfWeek[] WEEK = {
            DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY};
    private static final String[] WEEK_NAMES = {
            "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};

    private final int[] times = new int[TIME_LABELS.length];
    private final Button[] timeButtons = new Button[TIME_LABELS.length];
    private final CheckBox[] dayBoxes = new CheckBox[WEEK.length];

    private Switch sAuto;
    private EditText sSsid, sHours, sGrace;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);

        sAuto = findViewById(R.id.sAuto);
        sSsid = findViewById(R.id.sSsid);
        sHours = findViewById(R.id.sHours);
        sGrace = findViewById(R.id.sGrace);

        Config cfg = SettingsStore.load(this);
        sAuto.setChecked(cfg.autoEnabled);
        sSsid.setText(cfg.ssid);
        sHours.setText(Calc.minutesToHours(cfg.workMinutes));
        sGrace.setText(String.valueOf(cfg.graceMinutes));

        int[] values = {cfg.inStart, cfg.inEnd, cfg.outStart, cfg.outEnd, cfg.reminderAt, cfg.resetAt};
        System.arraycopy(values, 0, times, 0, times.length);
        LinearLayout timesBox = findViewById(R.id.sTimes);
        for (int i = 0; i < TIME_LABELS.length; i++) timesBox.addView(timeRow(i));

        LinearLayout daysBox = findViewById(R.id.sDays);
        for (int i = 0; i < WEEK.length; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(WEEK_NAMES[i]);
            cb.setTextSize(16);
            cb.setChecked((cfg.workDaysMask & Config.bit(WEEK[i])) != 0);
            dayBoxes[i] = cb;
            daysBox.addView(cb);
        }

        findViewById(R.id.sUseCurrent).setOnClickListener(v -> useCurrentNetwork());
        findViewById(R.id.sSave).setOnClickListener(v -> save());
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private LinearLayout timeRow(int i) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(6);
        row.setPadding(0, pad, 0, pad);

        TextView label = new TextView(this);
        label.setText(TIME_LABELS[i]);
        label.setTextSize(15);
        label.setTextColor(getColor(R.color.text));
        row.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        Button b = new Button(this, null, 0, R.style.SecondaryButton);
        b.setText(Calc.time(times[i]));
        b.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, m) -> {
            times[i] = h * 60 + m;
            b.setText(Calc.time(times[i]));
        }, times[i] / 60, times[i] % 60, true).show());
        timeButtons[i] = b;
        row.addView(b, new LinearLayout.LayoutParams(dp(96), dp(44)));
        return row;
    }

    private void useCurrentNetwork() {
        if (!WifiUtil.hasFineLocation(this)) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
            return;
        }
        String ssid = WifiUtil.currentSsid(this);
        if (ssid.isEmpty()) {
            Toast.makeText(this, "لست متصلاً بالوايفاي، أو خدمة الموقع مغلقة", Toast.LENGTH_LONG).show();
        } else {
            sSsid.setText(ssid);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (WifiUtil.hasFineLocation(this)) useCurrentNetwork();
    }

    private void save() {
        Config cfg = SettingsStore.load(this);
        int work = Calc.hoursToMinutes(sHours.getText().toString(), -1);
        if (work <= 0) {
            sHours.setError("أدخل عدد ساعات صحيحاً");
            return;
        }
        int grace;
        try {
            grace = Integer.parseInt(sGrace.getText().toString().trim());
        } catch (NumberFormatException e) {
            grace = -1;
        }
        if (grace < 0 || grace > 600) {
            sGrace.setError("أدخل عدد دقائق بين 0 و 600");
            return;
        }
        int mask = 0;
        for (int i = 0; i < WEEK.length; i++) if (dayBoxes[i].isChecked()) mask |= Config.bit(WEEK[i]);

        cfg.autoEnabled = sAuto.isChecked();
        cfg.ssid = sSsid.getText().toString().trim();
        cfg.workMinutes = work;
        cfg.graceMinutes = grace;
        cfg.inStart = times[0];
        cfg.inEnd = times[1];
        cfg.outStart = times[2];
        cfg.outEnd = times[3];
        cfg.reminderAt = times[4];
        cfg.resetAt = times[5];
        cfg.workDaysMask = mask;
        SettingsStore.save(this, cfg);

        Alarms.scheduleAll(this);
        WifiMonitorService.sync(this, true);
        ReportWriter.write(this);
        Toast.makeText(this, "تم الحفظ", Toast.LENGTH_SHORT).show();
        finish();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
