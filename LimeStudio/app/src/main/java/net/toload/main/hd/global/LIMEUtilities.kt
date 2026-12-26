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
package net.toload.main.hd.global

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import androidx.core.app.NotificationCompat
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.IOException
import java.security.MessageDigest
import java.net.URL
import java.net.URLConnection
import java.util.ArrayList
import java.util.Objects
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import net.lingala.zip4j.model.FileHeader
import net.lingala.zip4j.ZipFile
import net.toload.main.hd.LIMEService
import net.toload.main.hd.R

//
/**
 * @author jrywu
 */
class LIMEUtilities {
    fun getDbFolder(ctx: Context): File? {
        return ctx.getDatabasePath(LIME.DATABASE_NAME).getParentFile()
    }

    /**
     * Progress callback interface for download operations
     */
    interface DownloadProgressCallback {
        /**
         * Called when download progress updates
         * @param percent Progress percentage (0-100)
         */
        fun onProgress(percent: Int)
    }

    /**
     * Abort flag supplier interface for download operations (API 21+ compatible)
     * Replaces java.util.function.Supplier&lt;Boolean&gt; which requires API 24+
     */
    interface AbortFlagSupplier {
        /**
         * Gets the current abort flag state
         * @return true if download should be aborted, false otherwise
         */
        fun get(): Boolean
    }

    companion object {
        const val TAG: String = "LIMEUtilities"
        const val DEBUG: Boolean = false

        @JvmStatic
		fun isUnicodeSurrogate(word: String?): Boolean {  // emoji icons are within these surrogate areas
            if (word != null && word.length == 2) {
                val chArray = word.toCharArray()
                return Character.isSurrogatePair(chArray[0], chArray[1])
            }
            return false
        }

        /**
         * Return the filepath if the file not exist in the target path
         */
        @JvmStatic
        fun isFileNotExist(filepath: String): File? {
            val mfile = File(filepath)
            if (mfile.exists()) return null
            else return mfile
        }

        @JvmStatic
        fun isFileExist(filepath: String): File? {
            val mfile = File(filepath)
            if (mfile.exists()) return mfile
            else return null
        }

        /*
*   Zip single file into single zip.
*   sourceFile should be assigned with absolute path.
*
 */
        @JvmStatic
		@Throws(Exception::class)
        fun zip(zipFilePath: String, sourceFile: String?, OverWrite: Boolean?) {
            zip(zipFilePath, sourceFile, "", OverWrite)
        }

        /*
	*   Zip singl file into single zip.
	*   sourceFile is specify relative to the baseFolderPath.
	*   sourceFile should be assigned with absolute path if baseFolderPath is null of empty
	*
 	*/
        @JvmStatic
		@Throws(Exception::class)
        fun zip(
            zipFilePath: String,
            sourceFile: String?,
            baseFolderPath: String?,
            OverWrite: Boolean?
        ) {
            val sourceFileList: MutableList<String> = ArrayList<String>()
            sourceFileList.add(sourceFile!!)
            zip(zipFilePath, sourceFileList, baseFolderPath, OverWrite)
        }

        /*
	*   Zip multile files into single zip.
	*   sourceFiles should be assigned with absolute path.
	*
	 */
        @JvmStatic
		@Throws(Exception::class)
        fun zip(zipFilePath: String, sourceFiles: MutableList<String>, OverWrite: Boolean?) {
            zip(zipFilePath, sourceFiles, "", OverWrite)
        }

        /*
	*   Zip multiple files into single zip.
	*   sourceFiles is specify relative to the baseFolderPath.
	*   sourceFiles should be assigned with absolute path if baseFolderPath is null of empty
	*
	 */
        @JvmStatic
		@Throws(Exception::class)
        fun zip(
            zipFilePath: String,
            sourceFiles: MutableList<String>,
            baseFolderPath: String?,
            OverWrite: Boolean?
        ) {
            var baseFolderPath = baseFolderPath
            val zipFile = File(zipFilePath)
            if (zipFile.exists() && OverWrite != true) return
            else if (zipFile.exists() && OverWrite == true && !zipFile.delete()) Log.w(
                TAG,
                "Failed to delete existing zip file"
            )

            val zos: ZipOutputStream?
            val outStream: FileOutputStream?
            outStream = FileOutputStream(zipFile)
            zos = ZipOutputStream(outStream)

            if (baseFolderPath == null) baseFolderPath = ""

            for (item in sourceFiles) {
                val itemName =
                    if (item.startsWith(File.separator) || baseFolderPath.endsWith(File.separator)) item else (File.separator + item)

                if (baseFolderPath.isEmpty())  //absolute path
                    addFileToZip(baseFolderPath + itemName, zos)
                else  //relative path
                    addFileToZip(baseFolderPath + itemName, baseFolderPath, zos)
            }
            zos.flush()
            zos.close()
        }

        @Throws(Exception::class)
        private fun addFileToZip(
            sourceFilePath: String,
            baseFolderPath: String?,
            zos: ZipOutputStream
        ) {
            addFileToZip("", sourceFilePath, baseFolderPath, zos)
        }

        @Throws(Exception::class)
        private fun addFileToZip(sourceFilePath: String, zos: ZipOutputStream) {
            addFileToZip("", sourceFilePath, "", zos)
        }

        @Throws(Exception::class)
        private fun addFileToZip(
            sourceFolderPath: String?,
            sourceFilePath: String,
            baseFolderPath: String?,
            zos: ZipOutputStream
        ) {
            var baseFolderPath = baseFolderPath
            val item = File(sourceFilePath)
            //if( item==null || !item.exists()) return; //skip if the file is not exist
            if (isSymLink(item)) return  // do nothing to symbolic links.


            if (baseFolderPath == null) baseFolderPath = ""

            if (item.isDirectory()) {
                for (subItem in Objects.requireNonNull<Array<String?>?>(item.list())) {
                    addFileToZip(
                        sourceFolderPath + File.separator + item.getName(),
                        sourceFilePath + File.separator + subItem,
                        baseFolderPath,
                        zos
                    )
                }
            } else {
                val buf = ByteArray(LIME.BUFFER_SIZE_64KB)
                var len: Int
                FileInputStream(sourceFilePath).use { inStream ->
                    var entryPath: String?
                    if (baseFolderPath.isEmpty()) {
                        entryPath = item.getName()
                    } else {
                        entryPath = sourceFilePath.substring(baseFolderPath.length)
                    }

                    if (entryPath.startsWith(File.separator)) {
                        entryPath = entryPath.substring(1)
                    }

                    zos.putNextEntry(ZipEntry(entryPath))
                    while ((inStream.read(buf).also { len = it }) > 0) {
                        zos.write(buf, 0, len)
                    }
                }
            }
        }

        @JvmStatic
		@Throws(IOException::class)
        fun isSymLink(filePath: File): Boolean {
            if (filePath == null) throw NullPointerException("filePath cannot be null")
            val canonical: File?
            if (filePath.getParent() == null) {
                canonical = filePath
            } else {
                val canonDir =
                    Objects.requireNonNull<File?>(filePath.getParentFile()).getCanonicalFile()
                canonical = File(canonDir, filePath.getName())
            }
            return canonical.getCanonicalFile() != canonical.getAbsoluteFile()
        }

        @JvmStatic
		@Throws(IOException::class)
        fun unzip(
            zipFilePath: String,
            targetFolder: String,
            OverWrite: Boolean?
        ): MutableList<String?> {
            return unzip(File(zipFilePath), File(targetFolder), OverWrite == true)
        }

        @Throws(IOException::class)
        @JvmStatic
        fun unzip(
            zipFile: File,
            targetDirectory: File,
            overWrite: Boolean
        ): MutableList<String?> {
            val returnFilePaths: MutableList<String?> = ArrayList<String?>()

            if (!targetDirectory.exists() && !targetDirectory.mkdirs()) {
                throw IOException("Failed to create target dir: " + targetDirectory.getAbsolutePath())
            }

            ZipFile(zipFile).use { zip4jFile ->
                val fileHeaders = zip4jFile.getFileHeaders()
                for (fileHeader in fileHeaders) {
                    val itemName = fileHeader.getFileName()

                    if (itemName == null || itemName.isEmpty()) {
                        continue
                    }

                    val targetFile: File?

                    // Handle absolute /data/ paths: only restore into our package root
                    if (itemName.startsWith("/data/")
                        || itemName.startsWith(
                            Environment.getDataDirectory().toString() + File.separator
                        )
                    ) {
                        val packageRoot: String =
                            LIME.limeDataRootFolder // e.g. /data/user/0/your.pkg
                        val abs = File(itemName).getCanonicalFile()
                        val root = File(packageRoot).getCanonicalPath() + File.separator

                        // Skip if not under our package root
                        if (!abs.getPath().startsWith(root)) {
                            continue
                        }

                        targetFile = abs
                    } else {
                        // Normal relative entry under targetDirectory
                        val out = File(targetDirectory, itemName).getCanonicalFile()
                        val destRoot = targetDirectory.getCanonicalPath() + File.separator

                        // Zip‑Slip guard: keep inside targetDirectory
                        if (!out.getPath().startsWith(destRoot)) {
                            continue
                        }

                        targetFile = out
                    }

                    // Create parent directories if they don't exist
                    val parentDir = targetFile.getParentFile()
                    if (parentDir != null && !parentDir.isDirectory() && !parentDir.mkdirs()) {
                        throw IOException("Failed to ensure parent directory: " + parentDir.getAbsolutePath())
                    }

                    if (fileHeader.isDirectory()) {
                        if (!targetFile.isDirectory() && !targetFile.mkdirs()) {
                            throw IOException("Failed to create directory: " + targetFile.getAbsolutePath())
                        }
                        returnFilePaths.add(targetFile.getAbsolutePath())
                        continue
                    }

                    if (targetFile.exists()) {
                        if (!overWrite) {
                            returnFilePaths.add(targetFile.getAbsolutePath())
                            continue
                        }
                        if (!targetFile.delete()) {
                            throw IOException("Failed to delete existing file: " + targetFile)
                        }
                    }

                    // Extract the file using Zip4j
                    zip4jFile.extractFile(fileHeader, targetDirectory.getAbsolutePath())
                    returnFilePaths.add(targetFile.getAbsolutePath())
                }
            }
            return returnFilePaths
        }


        @JvmStatic
        fun copyFile(
            sourceFilePath: String?,
            targetFilePath: String?,
            overWrite: Boolean?
        ): Boolean {
            val sourceFile: File? = Companion.isFileExist(sourceFilePath!!)
            if (sourceFilePath == null || sourceFile == null || targetFilePath == null) return false
            var targetFile: File? = isFileExist(targetFilePath)
            if (targetFile != null && overWrite != true) return false
            if (targetFile == null) targetFile = File(targetFilePath)
            try {
                val inStream = FileInputStream(sourceFile)
                val outSteram = FileOutputStream(targetFile)
                copyRAWFile(inStream, outSteram)
                return true
            } catch (e: Exception) {
                Log.e(TAG, "Error copying file", e)
                return false
            }
        }

        @JvmStatic
		fun copyRAWFile(inStream: InputStream, newfile: File?) {
            try {
                val fs = FileOutputStream(newfile)
                copyRAWFile(inStream, fs)
                fs.close()
            } catch (e: Exception) {
                Log.e(TAG, "Error copying raw file to new file", e)
            }
        }

        @JvmStatic
        fun copyRAWFile(inStream: InputStream, outStream: FileOutputStream) {
            try {
                var bytesum = 0
                var byteread: Int

                val buffer = ByteArray(LIME.BUFFER_SIZE_64KB)
                while ((inStream.read(buffer).also { byteread = it }) != -1) {
                    bytesum += byteread
                    if (DEBUG) Log.d(TAG, "bytesum: " + bytesum)
                    outStream.write(buffer, 0, byteread)
                }
                inStream.close()
                outStream.close()
            } catch (e: Exception) {
                Log.e(TAG, "Error copying raw file", e)
            }
        }


        /** Add by Jeremy '12,4,23 Show notification with notification builder in compatibility package replacing the deprecated alert dialog creation
         * 
         */
        @JvmStatic
        fun showNotification(
            context: Context,
            autoCancel: Boolean?,
            title: CharSequence?,
            message: CharSequence?,
            intent: Intent?
        ) {
            val mNotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val channelId = "lime_notification_channel"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    channelId,
                    "LIME Notifications",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                mNotificationManager.createNotificationChannel(channel)
            }

            val mBuilder: NotificationCompat.Builder =
                NotificationCompat.Builder(context, channelId) // Pass channel ID here
                    .setLargeIcon(getNotificationIconBitmap(context))
                    .setContentTitle(title)
                    .setAutoCancel(autoCancel == true)
                    .setTicker(message)
                    .setContentText(message)


            mBuilder.setSmallIcon(R.drawable.logobw)


            mNotificationManager.notify(501, mBuilder.build())
        }

        private val notificationIcon: Int
            get() =//boolean whiteIcon = Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP;
                R.drawable.logobw

        private fun getNotificationIconBitmap(context: Context): Bitmap? {
            return BitmapFactory.decodeResource(context.getResources(), R.drawable.logo)
        }


        @JvmStatic
		fun isVoiceSearchServiceExist(context: Context): String? {
            if (DEBUG) Log.i(TAG, "isVoiceSearchServiceExist()")

            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager?
            if (imm == null) {
                return null
            }
            val mInputMethodProperties = imm.getEnabledInputMethodList()

            var subtypeVoiceId: String? = null
            var heuristicVoiceId: String? = null
            var gboardId: String? = null

            for (imi in mInputMethodProperties) {
                val id = imi.getId()
                if (DEBUG) Log.i(TAG, "enabled IM:" + id)

                if (isKnownVoiceInputMethodId(id)) {
                    return id
                }
                if (subtypeVoiceId == null && hasVoiceSubtype(imi)) {
                    subtypeVoiceId = id
                }
                if (heuristicVoiceId == null && isHeuristicVoiceInputMethodId(id)) {
                    heuristicVoiceId = id
                }
                if (gboardId == null && isGboardInputMethodId(id)) {
                    gboardId = id
                }
            }

            if (subtypeVoiceId != null) {
                return subtypeVoiceId
            }
            if (heuristicVoiceId != null) {
                return heuristicVoiceId
            }
            if (gboardId != null) {
                return gboardId
            }
            return null
        }

        @JvmStatic
		fun isVoiceInputMethodId(id: String?): Boolean {
            if (id == null) {
                return false
            }
            return isKnownVoiceInputMethodId(id) ||
                    isHeuristicVoiceInputMethodId(id) ||
                    isGboardInputMethodId(id)
        }

        private fun isKnownVoiceInputMethodId(id: String?): Boolean {
            if (id == null) {
                return false
            }
            return id == "com.google.android.voicesearch/.ime.VoiceInputMethodService" ||
                    id == "com.google.android.googlequicksearchbox/com.google.android.voicesearch.ime.VoiceInputMethodService" ||
                    id == "com.google.android.tts/com.google.android.apps.speech.tts.googletts.settings.asr.voiceime.VoiceInputMethodService"
        }

        private fun isHeuristicVoiceInputMethodId(id: String?): Boolean {
            if (id == null) {
                return false
            }
            val lowerId = id.lowercase()
            return lowerId.contains("voice") || lowerId.contains("speech")
        }

        private fun isGboardInputMethodId(id: String?): Boolean {
            return id != null && id.startsWith("com.google.android.inputmethod.latin/")
        }

        private fun hasVoiceSubtype(imi: InputMethodInfo?): Boolean {
            if (imi == null) {
                return false
            }
            for (i in 0..<imi.getSubtypeCount()) {
                val subtype = imi.getSubtypeAt(i)
                if (subtype != null && "voice".equals(subtype.getMode(), ignoreCase = true)) {
                    return true
                }
            }
            return false
        }

        @JvmStatic
		fun isLIMEEnabled(context: Context): Boolean {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            val mInputMethodProperties = imm.getEnabledInputMethodList()
            val limeID: String = getLIMEID(context)

            var isLIMEActive = false

            for (i in mInputMethodProperties.indices) {
                val imi = mInputMethodProperties.get(i)
                if (DEBUG) Log.i(TAG, "enabled IM " + i + ":" + imi.getId())
                if (imi.getId() == limeID) {
                    isLIMEActive = true
                    break
                }
            }
            return isLIMEActive
        }

        @JvmStatic
		fun isLIMEActive(context: Context): Boolean {
            val activeIM = Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.DEFAULT_INPUT_METHOD
            )
            val limeID: String = getLIMEID(context)

            if (DEBUG) Log.i(TAG, "active IM:" + activeIM + " LIME IM:" + limeID)
            return activeIM == limeID
        }

        @JvmStatic
		fun getLIMEID(context: Context): String {
            val LIMEComponentName = ComponentName(context, LIMEService::class.java)
            return LIMEComponentName.flattenToShortString()
        }

        @JvmStatic
        fun getVoiceSearchIMId(context: Context?): String {
            val voiceInputComponent =
                ComponentName(
                    "com.google.android.voiceSearch",
                    "com.google.android.voicesearch.ime.VoceInputMethdServce"
                )
            if (DEBUG) Log.i(
                TAG, ("getVoiceSearchIMId(), Comment name = "
                        + voiceInputComponent.flattenToString() + ", id = "
                        + voiceInputComponent.flattenToShortString())
            )
            return voiceInputComponent.flattenToShortString()
        }

        @JvmStatic
		fun showInputMethodSettingsPage(context: Context) {
            val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        @JvmStatic
		fun showInputMethodPicker(context: Context) {
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }

        private fun openDownload(url: String): URLConnection =
            URL(url).openConnection().apply {
                connectTimeout = 15000
                readTimeout = 30000
                useCaches = false
            }

        internal fun dictionaryChecksum(name: String, sums: String): String {
            require(name.matches(Regex("[a-z0-9]+\\.(zip|limedb)")))
            val line = sums.lineSequence().single { it.endsWith("  $name") }
            val hash = line.removeSuffix("  $name")
            require(hash.matches(Regex("[0-9a-f]{64}")))
            return hash
        }

        /** 先核對字庫清單和檔案，驗證成功後才交給匯入流程。 */
        @JvmStatic
        fun downloadRemoteFile(
            url: String?, targetFile: File?, cacheDir: File,
            progressCallback: DownloadProgressCallback?, abortFlagSupplier: AbortFlagSupplier?
        ): File? {
            var pending: File? = null
            try {
                val base = LIME.DATABASE_CLOUD_URL_BASED
                require(url != null && url.startsWith(base))
                val name = url.removePrefix(base)
                val sums = openDownload(base + "SHA256SUMS").getInputStream().bufferedReader().use {
                    val buf = CharArray(65536)
                    var offset = 0
                    while (offset < buf.size) {
                        val count = it.read(buf, offset, buf.size - offset)
                        if (count < 0) break
                        offset += count
                    }
                    require(offset < buf.size)
                    String(buf, 0, offset)
                }
                val expected = dictionaryChecksum(name, sums)
                val digest = MessageDigest.getInstance("SHA-256")
                val dir = targetFile?.absoluteFile?.parentFile ?: cacheDir
                if (!dir.isDirectory) check(dir.mkdirs())
                val file = File.createTempFile(LIME.DATABASE_IM_TEMP, LIME.DATABASE_IM_TEMP_EXT, dir)
                pending = file
                val connection = openDownload(url)
                connection.getInputStream().use { input ->
                    val size = connection.contentLength
                    val limit = 32 * 1024 * 1024
                    require(size <= limit)
                    file.outputStream().use { output ->
                        var total = 0
                        val buffer = ByteArray(LIME.BUFFER_SIZE_64KB)
                        while (true) {
                            if (abortFlagSupplier?.get() == true) return null
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= limit)
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            if (size > 0) progressCallback?.onProgress((total * 100L / size).toInt())
                        }
                    }
                }
                check(digest.digest().joinToString("") { "%02x".format(it) } == expected) {
                    "字庫 SHA-256 不符"
                }
                if (targetFile != null) check(file.renameTo(targetFile))
                pending = null
                return targetFile ?: file
            } catch (e: Exception) {
                Log.e(TAG, "下載或驗證字庫失敗", e)
                return null
            } finally {
                pending?.delete()
            }
        }
    }
}
