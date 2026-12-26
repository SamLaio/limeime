package net.toload.main.hd.limedb

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.os.Process
import android.os.SystemClock
import android.util.Log
import net.toload.main.hd.R
import net.toload.main.hd.SearchServer
import net.toload.main.hd.limedb.RelatedScores.Row
import java.io.File
import java.util.concurrent.CancellationException
import java.util.zip.GZIPInputStream
import kotlin.concurrent.thread

/** 先分批寫入暫存表，最後一次交易才替換關聯詞。中斷時舊表和內容版本都不變。 */
internal object RelatedUpdate {
    const val VERSION = 2
    private var worker: Thread? = null
    @Volatile private var stopped = false

    @Synchronized
    fun startIfNeeded(db: SQLiteDatabase, context: Context) {
        if (worker?.isAlive == true || version(db) >= VERSION) return
        stopped = false
        worker = thread(name = "RelatedUpdate") {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                if (update(db, context)) SearchServer.resetCache(true)
            } catch (_: CancellationException) {
                Log.i("RelatedUpdate", "資料庫即將關閉，下次開啟時重試")
            } catch (e: Exception) {
                Log.w("RelatedUpdate", "關聯詞更新未完成，下次開啟時重試", e)
            }
        }
    }

    /** 備份或還原前須等最後一個寫入步驟結束，以免新資料庫誤用舊日誌。 */
    @Synchronized
    fun stop() {
        val current = worker ?: return
        stopped = true
        var interrupted = false
        while (current.isAlive) {
            try {
                current.join()
            } catch (_: InterruptedException) {
                interrupted = true
            }
        }
        worker = null
        stopped = false
        if (interrupted) Thread.currentThread().interrupt()
    }

    private fun version(db: SQLiteDatabase): Int {
        db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='supplied_version'", null)
            .use { if (!it.moveToFirst()) return 1 }
        return db.rawQuery("SELECT version FROM supplied_version WHERE name='related'", null)
            .use { if (it.moveToFirst()) it.getInt(0) else 1 }
    }

    private fun markCurrent(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS supplied_version (name TEXT PRIMARY KEY, version INTEGER NOT NULL)")
        db.execSQL("INSERT OR REPLACE INTO supplied_version(name,version) VALUES ('related',?)", arrayOf(VERSION))
    }

    internal fun update(db: SQLiteDatabase, context: Context, beforeReplace: () -> Unit = {}): Boolean {
        if (version(db) >= VERSION) return false
        val copy = File.createTempFile("lime-related", ".db", context.cacheDir)
        try {
            context.resources.openRawResource(R.raw.lime).use { input ->
                copy.outputStream().use { input.copyTo(it) }
            }
            val flags = SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            SQLiteDatabase.openDatabase(copy.path, null, flags).use { source ->
                check(version(source) == VERSION)
                repeat(3) {
                    try {
                        clear(db)
                        watch(db)
                        if (!db.rawQuery("SELECT 1 FROM related LIMIT 1", null).use { it.moveToFirst() }) {
                            // 使用者曾清空關聯詞，保留空表。
                            markCurrent(db)
                            return false
                        }
                        fill(db, source, context)
                        beforeReplace()
                        if (stopped) throw CancellationException()
                        if (replace(db)) return true
                    } finally {
                        if (db.isOpen) clear(db)
                    }
                }
            }
        } finally {
            SQLiteDatabase.deleteDatabase(copy)
        }
        return false
    }

    private fun clear(db: SQLiteDatabase) {
        for (event in listOf("added", "removed", "edited", "picked")) {
            db.execSQL("DROP TRIGGER IF EXISTS temp.lime_related_$event")
        }
        db.execSQL("DROP TABLE IF EXISTS temp.lime_related_changes")
        db.execSQL("DROP TABLE IF EXISTS main.lime_related_next")
    }

    // 編輯或增刪會改變游標順序，遇到時重新讀取。單純選詞只需在最後補上新分數。
    private fun watch(db: SQLiteDatabase) {
        db.execSQL("CREATE TEMP TABLE lime_related_changes(id INTEGER PRIMARY KEY)")
        for ((name, event) in mapOf("added" to "INSERT", "removed" to "DELETE",
            "edited" to "UPDATE OF _id, pword, cword, basescore", "picked" to "UPDATE OF score")) {
            val id = if (name == "picked") "new.rowid" else "0"
            db.execSQL("CREATE TEMP TRIGGER lime_related_$name AFTER $event ON main.related " +
                "BEGIN INSERT OR IGNORE INTO lime_related_changes VALUES ($id); END")
        }
    }

    private fun Cursor.rows(): Sequence<Row> = sequence {
        while (moveToNext()) yield(Row(getString(0), getString(1), getLong(2), getInt(3)))
    }

    private fun fill(db: SQLiteDatabase, source: SQLiteDatabase, context: Context) {
        db.execSQL("CREATE TABLE lime_related_next (_id INTEGER PRIMARY KEY AUTOINCREMENT, pword, cword," +
            " score INTEGER DEFAULT 0 NOT NULL, basescore INTEGER DEFAULT 0)")
        db.execSQL("CREATE INDEX related_idx_pword_$VERSION ON lime_related_next(pword)")
        db.execSQL("CREATE INDEX related_idx_cword_$VERSION ON lime_related_next(cword)")
        // 新列號避開舊表，避免使用者在切換前開啟的編輯頁面誤改另一個詞。
        var id = db.rawQuery("SELECT max(rowid) FROM related", null).use { it.moveToFirst(); it.getLong(0) }
        val sql = "SELECT pword,cword,score,basescore FROM related WHERE pword <> '' AND cword <> '' " +
            "ORDER BY pword COLLATE BINARY, rowid"
        db.rawQuery(sql, null).use { old ->
            source.rawQuery(sql, null).use { supplied ->
                GZIPInputStream(context.resources.openRawResource(R.raw.related_released)).bufferedReader().use { reader ->
                    val history = reader.lineSequence().map {
                        val fields = it.split('\t')
                        Row(fields[0], fields[1], 0, fields[2].toInt())
                    }
                    val rows = RelatedScores.merge(old.rows(), supplied.rows(), history)
                    db.compileStatement("INSERT INTO lime_related_next VALUES (?,?,?,?,?)").use { insert ->
                        for (batch in rows.chunked(500)) {
                            if (stopped) throw CancellationException()
                            db.beginTransactionNonExclusive()
                            try {
                                for (row in batch) {
                                    insert.bindLong(1, ++id)
                                    insert.bindString(2, row.first)
                                    insert.bindString(3, row.second)
                                    insert.bindLong(4, row.learned)
                                    insert.bindLong(5, row.base.toLong())
                                    insert.executeInsert()
                                }
                                db.setTransactionSuccessful()
                            } finally {
                                db.endTransaction()
                            }
                            SystemClock.sleep(2)
                        }
                    }
                }
            }
        }
    }

    private fun replace(db: SQLiteDatabase): Boolean {
        db.beginTransactionNonExclusive()
        try {
            db.rawQuery("SELECT 1 FROM lime_related_changes WHERE id=0", null)
                .use { if (it.moveToFirst()) return false }
            // 舊版也用空後詞記錄單字的學習次數，只有未學習的殘缺預設列應淘汰。
            db.execSQL("INSERT INTO lime_related_next(pword,cword,score,basescore) " +
                "SELECT pword,cword,score,basescore FROM related WHERE score>0 AND " +
                "(ifnull(pword,'')='' OR ifnull(cword,'')='')")
            db.rawQuery("SELECT pword,cword,score,basescore FROM related " +
                "WHERE pword <> '' AND cword <> '' AND rowid IN " +
                "(SELECT id FROM lime_related_changes) ORDER BY rowid", null).use { changes ->
                while (changes.moveToNext()) {
                    val pair = arrayOf(changes.getString(0), changes.getString(1), changes.getLong(2))
                    db.execSQL("UPDATE lime_related_next SET score=?3 WHERE pword IS ?1 AND cword IS ?2", pair)
                    db.execSQL("INSERT INTO lime_related_next(pword,cword,score,basescore) SELECT ?1,?2,?3,?4 " +
                        "WHERE NOT EXISTS (SELECT 1 FROM lime_related_next WHERE pword IS ?1 AND cword IS ?2)",
                        pair + changes.getLong(3))
                }
            }
            db.execSQL("DROP TABLE related")
            db.execSQL("ALTER TABLE lime_related_next RENAME TO related")
            markCurrent(db)
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }
}
