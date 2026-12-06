package com.dawam.tracker;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

/** حفظ النسخة الاحتياطية واستعادتها من ملف يختاره المستخدم */
final class BackupActions {
    static final int REQ_RESTORE = 900;

    private BackupActions() {
    }

    static void backupNow(Activity a) {
        Uri uri = ReportWriter.write(a);
        Toast.makeText(a, uri != null
                ? "تم حفظ النسخة في Download/Dawam/" + ReportWriter.BACKUP_NAME
                : "تعذّر حفظ النسخة", Toast.LENGTH_LONG).show();
    }

    /** يفتح منتقي الملفات؛ النتيجة تصل إلى onActivityResult بالرمز REQ_RESTORE */
    static void pickFile(Activity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*");
        try {
            a.startActivityForResult(i, REQ_RESTORE);
        } catch (RuntimeException e) {
            Toast.makeText(a, "لا يوجد تطبيق لاختيار الملفات", Toast.LENGTH_LONG).show();
        }
    }

    /** يقرأ الملف ويطلب التأكيد ثم يستعيد السجلات والإعدادات */
    static void restore(Activity a, Uri uri, Runnable onDone) {
        Backup.Data data;
        try {
            data = Backup.fromJson(ReportWriter.readText(a, uri));
        } catch (Exception e) {
            new AlertDialog.Builder(a)
                    .setTitle("تعذّرت الاستعادة")
                    .setMessage("اختر الملف DawamBackup.json من مجلد Download/Dawam.\n\n" + e.getMessage())
                    .setPositiveButton("حسناً", null)
                    .show();
            return;
        }
        new AlertDialog.Builder(a)
                .setTitle("استعادة النسخة الاحتياطية")
                .setMessage("سيتم استعادة " + data.records.size() + " يوماً والإعدادات.\n"
                        + "الأيام الموجودة بنفس التاريخ ستُستبدل.")
                .setPositiveButton("استعادة", (d, w) -> {
                    Db db = Db.get(a);
                    for (Record r : data.records) db.save(r);
                    SettingsStore.save(a, data.config);
                    new State(a).setSetupDone(true);
                    Alarms.scheduleAll(a);
                    WifiMonitorService.sync(a, true);
                    AttendanceEngine.recordEdited(a, null);
                    Toast.makeText(a, "تمت الاستعادة", Toast.LENGTH_LONG).show();
                    if (onDone != null) onDone.run();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }
}
