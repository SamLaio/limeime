package net.toload.main.hd.limedb

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.toload.main.hd.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class LimeDatabase105Test {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun SQLiteDatabase.value(sql: String): Long =
        compileStatement(sql).use { it.simpleQueryForLong() }

    private fun withSeed(block: (SQLiteDatabase) -> Unit) {
        val copy = File.createTempFile("lime-105-test", ".db", context.cacheDir)
        try {
            context.resources.openRawResource(R.raw.lime).use { input ->
                copy.outputStream().use { input.copyTo(it) }
            }
            SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READWRITE).use(block)
        } finally {
            SQLiteDatabase.deleteDatabase(copy)
        }
    }

    @Test
    fun seedAndUpgradeSupplyTricodeWithoutReplacingPreferences() = withSeed { db ->
        assertEquals(105, db.version)
        assertEquals(93301L, db.value("SELECT count(*) FROM related"))
        assertFalse(RelatedUpdate.update(db, context))
        db.execSQL("DROP TABLE tricode")
        db.execSQL("DELETE FROM keyboard WHERE code='limenumsym2'")
        LimeDB.ensureMappingSchema(db)
        assertEquals(1L, db.value("SELECT count(*) FROM keyboard WHERE code='limenumsym2' " +
            "AND imkb='lime_num_sym2' AND imshiftkb='lime_num_sym2_shift' AND engkb='lime_english_number'"))
        assertEquals(1L, db.value("SELECT count(*) FROM sqlite_master WHERE name='tricode_idx_code'"))
        db.execSQL("INSERT INTO tricode(code,word,score) VALUES ('lh','世',7)")
        db.execSQL("UPDATE keyboard SET disable=1 WHERE code='limenumsym2'")
        LimeDB.ensureMappingSchema(db)
        assertEquals(7L, db.value("SELECT score FROM tricode WHERE code='lh'"))
        assertEquals(1L, db.value("SELECT disable FROM keyboard WHERE code='limenumsym2'"))
    }

    @Test
    fun onlyEmptyStandardKeyMetadataIsFilled() = withSeed { db ->
        db.execSQL("INSERT INTO cj(code,word) VALUES ('a','日')")
        db.execSQL("INSERT INTO im(code,title,desc) VALUES ('cj','imkeys','自訂'),('cj','imkeynames','')")
        repeat(2) { LimeDB.ensureKeyMetadata(db, "cj") }
        LimeDB.ensureKeyMetadata(db, "dayi")
        assertEquals(1L, db.value("SELECT count(*) FROM im WHERE code='cj' AND title='imkeys' AND desc='自訂'"))
        assertEquals(1L, db.value("SELECT count(*) FROM im WHERE code='cj' AND title='imkeynames' AND desc<>''"))
        assertEquals(0L, db.value("SELECT count(*) FROM im WHERE code='dayi'"))
    }

    @Test
    fun clearedTableStaysEmpty() {
        SQLiteDatabase.create(null).use { db ->
            db.execSQL("CREATE TABLE related(_id INTEGER PRIMARY KEY,pword,cword,score,basescore)")
            assertFalse(RelatedUpdate.update(db, context))
            assertEquals(0L, db.value("SELECT count(*) FROM related"))
            assertEquals(2L, db.value("SELECT version FROM supplied_version WHERE name='related'"))
        }
    }

    @Test
    fun interruptedUpdateKeepsOriginalAndRetryMergesLearningAndEdits() {
        SQLiteDatabase.create(null).use { db ->
            db.execSQL("CREATE TABLE related(_id INTEGER PRIMARY KEY,pword,cword,score,basescore)")
            db.execSQL("INSERT INTO related(pword,cword,score,basescore) VALUES " +
                "('一','些',8,440),('一','樣',0,0),('一','定',0,7888),('我','執',0,13)," +
                "('我','有話要說',0,11),('龘','自訂',57,9876),('數',NULL,6,0)")
            try {
                RelatedUpdate.update(db, context) { throw IOException("模擬中斷") }
                throw AssertionError("應中斷更新")
            } catch (_: IOException) {
                assertEquals(7L, db.value("SELECT count(*) FROM related"))
                assertEquals(0L, db.value("SELECT count(*) FROM sqlite_master " +
                    "WHERE name IN ('supplied_version','lime_related_next')"))
            }
            assertTrue(RelatedUpdate.update(db, context) {
                db.execSQL("UPDATE related SET score=9 WHERE pword='我' AND cword='執'")
            })
            assertEquals(8L, db.value("SELECT score FROM related WHERE pword='一' AND cword='些'"))
            assertEquals(95726L, db.value("SELECT basescore FROM related WHERE pword='一' AND cword='些'"))
            assertEquals(0L, db.value("SELECT basescore FROM related WHERE pword='一' AND cword='樣'"))
            assertTrue(db.value("SELECT basescore FROM related WHERE pword='一' AND cword='定'") > 95726)
            assertEquals(9L, db.value("SELECT score FROM related WHERE pword='我' AND cword='執'"))
            assertEquals(0L, db.value("SELECT count(*) FROM related WHERE pword='我' AND cword='有話要說'"))
            assertEquals(57L, db.value("SELECT score FROM related WHERE pword='龘' AND cword='自訂'"))
            assertEquals(6L, db.value("SELECT score FROM related WHERE pword='數' AND cword IS NULL"))
            assertFalse(RelatedUpdate.update(db, context))
        }
    }

    @Test
    fun oldHanCopyGetsRefreshedEvenAtVersion59() {
        val copy = File.createTempFile("han-old", ".db", context.cacheDir)
        try {
            SQLiteDatabase.openOrCreateDatabase(copy, null).use { it.version = 59 }
            LimeHanConverter.refresh(context, copy)
            SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                assertEquals(59, db.version)
                assertEquals(1L, db.value("SELECT count(*) FROM TCSC WHERE code='㑳' AND word='㑇'"))
                assertEquals(1L, db.value("SELECT count(*) FROM SCTC WHERE code='㑇' AND word='㑳'"))
            }
        } finally {
            SQLiteDatabase.deleteDatabase(copy)
        }
    }
}
