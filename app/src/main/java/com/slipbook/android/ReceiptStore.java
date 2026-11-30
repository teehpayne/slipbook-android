package com.slipbook.android;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

final class ReceiptStore extends SQLiteOpenHelper {
    record Receipt(long id, String merchant, long cents, String category, String date,
                   String notes, String scanText) {}

    ReceiptStore(Context context) {
        this(context, "slipbook.db");
    }

    ReceiptStore(Context context, String filename) {
        super(context, filename, null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE receipts (_id INTEGER PRIMARY KEY, merchant TEXT NOT NULL, "
                + "cents INTEGER NOT NULL CHECK(cents > 0), category TEXT NOT NULL, "
                + "date TEXT NOT NULL, notes TEXT NOT NULL, scan_text TEXT NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("No migration from version " + oldVersion);
    }

    List<Receipt> list(String category) {
        List<Receipt> receipts = new ArrayList<>();
        String selection = category == null ? null : "category = ?";
        String[] arguments = category == null ? null : new String[]{category};
        try (Cursor cursor = getReadableDatabase().query("receipts", new String[]{
                "_id", "merchant", "cents", "category", "date", "notes", "scan_text"
        }, selection, arguments, null, null, "date DESC, _id DESC")) {
            while (cursor.moveToNext()) {
                receipts.add(new Receipt(cursor.getLong(0), cursor.getString(1), cursor.getLong(2),
                        cursor.getString(3), cursor.getString(4), cursor.getString(5), cursor.getString(6)));
            }
        }
        return receipts;
    }

    long save(Receipt receipt) {
        ContentValues values = new ContentValues();
        values.put("merchant", receipt.merchant());
        values.put("cents", receipt.cents());
        values.put("category", receipt.category());
        values.put("date", receipt.date());
        values.put("notes", receipt.notes());
        values.put("scan_text", receipt.scanText());
        SQLiteDatabase db = getWritableDatabase();
        if (receipt.id() == 0) return db.insertOrThrow("receipts", null, values);
        if (db.update("receipts", values, "_id = ?", new String[]{Long.toString(receipt.id())}) != 1) {
            throw new IllegalStateException("Receipt no longer exists");
        }
        return receipt.id();
    }

    void delete(long id) {
        getWritableDatabase().delete("receipts", "_id = ?", new String[]{Long.toString(id)});
    }
}
