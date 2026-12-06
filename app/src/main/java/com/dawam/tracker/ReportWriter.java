package com.dawam.tracker;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.widget.Toast;

import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;

/** يكتب تقرير CSV في مجلد Download/Dawam ويشاركه */
public final class ReportWriter {
    static final String FILE_NAME = "DawamReport.csv";
    static final String FOLDER = Environment.DIRECTORY_DOWNLOADS + "/Dawam";

    private ReportWriter() {
    }

    /** يعيد كتابة التقرير كاملاً من قاعدة البيانات. يعيد رابط الملف أو null عند الفشل */
    public static synchronized Uri write(Context c) {
        try {
            YearMonth now = YearMonth.now();
            String csv = ReportBuilder.build(Db.get(c).all(), SettingsStore.load(c), now);
            byte[] data = csv.getBytes(StandardCharsets.UTF_8);
            ContentResolver cr = c.getContentResolver();
            State st = new State(c);

            String saved = st.reportUri();
            if (!saved.isEmpty()) {
                Uri uri = Uri.parse(saved);
                if (tryWrite(cr, uri, data)) {
                    st.setReportMonth(now.toString());
                    return uri;
                }
            }
            Uri uri = findExisting(cr);
            if (uri == null || !tryWrite(cr, uri, data)) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME);
                v.put(MediaStore.MediaColumns.MIME_TYPE, "text/csv");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER);
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (uri == null) return null;
                boolean ok = tryWrite(cr, uri, data);
                v.clear();
                v.put(MediaStore.MediaColumns.IS_PENDING, 0);
                cr.update(uri, v, null, null);
                if (!ok) return null;
            }
            st.setReportUri(uri.toString());
            st.setReportMonth(now.toString());
            return uri;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** عند بداية شهر جديد يُعاد كتابة التقرير ليتضمن مجموع الشهر المنتهي */
    public static void writeIfMonthChanged(Context c) {
        if (!YearMonth.now().toString().equals(new State(c).reportMonth())) write(c);
    }

    public static void share(Activity a) {
        Uri uri = write(a);
        if (uri == null) {
            Toast.makeText(a, "تعذّر إنشاء التقرير", Toast.LENGTH_LONG).show();
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/csv")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "تقرير الدوام")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        a.startActivity(Intent.createChooser(send, "مشاركة التقرير"));
    }

    private static Uri findExisting(ContentResolver cr) {
        String[] proj = {MediaStore.MediaColumns._ID};
        String sel = MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?";
        try (Cursor c = cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, proj, sel,
                new String[]{FILE_NAME, FOLDER + "%"}, null)) {
            if (c != null && c.moveToFirst()) {
                return Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        String.valueOf(c.getLong(0)));
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    private static boolean tryWrite(ContentResolver cr, Uri uri, byte[] data) {
        try (ParcelFileDescriptor pfd = cr.openFileDescriptor(uri, "rwt");
             FileOutputStream out = new FileOutputStream(pfd.getFileDescriptor())) {
            out.getChannel().truncate(0);
            out.write(data);
            out.flush();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
