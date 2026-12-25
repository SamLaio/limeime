package net.toload.main.hd.limedb

import android.database.sqlite.SQLiteDatabase
import android.util.Log
import net.toload.main.hd.global.LIME
import java.io.File

/** 呼叫端已核對目的表名稱。匯入及還原學習資料須共用主資料庫的同一筆交易。 */
internal object ImportTables {
    private fun SQLiteDatabase.hasTable(table: String) =
        rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table))
            .use { it.moveToFirst() }

    // Android 若判定附加的資料庫損壞，預設處理器可能連主資料庫一起刪除。
    fun checkSource(file: File, tables: List<String>, related: Boolean): Boolean {
        require(file.isFile)
        val flags = SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        SQLiteDatabase.openDatabase(file.path, null, flags) {
            Log.e("ImportTables", "來源資料庫損壞")
        }.use { source ->
            source.rawQuery("PRAGMA quick_check", null).use {
                require(it.moveToFirst() && it.getString(0) == "ok")
            }
            val custom = source.hasTable(LIME.DB_TABLE_CUSTOM)
            for (table in tables) {
                val name = if (custom) LIME.DB_TABLE_CUSTOM else table
                require(source.hasTable(name))
                source.rawQuery("SELECT 1 FROM $name WHERE code <> '' AND word <> '' LIMIT 1", null)
                    .use { require(it.moveToFirst()) }
            }
            if (related) {
                require(source.hasTable(LIME.DB_TABLE_RELATED))
                source.rawQuery("SELECT 1 FROM related WHERE pword <> '' AND cword <> '' LIMIT 1", null)
                    .use { require(it.moveToFirst()) }
            }
            return custom
        }
    }

    fun save(db: SQLiteDatabase, table: String) {
        val copy = "${table}_user"
        val learned = "code <> '' AND word <> '' AND score > 0"
        db.rawQuery("SELECT 1 FROM $table WHERE $learned LIMIT 1", null)
            .use { if (!it.moveToFirst()) return }
        if (db.hasTable(copy)) {
            // 之前刪除字庫時可能已有尚未還原的備份。
            db.execSQL("CREATE TABLE ${copy}_new AS SELECT _id, code, code3r, word, related, " +
                "max(score) AS score, basescore FROM (" +
                "SELECT _id, code, code3r, word, related, score, basescore FROM $copy UNION ALL " +
                "SELECT _id, code, code3r, word, related, score, basescore FROM $table WHERE $learned" +
                ") GROUP BY code, word")
            db.execSQL("DROP TABLE $copy")
            db.execSQL("ALTER TABLE ${copy}_new RENAME TO $copy")
        } else {
            db.execSQL("CREATE TABLE $copy AS SELECT * FROM $table WHERE $learned ORDER BY score DESC")
        }
    }

    fun restore(db: SQLiteDatabase, table: String): Int {
        val copy = "${table}_user"
        if (!db.hasTable(copy)) return 0
        val phonetic = table == LIME.DB_TABLE_PHONETIC
        val insert = if (phonetic) "INSERT INTO phonetic (score, code, word, code3r) VALUES (?, ?, ?, ?)"
                     else "INSERT INTO $table (score, code, word) VALUES (?, ?, ?)"
        var count = 0
        db.rawQuery("SELECT code, word, max(score) FROM $copy WHERE code <> '' AND word <> '' GROUP BY code, word", null).use { words ->
            db.compileStatement("UPDATE $table SET score=max(ifnull(score,0),?) WHERE code=? AND word=?").use { update ->
                db.compileStatement(insert).use { add ->
                    while (words.moveToNext()) {
                        val code = words.getString(0)
                        val word = words.getString(1)
                        val score = words.getLong(2)
                        update.bindLong(1, score)
                        update.bindString(2, code)
                        update.bindString(3, word)
                        if (update.executeUpdateDelete() == 0) {
                            add.bindLong(1, score)
                            add.bindString(2, code)
                            add.bindString(3, word)
                            if (phonetic) add.bindString(4, code.replace(Regex("[ 3467]"), ""))
                            add.executeInsert()
                        }
                        count++
                    }
                }
            }
        }
        db.execSQL("DROP TABLE $copy")
        return count
    }

    fun saveRelated(db: SQLiteDatabase) {
        db.execSQL("CREATE TEMP TABLE previous_related AS " +
            "SELECT pword, cword, max(score) AS score, max(basescore) AS basescore " +
            "FROM related WHERE pword <> '' AND cword <> '' GROUP BY pword, cword")
        db.execSQL("CREATE INDEX temp.previous_pair ON previous_related(pword, cword)")
        db.delete("related", null, null)
    }

    fun restoreRelated(db: SQLiteDatabase) {
        // 新表的列號可能已改變，必須以相同的前後詞合併分數。
        db.execSQL("UPDATE related SET score=max(score, ifnull((SELECT score FROM previous_related p " +
            "WHERE p.pword=related.pword AND p.cword=related.cword),0))")
        db.execSQL("DELETE FROM previous_related WHERE EXISTS (SELECT 1 FROM related r " +
            "WHERE r.pword=previous_related.pword AND r.cword=previous_related.cword)")
        db.execSQL("INSERT INTO related(pword,cword,score,basescore) " +
            "SELECT pword,cword,score,basescore FROM previous_related")
        db.execSQL("DROP TABLE temp.previous_related")
    }
}
