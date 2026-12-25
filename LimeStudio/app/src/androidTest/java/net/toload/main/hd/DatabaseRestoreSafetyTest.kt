package net.toload.main.hd

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import net.toload.main.hd.global.LIME
import net.toload.main.hd.limedb.LimeDB
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DatabaseRestoreSafetyTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val server = DBServer.getInstance(context)
    private val db = LimeDB(context)

    @Test
    fun invalidAndAmbiguousBackupsLeaveExistingWordsIntact() {
        val archive = File.createTempFile("restore-check", ".zip", context.cacheDir)
        val code = "restore" + System.nanoTime()
        try {
            db.addOrUpdateMappingRecord("custom", code, "測試", 17)
            fun verifyWord() = assertEquals(1, db.countRecords("custom", "code=? AND score=17", arrayOf(code)))
            verifyWord()
            for (entries in listOf(listOf("other.db"), listOf("lime.db"), listOf("a/lime.db", "b/lime.db"))) {
                ZipOutputStream(archive.outputStream()).use { zip ->
                    for (name in entries) {
                        zip.putNextEntry(ZipEntry(name))
                        if (entries.size == 2) {
                            context.resources.openRawResource(R.raw.lime).use { it.copyTo(zip) }
                        } else {
                            zip.write(ByteArray(16384))
                        }
                        zip.closeEntry()
                    }
                }
                try {
                    server.restoreDatabase(archive.path)
                    fail("不可接受無效或含多份字庫的備份")
                } catch (_: IOException) {
                    assertFalse(server.isDatabseOnHold())
                    assertFalse(File(context.getDatabasePath(LIME.DATABASE_NAME).path + ".restore_tmp").exists())
                    verifyWord()
                }
            }
        } finally {
            db.deleteRecord("custom", "code=?", arrayOf(code))
            archive.delete()
        }
    }

    @Test
    fun replacingLongerBackupAndRestoringPreservesScore() {
        val archive = File.createTempFile("backup-check", ".zip", context.cacheDir)
        val code = "roundtrip" + System.nanoTime()
        try {
            db.addOrUpdateMappingRecord("custom", code, "往返", 23)
            val uri = Uri.fromFile(archive)
            server.backupDatabase(uri)
            val size = archive.length()
            assertTrue(size > 0)
            archive.appendBytes(ByteArray(100000))
            server.backupDatabase(uri)
            assertTrue(archive.length() < size + 100000)
            assertEquals(1, db.deleteRecord("custom", "code=?", arrayOf(code)))
            server.restoreDatabase(uri)
            assertFalse(server.isDatabseOnHold())
            assertEquals(1, db.countRecords("custom", "code=? AND score=23", arrayOf(code)))
        } finally {
            db.deleteRecord("custom", "code=?", arrayOf(code))
            archive.delete()
        }
    }
}
