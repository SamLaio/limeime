package net.toload.main.hd.limedb

import android.database.sqlite.SQLiteDatabase
import android.system.Os
import android.util.Log
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

internal object LimeDatabaseFile {
    // 先在獨立副本驗證與升級，避免 Android 將損壞的備份當作現用資料庫處理。
    fun prepareRestore(copy: File, helper: LimeDB) {
        if (copy.length() < 10000) throw IOException("備份資料庫不完整")
        SQLiteDatabase.openDatabase(
            copy.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        ) { Log.e("LimeDatabaseFile", "備份資料庫損毀") }.use { db ->
            db.rawQuery("PRAGMA integrity_check(1)", null).use {
                if (!it.moveToFirst() || it.getString(0) != "ok") throw IOException("資料庫完整性檢查失敗")
            }
            if (db.version > LimeDB.DATABASE_VERSION) throw IOException("備份來自較新的資料庫版本")
            val tables = mutableSetOf<String>()
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use {
                while (it.moveToNext()) tables.add(it.getString(0))
            }
            if (!tables.containsAll(listOf("im", "keyboard", "related")) ||
                !columns(db, "im").containsAll(listOf("code", "title", "desc")) ||
                "code" !in columns(db, "keyboard") ||
                !columns(db, "related").containsAll(listOf("pword", "cword")) ||
                tables.none { table ->
                    table.matches(Regex("[a-zA-Z0-9_]+")) && helper.isValidTableName(table) &&
                        columns(db, table).containsAll(listOf("code", "word"))
                }) throw IOException("缺少輸入法資料表")

            db.beginTransaction()
            try {
                val related = columns(db, "related")
                if ("basescore" !in related) db.execSQL("ALTER TABLE related ADD basescore INTEGER DEFAULT 0")
                if ("score" !in related) db.execSQL("ALTER TABLE related ADD score INTEGER DEFAULT 0")
                if ("basescore" !in related && "base_score" in related) {
                    db.execSQL("UPDATE related SET basescore=coalesce(base_score,0)")
                } else if ("basescore" !in related && "user_score" in related && "score" in related) {
                    db.execSQL("UPDATE related SET basescore=coalesce(score,0)")
                }
                if ("user_score" in related && ("score" !in related || "basescore" !in related)) {
                    db.execSQL("UPDATE related SET score=coalesce(user_score,0)")
                }
                if (db.version < LimeDB.DATABASE_VERSION) {
                    helper.onUpgrade(db, db.version, LimeDB.DATABASE_VERSION)
                    db.version = LimeDB.DATABASE_VERSION
                }
                LimeDB.prepareEmojiRestore(db)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    private fun columns(db: SQLiteDatabase, table: String): Set<String> =
        db.rawQuery("PRAGMA table_info(\"$table\")", null).use { rows ->
            buildSet { while (rows.moveToNext()) add(rows.getString(1)) }
        }

    fun replace(copy: File, live: File) {
        RandomAccessFile(copy, "rw").use { it.fd.sync() }
        for (file in listOf(copy, live)) {
            if (File(file.path + "-wal").length() > 0 || File(file.path + "-journal").length() > 0) {
                throw IOException("資料庫仍有未寫入的異動")
            }
            for (suffix in listOf("-journal", "-wal", "-shm")) {
                val side = File(file.path + suffix)
                if (side.exists() && !side.delete()) throw IOException("無法移除舊資料庫的暫存檔")
            }
        }
        Os.rename(copy.path, live.path)
    }
}
