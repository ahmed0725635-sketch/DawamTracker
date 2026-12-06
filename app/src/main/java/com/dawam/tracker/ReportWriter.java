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

import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.List;

/** يكتب الملفات في مجلد Download/Dawam: تقرير Excel، النسخة الاحتياطية، وتقارير PDF */
public final class ReportWriter {
    static final String FOLDER = Environment.DIRECTORY_DOWNLOADS + "/Dawam";
    static final String XLSX_NAME = "DawamReport.xlsx";
    static final String BACKUP_NAME = "DawamBackup.json";
    static final String XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private ReportWriter() {
    }

    /**
     * يعيد كتابة تقرير Excel والنسخة الاحتياطية من قاعدة البيانات.
     *
     * @return رابط تقرير Excel أو null عند الفشل
     */
    public static synchronized Uri write(Context c) {
        try {
            YearMonth now = YearMonth.now();
            Config cfg = SettingsStore.load(c);
            List<Record> all = Db.get(c).all();
            Uri xlsx = writeFile(c, XLSX_NAME, XLSX_MIME, XlsxBuilder.build(all, cfg, now));
            writeFile(c, BACKUP_NAME, "application/json",
                    Backup.toJson(cfg, all).getBytes(StandardCharsets.UTF_8));
            if (xlsx != null) new State(c).setReportMonth(now.toString());
            return xlsx;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** عند بداية شهر جديد يُعاد كتابة التقرير ليتضمن مجموع الشهر المنتهي */
    public static void writeIfMonthChanged(Context c) {
        if (!YearMonth.now().toString().equals(new State(c).reportMonth())) write(c);
    }

    /** تقرير PDF لشهر معيّن */
    public static Uri writePdf(Context c, YearMonth ym) {
        try {
            byte[] pdf = MonthPdf.build(Db.get(c).month(ym), SettingsStore.load(c), ym);
            return writeFile(c, "Dawam-" + ym + ".pdf", "application/pdf", pdf);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static void share(Activity a) {
        shareUri(a, write(a), XLSX_MIME, "تقرير الدوام");
    }

    public static void sharePdf(Activity a, YearMonth ym) {
        shareUri(a, writePdf(a, ym), "application/pdf", "تقرير الدوام " + Calc.monthName(ym));
    }

    private static void shareUri(Activity a, Uri uri, String mime, String subject) {
        if (uri == null) {
            Toast.makeText(a, "تعذّر إنشاء التقرير", Toast.LENGTH_LONG).show();
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType(mime)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, subject)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        a.startActivity(Intent.createChooser(send, "مشاركة " + subject));
    }

    /** قراءة ملف يختاره المستخدم (لاستعادة النسخة الاحتياطية) */
    public static String readText(Context c, Uri uri) throws java.io.IOException {
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new java.io.IOException("cannot open");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 20 * 1024 * 1024) throw new java.io.IOException("too large");
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    /* ------------------------- الكتابة عبر MediaStore ------------------------- */

    /** يكتب ملفاً في Download/Dawam ويستبدل محتواه إن كان موجوداً */
    static synchronized Uri writeFile(Context c, String name, String mime, byte[] data) {
        ContentResolver cr = c.getContentResolver();
        State st = new State(c);

        String saved = st.fileUri(name);
        if (!saved.isEmpty()) {
            Uri uri = Uri.parse(saved);
            if (tryWrite(cr, uri, data)) return uri;
        }
        Uri uri = findExisting(cr, name);
        if (uri == null || !tryWrite(cr, uri, data)) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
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
        st.setFileUri(name, uri.toString());
        return uri;
    }

    private static Uri findExisting(ContentResolver cr, String name) {
        String[] proj = {MediaStore.MediaColumns._ID};
        String sel = MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?";
        try (Cursor c = cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, proj, sel,
                new String[]{name, FOLDER + "%"}, null)) {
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
