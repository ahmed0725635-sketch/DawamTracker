package com.dawam.tracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** قاعدة بيانات السجلات: سجل واحد لكل يوم */
public final class Db extends SQLiteOpenHelper {
    private static final String TABLE = "days";
    private static final String[] COLS = {"date", "in_min", "out_min", "in_src", "out_src", "note"};
    private static Db instance;

    public static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private Db(Context c) {
        super(c, "dawam.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "date TEXT PRIMARY KEY, "
                + "in_min INTEGER NOT NULL DEFAULT -1, "
                + "out_min INTEGER NOT NULL DEFAULT -1, "
                + "in_src TEXT NOT NULL DEFAULT '', "
                + "out_src TEXT NOT NULL DEFAULT '', "
                + "note TEXT NOT NULL DEFAULT '')");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    public synchronized Record find(LocalDate date) {
        try (Cursor c = getReadableDatabase().query(TABLE, COLS, "date=?",
                new String[]{date.toString()}, null, null, null)) {
            return c.moveToFirst() ? read(c) : null;
        }
    }

    /** يعيد سجل اليوم أو سجلاً جديداً فارغاً (غير محفوظ) */
    public Record findOrNew(LocalDate date) {
        Record r = find(date);
        return r != null ? r : new Record(date);
    }

    public synchronized void save(Record r) {
        ContentValues v = new ContentValues();
        v.put("date", r.date.toString());
        v.put("in_min", r.in);
        v.put("out_min", r.out);
        v.put("in_src", nz(r.inSrc));
        v.put("out_src", nz(r.outSrc));
        v.put("note", nz(r.note));
        getWritableDatabase().insertWithOnConflict(TABLE, null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized void delete(LocalDate date) {
        getWritableDatabase().delete(TABLE, "date=?", new String[]{date.toString()});
    }

    public synchronized List<Record> all() {
        return query(null, null);
    }

    public synchronized List<Record> month(YearMonth ym) {
        return query("date BETWEEN ? AND ?",
                new String[]{ym.atDay(1).toString(), ym.atEndOfMonth().toString()});
    }

    /** أحدث سجل فيه حضور بلا انصراف منذ تاريخ معيّن */
    public synchronized Record latestOpen(LocalDate since) {
        try (Cursor c = getReadableDatabase().query(TABLE, COLS,
                "in_min>=0 AND out_min<0 AND date>=?", new String[]{since.toString()},
                null, null, "date DESC", "1")) {
            return c.moveToFirst() ? read(c) : null;
        }
    }

    private List<Record> query(String where, String[] args) {
        List<Record> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(TABLE, COLS, where, args, null, null, "date ASC")) {
            while (c.moveToNext()) list.add(read(c));
        }
        return list;
    }

    private static Record read(Cursor c) {
        Record r = new Record(LocalDate.parse(c.getString(0)));
        r.in = c.getInt(1);
        r.out = c.getInt(2);
        r.inSrc = c.getString(3);
        r.outSrc = c.getString(4);
        r.note = c.getString(5);
        return r;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
