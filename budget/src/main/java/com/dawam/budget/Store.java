package com.dawam.budget;

import android.content.Context;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** حفظ البيانات في ملف داخلي (كتابة آمنة)، مع نسخة احتياطية تلقائية في مجلد التنزيلات */
public final class Store {
    private static Data data;

    private Store() {
    }

    private static AtomicFile file(Context c) {
        return new AtomicFile(new File(c.getFilesDir(), "mizanyati.json"));
    }

    public static synchronized Data get(Context c) {
        if (data == null) {
            AtomicFile f = file(c.getApplicationContext());
            try {
                data = Data.fromJson(new String(f.readFully(), StandardCharsets.UTF_8));
            } catch (Exception e) {
                data = Data.fresh();
            }
        }
        Cycle.earlyStarts = data.salaryDates; // قد يكون ملف استعادة أُلغي قد غيّرها
        return data;
    }

    /** يحفظ ويحدّث الويدجت ويكتب النسخة الاحتياطية */
    public static synchronized void save(Context c) {
        if (data == null) return;
        Context app = c.getApplicationContext();
        String json = data.toJsonString();
        AtomicFile f = file(app);
        FileOutputStream out = null;
        try {
            out = f.startWrite();
            out.write(json.getBytes(StandardCharsets.UTF_8));
            f.finishWrite(out);
        } catch (IOException e) {
            if (out != null) f.failWrite(out);
        }
        Files.autoBackup(app, json);
        BudgetWidget.updateAll(app);
    }

    /** استبدال كل البيانات (الاستعادة من نسخة احتياطية) */
    public static synchronized void replace(Context c, Data d) {
        data = d;
        save(c);
    }
}
