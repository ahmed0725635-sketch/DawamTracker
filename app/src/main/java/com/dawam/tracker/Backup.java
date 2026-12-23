package com.dawam.tracker;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** تحويل الإعدادات والسجلات إلى ملف نسخة احتياطية (JSON) والعكس */
public final class Backup {
    public static final int VERSION = 1;

    private Backup() {
    }

    public static final class Data {
        public Config config;
        public List<Record> records = new ArrayList<>();
    }

    public static String toJson(Config c, List<Record> records) {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "DawamTracker");
            root.put("version", VERSION);
            root.put("settings", settingsToJson(c));
            JSONArray arr = new JSONArray();
            for (Record r : records) {
                JSONObject o = new JSONObject();
                o.put("date", r.date.toString());
                o.put("in", r.in);
                o.put("out", r.out);
                o.put("inSrc", r.inSrc);
                o.put("outSrc", r.outSrc);
                o.put("note", r.note);
                arr.put(o);
            }
            root.put("records", arr);
            return root.toString(1);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** @throws IllegalArgumentException إذا لم يكن الملف نسخة احتياطية صالحة */
    public static Data fromJson(String json) {
        try {
            JSONObject root = new JSONObject(json);
            if (!"DawamTracker".equals(root.optString("app"))) {
                throw new IllegalArgumentException("ليس ملف نسخة احتياطية لسجل الدوام");
            }
            Data d = new Data();
            d.config = settingsFromJson(root.optJSONObject("settings"));
            JSONArray arr = root.optJSONArray("records");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    Record r = new Record(LocalDate.parse(o.getString("date")));
                    r.in = o.optInt("in", Calc.NONE);
                    r.out = o.optInt("out", Calc.NONE);
                    r.inSrc = o.optString("inSrc", "");
                    r.outSrc = o.optString("outSrc", "");
                    r.note = o.optString("note", "");
                    d.records.add(r);
                }
            }
            return d;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            // JSONException (وأي خطأ في القراءة)
            throw new IllegalArgumentException("الملف تالف أو غير صالح", e);
        }
    }

    private static JSONObject settingsToJson(Config c) throws Exception {
        JSONObject o = new JSONObject();
        o.put("autoEnabled", c.autoEnabled);
        o.put("ssid", c.ssid);
        o.put("workMinutes", c.workMinutes);
        o.put("inStart", c.inStart);
        o.put("inEnd", c.inEnd);
        o.put("outStart", c.outStart);
        o.put("outEnd", c.outEnd);
        o.put("graceMinutes", c.graceMinutes);
        o.put("breakMinutes", c.breakMinutes);
        o.put("reminderAt", c.reminderAt);
        o.put("resetAt", c.resetAt);
        o.put("workDaysMask", c.workDaysMask);
        o.put("lateCheckIn", c.lateCheckIn);
        o.put("lateAfter", c.lateAfter);
        o.put("detectMode", c.detectMode);
        if (c.hasWorkLocation()) {
            o.put("workLat", c.workLat);
            o.put("workLon", c.workLon);
        }
        o.put("workRadius", c.workRadius);
        o.put("salary", c.salary);
        o.put("salaryDivisorDays", c.salaryDivisorDays);
        o.put("otRate", c.otRate);
        o.put("holidayRate", c.holidayRate);
        o.put("wholeHours", c.wholeHours);
        o.put("employeeName", c.employeeName);
        return o;
    }

    private static Config settingsFromJson(JSONObject o) {
        Config d = new Config();
        if (o == null) return d;
        Config c = new Config();
        c.autoEnabled = o.optBoolean("autoEnabled", d.autoEnabled);
        c.ssid = o.optString("ssid", d.ssid);
        c.workMinutes = o.optInt("workMinutes", d.workMinutes);
        c.inStart = o.optInt("inStart", d.inStart);
        c.inEnd = o.optInt("inEnd", d.inEnd);
        c.outStart = o.optInt("outStart", d.outStart);
        c.outEnd = o.optInt("outEnd", d.outEnd);
        c.graceMinutes = o.optInt("graceMinutes", d.graceMinutes);
        c.breakMinutes = o.optInt("breakMinutes", d.breakMinutes);
        c.reminderAt = o.optInt("reminderAt", d.reminderAt);
        c.resetAt = o.optInt("resetAt", d.resetAt);
        c.workDaysMask = o.optInt("workDaysMask", d.workDaysMask);
        c.lateCheckIn = o.optBoolean("lateCheckIn", d.lateCheckIn);
        c.lateAfter = o.optInt("lateAfter", d.lateAfter);
        c.detectMode = o.optInt("detectMode", d.detectMode);
        c.workLat = o.has("workLat") ? o.optDouble("workLat", Double.NaN) : Double.NaN;
        c.workLon = o.has("workLon") ? o.optDouble("workLon", Double.NaN) : Double.NaN;
        c.workRadius = o.optInt("workRadius", d.workRadius);
        c.salary = o.optDouble("salary", d.salary);
        c.salaryDivisorDays = o.optInt("salaryDivisorDays", d.salaryDivisorDays);
        c.otRate = o.optDouble("otRate", d.otRate);
        c.holidayRate = o.optDouble("holidayRate", d.holidayRate);
        c.wholeHours = o.optBoolean("wholeHours", d.wholeHours);
        c.employeeName = o.optString("employeeName", d.employeeName);
        return c;
    }
}
