package com.dawam.tracker;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * يتيح لتطبيق «ميزانيتي» قراءة الأوفر تايم الشهري (للقراءة فقط).
 * محمي بصلاحية من نوع signature: لا يقرؤه إلا تطبيق موقَّع بنفس المفتاح.
 * الأعمدة: month (yyyy-MM)، overtime_minutes، overtime_pay، days.
 */
public class OvertimeProvider extends ContentProvider {
    public static final String AUTHORITY = "com.dawam.tracker.overtime";
    static final String[] COLUMNS = {"month", "overtime_minutes", "overtime_pay", "days"};

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        Context c = getContext();
        MatrixCursor out = new MatrixCursor(COLUMNS);
        if (c == null) return out;
        Config cfg = SettingsStore.load(c);
        Map<YearMonth, List<Record>> months = ReportBuilder.byMonth(Db.get(c).all());
        for (Map.Entry<YearMonth, List<Record>> e : months.entrySet()) {
            ReportBuilder.Summary s = ReportBuilder.summarize(e.getValue(), cfg);
            out.addRow(new Object[]{e.getKey().toString(), s.overtime, s.overtimePay, s.days});
        }
        return out;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.dir/vnd.com.dawam.tracker.overtime";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("read only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read only");
    }
}
