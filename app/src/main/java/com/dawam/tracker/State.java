package com.dawam.tracker;

import android.content.Context;
import android.content.SharedPreferences;

/** حالة التطبيق الداخلية بين الأحداث (مهلة الانصراف، آخر انقطاع...) */
public final class State {
    private final SharedPreferences p;

    public State(Context c) {
        p = c.getSharedPreferences("state", Context.MODE_PRIVATE);
    }

    /** وقت قطع الشبكة الذي بدأت معه مهلة الانصراف، أو 0 */
    public long pendingAt() {
        return p.getLong("pendingAt", 0);
    }

    public void setPendingAt(long v) {
        p.edit().putLong("pendingAt", v).commit();
    }

    /** آخر حالة معروفة: متصل بشبكة العمل؟ */
    public boolean onWork() {
        return p.getBoolean("onWork", false);
    }

    public void setOnWork(boolean v) {
        p.edit().putBoolean("onWork", v).commit();
    }

    public long lastDisconnectAt() {
        return p.getLong("lastDisconnectAt", 0);
    }

    public void setLastDisconnectAt(long v) {
        p.edit().putLong("lastDisconnectAt", v).commit();
    }

    /** آخر شهر كُتب فيه التقرير (لكتابة مجموع الشهر عند بداية شهر جديد) */
    public String reportMonth() {
        return p.getString("reportMonth", "");
    }

    public void setReportMonth(String v) {
        p.edit().putString("reportMonth", v).apply();
    }

    /** اكتمل معالج الإعداد الأول */
    public boolean setupDone() {
        return p.getBoolean("setupDone", false);
    }

    public void setSetupDone(boolean v) {
        p.edit().putBoolean("setupDone", v).apply();
    }

    /** رابط ملف في مجلد Download/Dawam يملكه التطبيق */
    public String fileUri(String name) {
        return p.getString("file:" + name, "");
    }

    public void setFileUri(String name, String uri) {
        p.edit().putString("file:" + name, uri).apply();
    }
}
