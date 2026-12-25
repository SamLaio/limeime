/*
 *
 *  *
 *  **    Copyright 2025, The LimeIME Open Source Project
 *  **
 *  **    Project Url: https://github.com/SamLaio/limeime/
 *  **                 http://android.toload.net/
 *  **
 *  **    This program is free software: you can redistribute it and/or modify
 *  **    it under the terms of the GNU General Public License as published by
 *  **    the Free Software Foundation, either version 3 of the License, or
 *  **    (at your option) any later version.
 *  *
 *  **    This program is distributed in the hope that it will be useful,
 *  **    but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  **    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  **    GNU General Public License for more details.
 *  *
 *  **    You should have received a copy of the GNU General Public License
 *  **    along with this program.  If not, see <http://www.gnu.org/licenses/>.
 *  *
 *
 */

package net.toload.main.hd

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.RemoteException
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InvalidClassException
import java.io.IOException
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.ObjectStreamClass
import java.util.ArrayList
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import net.toload.main.hd.limedb.LimeDatabaseFile
import net.toload.main.hd.data.ImConfig
import net.toload.main.hd.global.LIME
import net.toload.main.hd.global.LIMEPreferenceManager
import net.toload.main.hd.global.LIMEProgressListener
import net.toload.main.hd.global.LIMEUtilities
import net.toload.main.hd.global.PreferenceBackupAdapter
import net.toload.main.hd.limedb.LimeDB
import net.toload.main.hd.ui.LIMESettings
import org.json.JSONException

// Jeremy '12,5,1 renamed from DBServer and change from service to ordinary class.
class DBServer internal constructor(context: Context) {
    private val appContext: Context = context.applicationContext

    @JvmField
    protected var ctx: Context? = null

    @JvmField
    protected var datasource: LimeDB? = null

    @JvmField
    protected var mLIMEPref: LIMEPreferenceManager? = null

    init {
        if (ctx == null) {
            ctx = appContext
            mLIMEPref = LIMEPreferenceManager(appContext)
            if (datasource == null) {
                datasource = LimeDB(appContext)
            }
        }
    }

    @Throws(RemoteException::class)
    fun importTxtTable(filename: String?, tablename: String?, progressListener: LIMEProgressListener?) {
        importTxtTable(File(filename!!), tablename, progressListener)
    }

    @JvmOverloads
    fun importTxtTable(
        sourcefile: File?, tablename: String?, progressListener: LIMEProgressListener?, keepLearned: Boolean = false
    ) {
        checkNotNull(datasource).importTxtTable(tablename.orEmpty(), progressListener, keepLearned, sourcefile)
    }

    fun exportTxtTable(
        table: String?,
        targetFile: File?,
        imConfigList: List<ImConfig>?,
        progressListener: LIMEProgressListener?
    ): Boolean {
        val db = datasource
        if (db == null) {
            Log.e(TAG, "exportTxtTable(): datasource is null")
            return false
        }
        return db.exportTxtTable(table.orEmpty(), targetFile, imConfigList?.toMutableList(), progressListener)
    }

    fun exportTxtTable(table: String?, targetFile: File?, imConfigList: List<ImConfig>?): Boolean {
        return exportTxtTable(table, targetFile, imConfigList, null)
    }

    fun getImConfig(imCode: String?, field: String?): String {
        val db = datasource
        if (db == null) {
            Log.e(TAG, "getImConfig(): datasource is null")
            return ""
        }
        return db.getImConfig(imCode.orEmpty(), field)
    }

    fun setImConfig(imCode: String?, field: String?, value: String?) {
        val db = datasource
        if (db == null) {
            Log.e(TAG, "setImConfig(): datasource is null")
            return
        }
        db.setImConfig(imCode, field, value)
    }

    fun importDbRelated(sourcedb: File?) {
        checkNotNull(datasource).importDbRelated(sourcedb)
        SearchServer.resetCache(true)
    }

    fun importZippedDbRelated(compressedSourceDB: File?) {
        withDatabaseEntry(compressedSourceDB) { importDbRelated(it) }
    }

    fun importDb(sourceDbFile: File?, tableName: String?) {
        checkNotNull(datasource).importDb(sourceDbFile, arrayListOf(tableName), false, true)
        SearchServer.resetCache(true)
    }

    @JvmOverloads
    fun importZippedDb(sourceDbFile: File?, tableName: String?, keepLearned: Boolean = false) {
        withDatabaseEntry(sourceDbFile) {
            checkNotNull(datasource).importDb(it, arrayListOf(tableName), false, true, keepLearned)
            SearchServer.resetCache(true)
        }
    }

    // 字庫封裝可能含完整路徑，解壓時只寫入本次建立的檔案。
    private fun withDatabaseEntry(source: File?, read: (File) -> Unit) {
        val copy = File.createTempFile("lime-import-", ".db", appContext.cacheDir)
        try {
            net.lingala.zip4j.ZipFile(requireNotNull(source)).use { archive ->
                val entry = archive.fileHeaders.filterNot { it.isDirectory }.singleOrNull()
                    ?: throw IOException("壓縮檔必須只有一個字庫")
                archive.getInputStream(entry).use { copyZipEntryToFile(it, copy) }
            }
            read(copy)
        } finally {
            copy.delete()
        }
    }

    private fun getDataDirPath(): String {
        val dataDir = ContextCompat.getDataDir(appContext)
        return dataDir?.absolutePath ?: appContext.filesDir.parent.orEmpty()
    }

    @Throws(RemoteException::class)
    fun backupDatabase(uri: Uri?) {
        if (DEBUG) {
            Log.i(TAG, "backupDatabase()")
        }

        val dataDir = getDataDirPath()
        val db = checkNotNull(datasource)
        val prefs = File(dataDir, LIME.SHARED_PREFS_BACKUP_NAME)
        val manifest = File(dataDir, PreferenceBackupAdapter.MANIFEST_PATH)
        val tempZip = File(appContext.cacheDir, LIME.DATABASE_BACKUP_NAME)
        db.holdDBConnection()
        try {
            db.close()
            val live = appContext.getDatabasePath(LIME.DATABASE_NAME)
            if (!live.isFile || File(live.path + "-wal").length() > 0) throw IOException("字庫尚未完成寫入")
            backupDefaultSharedPreference(prefs)
            backupPreferenceCompatibilityManifest(manifest)
            val files = arrayListOf(live.relativeTo(File(dataDir)).path, LIME.SHARED_PREFS_BACKUP_NAME,
                PreferenceBackupAdapter.MANIFEST_PATH)
            val journal = appContext.getDatabasePath(LIME.DATABASE_JOURNAL)
            if (journal.length() > 0) files.add(journal.relativeTo(File(dataDir)).path)
            LIMEUtilities.zip(tempZip.absolutePath, files, dataDir, true)
            net.lingala.zip4j.ZipFile(tempZip).use { backup ->
                if (backup.fileHeaders.map { it.fileName }.toSet() != files.toSet()) {
                    throw IOException("備份檔案不完整")
                }
            }
            val target = appContext.contentResolver.openOutputStream(requireNotNull(uri), "wt")
                ?: throw IOException("無法開啟備份檔")
            target.use { output -> tempZip.inputStream().use { it.copyTo(output) } }
        } catch (e: Exception) {
            Log.e(TAG, "備份失敗", e)
            showNotificationMessage(appContext.getString(R.string.l3_initial_backup_error))
            throw RemoteException(appContext.getString(R.string.l3_initial_backup_error))
        } finally {
            prefs.delete()
            manifest.delete()
            tempZip.delete()
            try {
                db.openDBConnection(true)
            } finally {
                db.unHoldDBConnection()
            }
        }
        showNotificationMessage(appContext.getString(R.string.l3_initial_backup_end))
    }

    @Throws(IOException::class)
    fun restoreDatabase(uri: Uri?) {
        val tempZip = File.createTempFile("lime-restore-", ".zip", appContext.cacheDir)
        try {
            val stream = appContext.contentResolver.openInputStream(requireNotNull(uri))
                ?: throw IOException("無法開啟備份檔")
            stream.use { input -> tempZip.outputStream().use { input.copyTo(it) } }
            restoreDatabase(tempZip.path)
        } finally {
            tempZip.delete()
        }
    }

    @Throws(IOException::class)
    fun restoreDatabase(srcFilePath: String?) {
        val archive = File(requireNotNull(srcFilePath))
        if (!archive.isFile) throw FileNotFoundException(appContext.getString(R.string.error_restore_not_found))
        val db = checkNotNull(datasource)
        val live = appContext.getDatabasePath(LIME.DATABASE_NAME)
        val copy = File(live.path + ".restore_tmp")
        val prefs = File(appContext.cacheDir, LIME.SHARED_PREFS_BACKUP_NAME)
        val manifest = File(appContext.cacheDir, PreferenceBackupAdapter.MANIFEST_PATH)
        val temporary = listOf(copy, File(copy.path + "-journal"), File(copy.path + "-wal"),
            File(copy.path + "-shm"), prefs, manifest)
        db.holdDBConnection()
        try {
            for (file in temporary) {
                if (file.exists() && !file.delete()) throw IOException("無法清除舊暫存檔")
            }
            restoreFullBackupEntries(archive, copy, prefs, manifest)
            LimeDatabaseFile.prepareRestore(copy, db)
            db.close()
            try {
                LimeDatabaseFile.replace(copy, live)
            } finally {
                if (!db.openDBConnection(true)) throw IOException("無法開啟資料庫")
                SearchServer.resetCache(true)
            }
            if (!restorePreferenceCompatibilityManifest(manifest) && prefs.exists()) {
                restoreDefaultSharedPreference(prefs)
            }
            db.ensureCurrentDatabase()
            db.checkAndUpdateRelatedTable()
        } catch (e: Exception) {
            throw IOException(appContext.getString(R.string.l3_initial_restore_error), e)
        } finally {
            temporary.forEach { it.delete() }
            db.unHoldDBConnection()
        }
        showNotificationMessage(appContext.getString(R.string.l3_initial_restore_end))
    }

    private fun restoreFullBackupEntries(archive: File, copy: File, prefs: File, manifest: File) {
        net.lingala.zip4j.ZipFile(archive).use { zip ->
            val entries = zip.fileHeaders.filterNot { it.isDirectory }
            val database = entries.singleOrNull {
                lastPathComponent(normalizeBackupEntryName(it.fileName)) == LIME.DATABASE_NAME
            } ?: throw IOException("備份必須只有一份 lime.db")
            val dbName = normalizeBackupEntryName(database.fileName)
            for (entry in entries) {
                val name = normalizeBackupEntryName(entry.fileName)
                val target = when {
                    entry == database -> copy
                    name == "$dbName-journal" -> File(copy.path + "-journal")
                    name == "$dbName-wal" -> throw IOException("備份仍有未合併的異動")
                    lastPathComponent(name) == LIME.SHARED_PREFS_BACKUP_NAME -> prefs
                    "/$name".endsWith("/" + PreferenceBackupAdapter.MANIFEST_PATH) -> manifest
                    else -> continue
                }
                if (target.exists()) throw IOException("備份中有重複項目")
                zip.getInputStream(entry).use { copyZipEntryToFile(it, target) }
            }
        }
    }

    private fun normalizeBackupEntryName(name: String?): String {
        var normalized = name?.replace('\\', '/') ?: return ""
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1)
        }
        return normalized
    }

    private fun lastPathComponent(path: String?): String {
        if (path.isNullOrEmpty()) return ""
        val slash = path.lastIndexOf('/')
        return if (slash >= 0) path.substring(slash + 1) else path
    }

    @Throws(IOException::class)
    private fun copyZipEntryToFile(input: InputStream, target: File) {
        val parent = target.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw IOException("Failed to create restore target directory: " + parent.absolutePath)
        }

        BufferedOutputStream(FileOutputStream(target)).use { output ->
            val buffer = ByteArray(LIME.BUFFER_SIZE_4KB)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                output.write(buffer, 0, read)
            }
        }
    }

    @Throws(IOException::class)
    private fun backupPreferenceCompatibilityManifest(manifestFile: File) {
        val parent = checkNotNull(manifestFile.parentFile)
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("無法建立偏好設定備份目錄")
        manifestFile.writeBytes(checkNotNull(PreferenceBackupAdapter.exportManifestBytes(appContext)))
    }

    private fun restorePreferenceCompatibilityManifest(manifestFile: File?): Boolean {
        if (manifestFile == null || !manifestFile.exists()) return false
        return try {
            FileInputStream(manifestFile).use { input ->
                PreferenceBackupAdapter.restoreManifest(appContext, input)
            }
        } catch (e: IOException) {
            Log.e(TAG, "Error restoring preference manifest", e)
            false
        } catch (e: JSONException) {
            Log.e(TAG, "Error restoring preference manifest", e)
            false
        }
    }

    fun backupDefaultSharedPreference(sharePrefs: File?) {
        if (sharePrefs == null) return
        ObjectOutputStream(FileOutputStream(sharePrefs)).use { output ->
            val pref = appContext.getSharedPreferences(appContext.packageName + "_preferences", Context.MODE_PRIVATE)
            output.writeObject(pref.all)
        }
    }

    fun restoreDefaultSharedPreference(sharePrefs: File?) {
        if (sharePrefs == null) return
        try {
            LegacyPreferenceObjectInputStream(FileInputStream(sharePrefs)).use { inputStream ->
                try {
                    val prefEdit = appContext
                        .getSharedPreferences(appContext.packageName + "_preferences", Context.MODE_PRIVATE)
                        .edit()
                    prefEdit.clear()
                    @Suppress("UNCHECKED_CAST")
                    val entries = inputStream.readObject() as Map<String, *>
                    for ((key, v) in entries) {
                        if (key == "PAYMENT_FLAG") {
                            continue
                        }

                        when (v) {
                            is Boolean -> prefEdit.putBoolean(key, v)
                            is Float -> prefEdit.putFloat(key, v)
                            is Int -> prefEdit.putInt(key, v)
                            is Long -> prefEdit.putLong(key, v)
                            is String -> prefEdit.putString(key, v)
                        }
                    }
                    prefEdit.apply()
                } catch (e: IOException) {
                    Log.e(TAG, "Error restoring shared preferences", e)
                } catch (e: ClassNotFoundException) {
                    Log.e(TAG, "Error restoring shared preferences", e)
                }
            }
        } catch (ex: IOException) {
            Log.e(TAG, "Error reading shared preferences backup file", ex)
        }
    }

    fun unzip(sourceFile: File?, targetFolder: String?, targetFile: String?, removeOriginal: Boolean) {
        if (DEBUG) {
            Log.i(TAG, "unzip(), souce = $sourceFile, target = $targetFolder/$targetFile")
        }

        try {
            val targetFolderObj = File(targetFolder!!)
            if (!targetFolderObj.exists() && !targetFolderObj.mkdirs()) {
                Log.w(TAG, "Failed to create target folder")
            }

            FileInputStream(sourceFile).use { fis ->
                val zis = getZipInputStream(targetFile, fis, targetFolderObj)
                zis.close()
            }

            if (removeOriginal && !sourceFile!!.delete()) {
                Log.w(TAG, "Failed to delete original source file")
            }
        } catch (e: Exception) {
            showNotificationMessage(appContext.getText(R.string.l3_initial_download_failed).toString())
            Log.e(TAG, "Error compressing file", e)
        }
    }

    @Throws(IOException::class)
    private fun getZipInputStream(targetFile: String?, fis: FileInputStream, targetFolderObj: File): ZipInputStream {
        val zis = ZipInputStream(BufferedInputStream(fis))
        while (zis.nextEntry != null) {
            val buffer = ByteArray(LIME.BUFFER_SIZE_2KB)
            val outputFile = File(targetFolderObj.absolutePath + File.separator + targetFile)
            if (outputFile.exists() && !outputFile.delete()) {
                Log.w(TAG, "Failed to delete existing output file")
            }

            FileOutputStream(outputFile).use { fos ->
                BufferedOutputStream(fos, buffer.size).use { bos ->
                    var size: Int
                    while (zis.read(buffer, 0, buffer.size).also { size = it } != -1) {
                        bos.write(buffer, 0, size)
                    }
                    bos.flush()
                }
            }
        }
        return zis
    }

    fun zip(sourceFile: File?, targetFolder: String?, targetFile: String?) {
        if (DEBUG) {
            Log.i(TAG, "zip(), source = $sourceFile, target = $targetFolder/$targetFile")
        }

        try {
            val bufferSize = LIME.BUFFER_SIZE_2KB
            val targetFolderObj = File(targetFolder!!)
            if (!targetFolderObj.exists() && targetFolderObj.mkdirs()) {
                Log.w(TAG, "Failed to create target folder")
            }

            if (sourceFile == null || !sourceFile.exists() || !sourceFile.isFile) {
                Log.e(TAG, "zip(): source file does not exist: $sourceFile")
                return
            }

            val outputFile = File(targetFolderObj.absolutePath + File.separator + targetFile)
            if (outputFile.exists() && !outputFile.delete()) {
                Log.w(TAG, "Failed to delete existing output file for compression")
            }

            val data = ByteArray(bufferSize)
            FileOutputStream(outputFile).use { dest ->
                ZipOutputStream(BufferedOutputStream(dest)).use { out ->
                    FileInputStream(sourceFile).use { fi ->
                        BufferedInputStream(fi, bufferSize).use { origin ->
                            val entry = ZipEntry(sourceFile.name)
                            out.putNextEntry(entry)
                            var count: Int
                            while (origin.read(data, 0, bufferSize).also { count = it } != -1) {
                                out.write(data, 0, count)
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error compressing file", e)
        }
    }

    private fun showNotificationMessage(message: String) {
        val intent = Intent(appContext, LIMESettings::class.java)
        LIMEUtilities.showNotification(appContext, true, appContext.getText(R.string.ime_setting), message, intent)
    }

    fun isDatabseOnHold(): Boolean {
        return LimeDB.isDatabaseOnHold
    }

    fun exportZippedDb(tableName: String?, targetDbFile: File?, progressCallback: Runnable?): File? {
        if (tableName == null || targetDbFile == null) {
            Log.e(TAG, "exportZippedDb(): Invalid parameters")
            return null
        }

        return try {
            val cacheDir = appContext.externalCacheDir ?: appContext.cacheDir
            val dbFile = File(cacheDir, tableName + LIME.DATABASE_EXT)
            if (dbFile.exists() && !dbFile.delete()) {
                Log.e(TAG, "exportZippedDb(): Error deleting existing file")
            }

            if (targetDbFile.exists() && !targetDbFile.delete()) {
                Log.e(TAG, "exportZippedDb(): Error deleting existing zip file")
            }

            progressCallback?.run()

            LIMEUtilities.copyRAWFile(appContext.resources.openRawResource(R.raw.blank), dbFile)
            val tableNames = ArrayList<String?>()
            tableNames.add(tableName)
            datasource?.prepareBackup(dbFile, tableNames, false)
            LIMEUtilities.zip(targetDbFile.absolutePath, dbFile.absolutePath, true)

            if (dbFile.exists() && !dbFile.delete()) {
                Log.e(TAG, "exportZippedDb(): Error deleting temp file")
            }

            targetDbFile
        } catch (e: Exception) {
            Log.e(TAG, "exportZippedDb(): Error exporting database", e)
            null
        }
    }

    fun exportZippedDbRelated(targetFile: File?, progressCallback: Runnable?): File? {
        if (targetFile == null) {
            Log.e(TAG, "exportZippedDbRelated(): Invalid parameters")
            return null
        }

        return try {
            val cacheDir = appContext.externalCacheDir ?: appContext.cacheDir
            val dbFile = File(cacheDir, LIME.DB_TABLE_RELATED + LIME.DATABASE_EXT)
            if (dbFile.exists() && !dbFile.delete()) {
                Log.e(TAG, "exportZippedDbRelated(): Error deleting existing file")
            }

            if (targetFile.exists() && !targetFile.delete()) {
                Log.e(TAG, "exportZippedDbRelated(): Error deleting existing zip file")
            }

            progressCallback?.run()

            LIMEUtilities.copyRAWFile(appContext.resources.openRawResource(R.raw.blankrelated), dbFile)
            datasource?.prepareBackup(dbFile, null, true)
            LIMEUtilities.zip(targetFile.absolutePath, dbFile.absolutePath, true)

            if (dbFile.exists() && !dbFile.delete()) {
                Log.e(TAG, "exportZippedDbRelated(): Error deleting temp file")
            }

            targetFile
        } catch (e: Exception) {
            Log.e(TAG, "exportZippedDbRelated(): Error exporting database", e)
            null
        }
    }

    private class LegacyPreferenceObjectInputStream(input: InputStream) : ObjectInputStream(input) {
        @Throws(IOException::class, ClassNotFoundException::class)
        override fun resolveClass(desc: ObjectStreamClass): Class<*> {
            val resolvedClass = super.resolveClass(desc)
            if (isAllowedLegacyPreferenceClass(resolvedClass)) {
                return resolvedClass
            }
            throw InvalidClassException(desc.name, "Class is not allowed in legacy preference backup")
        }

        companion object {
            private fun isAllowedLegacyPreferenceClass(clazz: Class<*>): Boolean {
                if (clazz.isPrimitive) return true
                if (clazz.isArray) {
                    val componentType = clazz.componentType
                    return componentType == Any::class.java ||
                        (componentType != null && isAllowedLegacyPreferenceClass(componentType))
                }
                if (clazz == String::class.java) return true
                if (Number::class.java.isAssignableFrom(clazz) ||
                    clazz == java.lang.Boolean::class.java ||
                    clazz == Character::class.java
                ) {
                    return true
                }
                if (isAllowedMapInternal(clazz.name)) return true
                return clazz.name.startsWith("java.util.") && Map::class.java.isAssignableFrom(clazz)
            }

            private fun isAllowedMapInternal(className: String): Boolean {
                return className.startsWith("java.util.HashMap$") ||
                    className.startsWith("java.util.LinkedHashMap$") ||
                    className.startsWith("java.util.Hashtable$")
            }
        }
    }

    companion object {
        private const val DEBUG = false
        private const val TAG = "DBServer"

        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: DBServer? = null

        @JvmStatic
        fun getInstance(context: Context): DBServer {
            var current = instance
            if (current == null) {
                synchronized(DBServer::class.java) {
                    current = instance
                    if (current == null) {
                        current = DBServer(context)
                        instance = current
                    }
                }
            }
            return current!!
        }

        @JvmStatic
        fun getInstance(): DBServer? = instance
    }
}
