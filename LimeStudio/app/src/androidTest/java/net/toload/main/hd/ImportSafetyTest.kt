package net.toload.main.hd

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.toload.main.hd.data.Mapping
import net.toload.main.hd.global.LIMEProgressListener
import net.toload.main.hd.limedb.ImportTables
import net.toload.main.hd.limedb.LimeDB
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class ImportSafetyTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val helper = LimeDB(context)
    private val db = checkNotNull(helper.writableDatabase)

    private fun importText(file: File, cancel: Boolean = false): Boolean {
        val done = CountDownLatch(1)
        var success: Boolean? = null
        var worker: Thread? = null
        helper.importTxtTable("imtable10", object : LIMEProgressListener() {
            override fun progressInterval() = 0L
            override fun onProgress(var1: Long, var2: Long, status: String?) {
                if (cancel) Thread.currentThread().interrupt()
            }

            override fun onError(code: Int, source: String?) {
                worker = Thread.currentThread()
                success = false
                done.countDown()
            }

            override fun onPostExecute(result: Boolean, status: String?, code: Int) {
                worker = Thread.currentThread()
                success = result
                done.countDown()
            }
        }, true, file)
        assertTrue(done.await(30, TimeUnit.SECONDS))
        val finished = checkNotNull(worker)
        assertNotSame(Thread.currentThread(), finished)
        finished.join(1000)
        assertFalse(finished.isAlive)
        return checkNotNull(success)
    }

    @Test
    fun importFailureKeepsTableSettingsAndLearnedWords() {
        // 避免在非空白的測試裝置上蓋掉既有資料。
        check(helper.countRecords("imtable10", null, null) == 0)
        check(helper.countRecords("im", "code=?", arrayOf("imtable10")) == 0)
        check(!helper.checkBackupTable("imtable10"))
        val source = File.createTempFile("import-test", ".lime", context.cacheDir)
        try {
            helper.addOrUpdateMappingRecord("imtable10", "ab", "舊詞", 37)
            helper.setImConfig("imtable10", "name", "舊字庫")
            source.writeBytes("a|新|1|2\n".toByteArray() + byteArrayOf(0xFF.toByte()))
            assertFalse(importText(source))
            source.writeText("a|新|1|2\n")
            assertFalse(importText(source, cancel = true))
            source.writeText("# 空白的字庫\n")
            assertFalse(importText(source))
            assertTrue(runCatching {
                helper.importDb(source, arrayListOf("imtable10"), false, true, true)
            }.isFailure)
            assertEquals("舊字庫", helper.getImConfig("imtable10", "name"))
            assertEquals(1, helper.countRecords("imtable10", "word='舊詞' AND score=37", null))
            assertFalse(helper.checkBackupTable("imtable10"))
            source.writeText("a|新|1|2\n")
            assertTrue(importText(source))
            assertEquals(2, helper.countRecords("imtable10", null, null))
            helper.removeTable("imtable10", true)
            assertTrue(helper.checkBackupTable("imtable10"))
            SQLiteDatabase.openOrCreateDatabase(source.apply { writeBytes(byteArrayOf()) }, null).use {
                it.execSQL("CREATE TABLE custom(code,word,score)")
                it.execSQL("INSERT INTO custom VALUES ('ab','舊詞',3)")
            }
            helper.importDb(source, arrayListOf("imtable10"), false, true, true)
            assertEquals(1, helper.countRecords("imtable10", "word='舊詞' AND score=37", null))
            assertFalse(helper.checkBackupTable("imtable10"))
        } finally {
            helper.removeTable("imtable10", false)
            db.execSQL("DROP TABLE IF EXISTS imtable10_user")
            source.delete()
        }
    }

    @Test
    fun failedDeletePreservesWords() {
        db.beginTransaction()
        try {
            db.execSQL("INSERT INTO imtable10(code,word,score) VALUES ('a','備份測試',9)")
            db.execSQL("CREATE TEMP TRIGGER stop_delete BEFORE DELETE ON imtable10 " +
                "BEGIN SELECT RAISE(ABORT,'模擬刪除失敗'); END")
            assertTrue(runCatching { helper.removeTable("imtable10", true) }.isFailure)
            assertEquals(1, helper.countRecords("imtable10", "word='備份測試' AND score=9", null))
        } finally {
            db.endTransaction()
        }
    }

    @Test
    fun scoreUsesWordPairAndEditedPhoneticCodesStaySearchable() {
        db.beginTransaction()
        try {
            db.execSQL("INSERT INTO related(pword,cword,score) VALUES ('甲甲甲','測試詞',7),('甲','測試詞',2)")
            helper.addScore(Mapping().apply {
                setRelatedPhraseRecord()
                setPword("甲甲甲")
                setWord("測試詞")
                setId("-10")
            })
            assertEquals(1, helper.countRecords("related", "pword='甲甲甲' AND cword='測試詞' AND score=8", null))
            assertEquals(1, helper.getRelatedPhrase("甲甲甲", true).count { it?.getWord() == "測試詞" })
            helper.addOrUpdateMappingRecord("phonetic", "su3", "無調碼測試", 1)
            helper.updateRecord("phonetic", ContentValues().apply { put("code", "a3b4c6d7 ") },
                "word=?", arrayOf("無調碼測試"))
            assertEquals(1, helper.countRecords("phonetic", "word='無調碼測試' AND code3r='abcd'", null))
        } finally {
            db.endTransaction()
        }
    }

    @Test
    fun relatedImportMergesSavedScoresAndCustomPairs() {
        SQLiteDatabase.create(null).use { temp ->
            temp.execSQL("CREATE TABLE related(pword,cword,score,basescore)")
            temp.execSQL("INSERT INTO related VALUES ('a','b',12,1),('c','d',0,9)")
            temp.beginTransaction()
            try {
                ImportTables.saveRelated(temp)
                temp.execSQL("INSERT INTO related VALUES ('a','b',5,4)")
                ImportTables.restoreRelated(temp)
                temp.rawQuery("SELECT pword,score,basescore FROM related ORDER BY pword", null).use {
                    assertEquals(2, it.count)
                    assertTrue(it.moveToFirst())
                    assertEquals(12, it.getInt(1))
                    assertTrue(it.moveToNext())
                    assertEquals(9, it.getInt(2))
                }
            } finally {
                temp.endTransaction()
            }
        }
    }
}
