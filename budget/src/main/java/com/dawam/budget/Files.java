package com.dawam.budget;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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

/** الملفات في مجلد Download/Mizanyati: النسخة الاحتياطية وتقارير Excel و PDF */
public final class Files {
    static final String FOLDER = Environment.DIRECTORY_DOWNLOADS + "/Mizanyati";
    static final String BACKUP_NAME = "MizanyatiBackup.json";
    static final String XLSX_NAME = "MizanyatiReport.xlsx";
    static final String XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private Files() {
    }

    /** نسخة احتياطية تلقائية بعد كل تعديل */
    static void autoBackup(Context c, String json) {
        try {
            write(c, BACKUP_NAME, "application/json", json.getBytes(StandardCharsets.UTF_8));
        } catch (RuntimeException ignored) {
        }
    }

    static Uri writeReport(Context c) {
        try {
            return write(c, XLSX_NAME, XLSX_MIME, Report.xlsx(Store.get(c), java.time.LocalDate.now()));
        } catch (RuntimeException e) {
            return null;
        }
    }

    static void share(Activity a, Uri uri, String mime, String subject) {
        if (uri == null) {
            Toast.makeText(a, "تعذّر إنشاء الملف", Toast.LENGTH_LONG).show();
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, subject).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        a.startActivity(Intent.createChooser(send, "مشاركة " + subject));
    }

    static String readText(Context c, Uri uri) throws java.io.IOException {
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new java.io.IOException("cannot open");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 30 * 1024 * 1024) throw new java.io.IOException("too large");
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("files", Context.MODE_PRIVATE);
    }

    /** يكتب ملفاً في Download/Mizanyati ويستبدل محتواه إن كان موجوداً */
    static synchronized Uri write(Context c, String name, String mime, byte[] data) {
        ContentResolver cr = c.getContentResolver();
        String saved = prefs(c).getString(name, "");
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
        prefs(c).edit().putString(name, uri.toString()).apply();
        return uri;
    }

    private static Uri findExisting(ContentResolver cr, String name) {
        String[] proj = {MediaStore.MediaColumns._ID};
        String sel = MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?";
        try (Cursor c = cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, proj, sel, new String[]{name, FOLDER + "%"},
                null)) {
            if (c != null && c.moveToFirst()) {
                return Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, String.valueOf(c.getLong(0)));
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
