package net.toload.main.hd.ui.controller

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService
import java.util.HashMap
import net.toload.main.hd.data.ImConfig
import net.toload.main.hd.DBServer
import net.toload.main.hd.global.LIME
import net.toload.main.hd.global.LIMEUtilities
import net.toload.main.hd.global.LIMEUtilities.DownloadProgressCallback
import net.toload.main.hd.global.LIMEProgressListener
import net.toload.main.hd.R
import net.toload.main.hd.SearchServer
import net.toload.main.hd.ui.dialog.ImportDialog
import net.toload.main.hd.ui.NavigationManager
import net.toload.main.hd.ui.view.LIMESettingsView

/**
 * Controller responsible for IM setup and import/export operations.
 * 
 * 
 * Handles initialization of IM-related menu items, button state management,
 * import/export, backup/restore flows, and provides view callback wiring for
 * the setup UI.
 */
class SetupImController(context: Context, dbServer: DBServer, searchServer: SearchServer?) :
    BaseController(), ImportDialog.OnImportIMSelectedListener {
    private val context: Context
    private val dbServer: DBServer
    private val searchServer: SearchServer

    private var settingsView: LIMESettingsView? = null
    private var navigationManager: NavigationManager? = null

    private var fileToImport: File? = null

    init {
        this.context = context.getApplicationContext()
        this.dbServer = dbServer
        this.searchServer = searchServer ?: SearchServer(context)
    }

    fun setSettingsView(view: LIMESettingsView?) {
        this.settingsView = view
    }

    fun setNavigationManager(manager: NavigationManager?) {
        this.navigationManager = manager
    }

    /**
     * Sets the file to import (called by IntentHandler or LIMESettings).
     * @param file The file to import
     */
    fun setFileToImport(file: File?) {
        this.fileToImport = file
    }


    /**
     * Callback method called when user selects a IM table for import in ImportDialog.
     * 
     * 
     * This method is called after the user selects which IM table to import the
     * file into. It directly calls importTxtTable with the selected parameters.
     * 
     * @param tableName The IM table selected for import
     * @param restoreUserRecords If true, restores user-learned records from backup table after import
     */
    override fun onImportDialogImSelected(tableName: String?, restoreUserRecords: Boolean) {
        if (fileToImport == null) {
            Log.e(TAG, "No file set for import")
            handleError(settingsView, "No file selected for import", null)
            return
        }
        importTxtTable(fileToImport!!, tableName.orEmpty(), restoreUserRecords)
    }

    fun loadNavigationMenu() {
        val navigationManager = navigationManager ?: return
        try {
            navigationManager.setImConfigFullNameList(
                searchServer.getImConfigList(
                    null,
                    LIME.IM_FULL_NAME
                ).filterNotNull()
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to refresh IM navigation list", e)
        }
    }

    fun loadButtonStates(): MutableMap<String?, Boolean?> {
        val buttonStates: MutableMap<String?, Boolean?> = HashMap<String?, Boolean?>()
        // Skip loading if server is not initialized (e.g., in test mode)
        try {
            val imConfigList: MutableList<ImConfig> =
                searchServer.getImConfigList(null, LIME.IM_FULL_NAME).filterNotNull().toMutableList()
            for (imConfig in imConfigList) {
                val imName: String? = imConfig.code
                if (imName != null) {
                    val amount = searchServer.getImConfig(imName, "amount")
                    val isAvailable = amount != null && !amount.isEmpty() && (amount != "0")
                    buttonStates.put(imName, isAvailable)
                }
            }

            try {
                refreshSetupImButtonStates()
            } catch (updateException: Exception) {
                Log.e(TAG, "Failed to update button states", updateException)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load button states", e)
        }
        return buttonStates
    }

    val imConfigList: MutableList<ImConfig>
        get() {
            val result: MutableList<ImConfig> =
                searchServer.getImConfigList(null, LIME.IM_FULL_NAME).filterNotNull().toMutableList()
            return result
        }

    fun onNavigationItemSelected(position: Int) {
        navigationManager?.navigateToFragment(position)
    }


    fun isValidTableName(tableName: String?): Boolean {
        try {
            return searchServer.isValidTableName(tableName)
        } catch (e: Exception) {
            handleError(settingsView, "Table name validation failed", e)
            return false
        }
    }

    fun countRecords(tableName: String?): Int {
        try {
            return searchServer.countRecords(tableName)
        } catch (e: Exception) {
            handleError(settingsView, "Failed to count records", e)
            return 0
        }
    }

    fun clearTable(tableName: String, backupUserRecords: Boolean) {
        searchServer.removeTable(tableName, backupUserRecords)
        refreshSetupImButtonStates()
    }

    /**
     * Performs a complete backup of the database to the specified URI.
     * This includes backing up custom user records and the entire database.
     * 
     * @param uri The URI where the backup should be saved
     */
    @Throws(Exception::class)
    fun performBackup(uri: Uri?) {
        try {
            showProgress(settingsView, context.getString(R.string.setup_im_backup_message))
            dbServer.backupDatabase(uri)
            hideProgress(settingsView)
        } catch (e: Exception) {
            hideProgress(settingsView)
            handleError(settingsView, context.getString(R.string.l3_initial_backup_error), e)
            throw e
        }
    }

    /**
     * Performs a complete restore of the database from the specified URI.
     * This includes restoring all IM tables, related phrases, and shared preferences.
     * 
     * @param uri The URI of the backup file to restore from
     */
    @Throws(Exception::class)
    fun performRestore(uri: Uri?) {
        try {
            showProgress(settingsView, context.getString(R.string.l3_initial_restore_start))
            dbServer.restoreDatabase(uri)
            hideProgress(settingsView)

            // Refresh the menu and UI after restore
            refreshNavigationMenu()
        } catch (e: Exception) {
            handleError(settingsView, context.getString(R.string.l3_initial_restore_error), e)
            hideProgress(settingsView)
            throw e
        }
    }

    /**
     * Imports the default related database from raw resources.
     * 
     * 
     * This method imports the default related database file from raw resources.
     * The default related database is always zipped, so this method handles the
     * unzip operation before importing.
     * 
     * 
     * This method:
     * 
     *  * Copies the zipped database file from raw resources to a temporary location
     *  * Delegates to DBServer.importDbRelated() 
     * 
     */
    fun importDbDefaultRelated(): Boolean {
        try {
            showProgress(
                settingsView,
                context!!.getString(R.string.setup_im_import_related_default)
            )

            val copy = File.createTempFile("related-", ".db", context.cacheDir)
            try {
                context.resources.openRawResource(R.raw.lime).use { input ->
                    copy.outputStream().use { input.copyTo(it) }
                }
                dbServer.importDbRelated(copy)
            } finally {
                copy.delete()
            }
            refreshNavigationMenu()
            return true
        } catch (e: Exception) {
            handleError(settingsView, context.getString(R.string.error_import_db), e)
            return false
        } finally {
            hideProgress(settingsView)
        }
    }

    fun importZippedDbRelated(unit: File?): Boolean =
        importZippedDb(unit, LIME.DB_TABLE_RELATED, true)

    fun importZippedDb(fileToImport: File?, tableName: String, restoreUserRecords: Boolean): Boolean {
        val related = tableName == LIME.DB_TABLE_RELATED
        if (!related && !isValidTableName(tableName)) {
            handleError(settingsView, context.getString(R.string.error_table_name) + ": " + tableName, null)
            return false
        }
        try {
            showProgress(settingsView, context.getString(
                if (related) R.string.setup_im_import_related else R.string.setup_im_dialog_import_confirm_title
            ))
            if (related) dbServer.importZippedDbRelated(fileToImport)
            else dbServer.importZippedDb(fileToImport, tableName, restoreUserRecords)
            searchServer.resetCache()
            refreshNavigationMenu()
            showToast(settingsView, context.getString(R.string.setup_im_import_complete), Toast.LENGTH_SHORT)
            return true
        } catch (e: Exception) {
            handleError(settingsView, context.getString(R.string.error_import_db), e)
            return false
        } finally {
            hideProgress(settingsView)
        }
    }

    /**
     * Downloads an IM database from the cloud and imports it.
     * @param onSuccess Optional Runnable posted to the main thread after a successful import.
     */
    /**
     * Downloads an IM database from the cloud and imports it.
     */
    @JvmOverloads
    fun downloadAndImportZippedDb(
        tableName: String, url: String?, restoreLearning: Boolean,
        onSuccess: Runnable? = null
    ) {
        if (context == null) {
            handleError(settingsView, "Context unavailable for download", null)
            return
        }

        if (!this.isNetworkAvailable || url == null || url.isEmpty()) {
            handleError(settingsView, context.getString(R.string.l3_tab_initial_error), null)
            return
        }

        val executor = Executors.newSingleThreadExecutor()
        try {
            executor.submit(Runnable {
                try {
                    showProgress(settingsView, context.getString(R.string.setup_load_download))

                    val tempfile: File? = LIMEUtilities.downloadRemoteFile(
                        url,
                        null,
                        context.getCacheDir(),
                        object : DownloadProgressCallback {
                            override fun onProgress(percent: Int) {
                                updateProgress(
                                    settingsView,
                                    percent,
                                    context.getString(R.string.setup_load_download)
                                )
                            }
                        },
                        null
                    )

                    val minFileSizeBytes = 100000
                    if (tempfile == null || tempfile.length() < minFileSizeBytes) {
                        tempfile?.delete()
                        hideProgress(settingsView)
                        handleError(settingsView, context.getString(R.string.error_import_db), null)
                        return@Runnable
                    }

                    try {
                        if (importZippedDb(tempfile, tableName, restoreLearning) && onSuccess != null) {
                            mainHandler.post(onSuccess)
                        }
                    } finally {
                        tempfile.delete()
                    }
                } catch (e: Exception) {
                    hideProgress(settingsView)
                    handleError(settingsView, context.getString(R.string.error_import_db), e)
                }
            })
        } finally {
            executor.shutdown()
        }
    }

    fun restoredToDefault(): Boolean {
        try {
            searchServer.restoredToDefault()
            refreshNavigationMenu()
            return true
        } catch (e: Exception) {
            handleError(settingsView, context.getString(R.string.l3_initial_restore_error), e)
            return false
        }
    }

    private fun refreshNavigationMenu() {
        mainHandler.post(Runnable { this.loadNavigationMenu() })
    }

    private fun refreshSetupImButtonStates() {
        loadNavigationMenu()
    }


    fun exportTxtTable(tableName: String?, targetFile: File?, onProgress: Runnable?): File? {
        try {
            showProgress(settingsView, context!!.getString(R.string.setup_load_migrate_export))

            val imConfigList = searchServer.getImAllConfigList(tableName)?.filterNotNull()?.toMutableList()
            if (onProgress != null) {
                onProgress.run()
            }

            val resultFile = arrayOf<File?>(null)


            // Use progress listener to get real-time export progress
            dbServer.exportTxtTable(
                tableName,
                targetFile,
                imConfigList,
                object : LIMEProgressListener() {
                    public override fun onProgress(
                        percentageDone: Long,
                        var2: Long,
                        status: String?
                    ) {
                        updateProgress(
                            settingsView,
                            percentageDone.toInt(),
                            if (status != null) status else context.getString(R.string.setup_load_migrate_export)
                        )
                    }

                    public override fun onError(code: Int, source: String?) {
                        hideProgress(settingsView)
                        if (source != null && !source.isEmpty()) settingsView?.onError(source)
                    }

                    public override fun onPostExecute(
                        success: Boolean,
                        status: String?,
                        code: Int
                    ) {
                        if (success) {
                            resultFile[0] = targetFile
                        }
                        hideProgress(settingsView)
                        if (success) showToast(
                            settingsView,
                            context.getString(R.string.setup_load_export_finish),
                            Toast.LENGTH_SHORT
                        )
                    }
                })

            return resultFile[0]
        } catch (e: Exception) {
            handleError(settingsView, context!!.getString(R.string.error_export_table), e)
            hideProgress(settingsView)

            return null
        }
    }

    fun exportZippedDb(tableName: String?, targetFile: File?, onProgress: Runnable?): File? {
        try {
            showProgress(settingsView, context!!.getString(R.string.setup_load_migrate_export))

            if (targetFile != null && targetFile.exists() && !targetFile.delete()) {
                Log.w(TAG, "exportZippedDb: failed to delete existing target file")
            }

            val result = dbServer.exportZippedDb(tableName, targetFile, onProgress)

            hideProgress(settingsView)
            return result
        } catch (e: Exception) {
            hideProgress(settingsView)
            handleError(settingsView, context!!.getString(R.string.error_export_table), e)
            return null
        }
    }

    fun exportTxtTableRelated(targetFile: File?, onProgress: Runnable?): File? {
        try {
            showProgress(settingsView, context!!.getString(R.string.setup_load_migrate_export))

            val imConfigInfo: MutableList<ImConfig?>? =
                searchServer.getImAllConfigList(LIME.DB_TABLE_RELATED)
            val exportImConfigInfo = imConfigInfo?.filterNotNull()?.toMutableList()
            if (onProgress != null) {
                onProgress.run()
            }

            val resultFile = arrayOf<File?>(null)


            // Use progress listener to get real-time export progress
            dbServer.exportTxtTable(
                LIME.DB_TABLE_RELATED,
                targetFile,
                exportImConfigInfo,
                object : LIMEProgressListener() {
                    public override fun onProgress(
                        percentageDone: Long,
                        var2: Long,
                        status: String?
                    ) {
                        updateProgress(
                            settingsView,
                            percentageDone.toInt(),
                            if (status != null) status else "Exporting..."
                        )
                    }

                    public override fun onStatusUpdate(status: String?) {
                        if (status != null && !status.isEmpty()) {
                            updateProgress(settingsView, 0, status)
                        }
                    }

                    public override fun onError(code: Int, source: String?) {
                        hideProgress(settingsView)
                        if (source != null && !source.isEmpty()) settingsView?.onError(source)
                    }

                    public override fun onPostExecute(
                        success: Boolean,
                        status: String?,
                        code: Int
                    ) {
                        if (success) {
                            resultFile[0] = targetFile
                        }

                        hideProgress(settingsView)
                        if (success) showToast(settingsView, "Export complete", Toast.LENGTH_SHORT)
                    }
                })

            return resultFile[0]
        } catch (e: Exception) {
            handleError(settingsView, context!!.getString(R.string.error_export_table), e)
            hideProgress(settingsView)

            return null
        }
    }

    fun exportZippedDbRelated(targetFile: File?, onProgress: Runnable?): File? {
        try {
            showProgress(settingsView, context!!.getString(R.string.setup_load_migrate_export))

            if (targetFile != null && targetFile.exists() && !targetFile.delete()) {
                Log.w(TAG, "exportRelatedZippedDb: failed to delete existing target file")
            }


            val result = dbServer.exportZippedDbRelated(targetFile, onProgress)

            hideProgress(settingsView)

            return result
        } catch (e: Exception) {
            handleError(settingsView, context!!.getString(R.string.error_export_table), e)
            hideProgress(settingsView)
            return null
        }
    }


    /**
     * Imports a text file into an IM table with optional user record restore.
     * @param onSuccess Optional Runnable posted to the main thread after a successful import.
     */
    /**
     * Imports a text file into an IM table with optional user record restore.
     */
    @JvmOverloads
    fun importTxtTable(
        file: File, tableName: String, restoreUserRecords: Boolean,
        onSuccess: Runnable? = null, deleteCopy: Boolean = false
    ) {
        if (!searchServer.isValidTableName(tableName)) {
            if (deleteCopy) file.delete()
            handleError(
                settingsView,
                context!!.getString(R.string.error_table_name) + ": " + tableName,
                null
            )
            return
        }

        try {
            showProgress(settingsView, context!!.getString(R.string.setup_im_import_standard))
            dbServer.importTxtTable(
                file,
                tableName,
                object : LIMEProgressListener() {
                    public override fun onProgress(
                        percentageDone: Long,
                        var2: Long,
                        status: String?
                    ) {
                        updateProgress(
                            settingsView,
                            percentageDone.toInt(),
                            if (status != null) status else ""
                        )
                    }

                    public override fun onStatusUpdate(status: String?) {
                        if (status != null && !status.isEmpty()) {
                            updateProgress(settingsView, 0, status)
                        }
                    }

                    public override fun onError(code: Int, source: String?) {
                        if (deleteCopy) file.delete()
                        hideProgress(settingsView)
                        if (source != null && !source.isEmpty()) {
                            handleError(settingsView, source, null)
                        }
                    }

                    public override fun onPostExecute(
                        success: Boolean,
                        status: String?,
                        code: Int
                    ) {
                        if (!success) {
                            onError(code, context.getString(R.string.error_import_db))
                            return
                        }
                        if (deleteCopy) file.delete()
                        searchServer.resetCache()
                        hideProgress(settingsView)
                        refreshNavigationMenu()
                        if (onSuccess != null) mainHandler.post(onSuccess)
                    }
                }, restoreUserRecords)
        } catch (e: Exception) {
            if (deleteCopy) file.delete()
            hideProgress(settingsView)
            handleError(settingsView, context.getString(R.string.error_import_db), e)
        }
    }

    private val isNetworkAvailable: Boolean
        get() {
            val connectivityManager: ConnectivityManager? =
                context!!.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager?
            if (connectivityManager == null) {
                return false
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val network: Network? = connectivityManager.getActiveNetwork()
                if (network == null) return false
                val capabilities: NetworkCapabilities? =
                    connectivityManager.getNetworkCapabilities(network)
                return capabilities != null && (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                        )
            } else {
                @Suppress("deprecation") val activeNetworkInfo: NetworkInfo? =
                    connectivityManager.getActiveNetworkInfo()
                if (activeNetworkInfo != null) {
                    @Suppress("deprecation") val isConnected: Boolean =
                        activeNetworkInfo.isConnected()
                    return isConnected
                }
                return false
            }
        }

    companion object {
        private const val TAG = "SetupImController"
    }
}

