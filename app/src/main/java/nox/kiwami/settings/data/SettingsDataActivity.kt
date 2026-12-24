package nox.kiwami.settings.data

import android.app.AlertDialog
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.view.isVisible
import nox.kiwami.settings.detailAdapter
import nox.kiwami.settings.ResolutionPriorityDialog
import nox.kiwami.settings.definition.DataDefinitions
import nox.kiwami.settings.definition.SettingDefinition
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.saving.internal.PreferenceKeystore
import nox.kiwami.databinding.DialogUserAgentBinding
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.text.format.Formatter
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import com.anggrayudi.storage.file.getAbsolutePath
import androidx.recyclerview.widget.LinearLayoutManager
import nox.kiwami.R
import nox.kiwami.databinding.ActivitySettingsDataBinding
import nox.kiwami.download.DownloadsManager
import nox.kiwami.download.storage.DownloadStorageActivity
import nox.kiwami.download.storage.DownloadStorageStats
import nox.kiwami.util.Logger
import nox.kiwami.util.SizeFormatter
import nox.kiwami.initActivity
import nox.kiwami.media.MediaType
import nox.kiwami.navBarHeight
import nox.kiwami.util.LauncherWrapper
import nox.kiwami.util.StoragePermissions
import nox.kiwami.restartApp
import nox.kiwami.savePrefsToDownloads
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.settings.saving.internal.Location
import nox.kiwami.settings.saving.internal.PreferencePackager
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.toast
import nox.kiwami.util.customAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsDataActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsDataBinding
    private lateinit var launcher: LauncherWrapper
    private var cacheSize: Long = 0L
    private var cacheCalculated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        binding = ActivitySettingsDataBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.settingsDataLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = statusBarHeight
            bottomMargin = navBarHeight
        }
        binding.dataSettingsBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        val contract = ActivityResultContracts.OpenDocumentTree()
        launcher = LauncherWrapper(this, contract)

        val openDocumentLauncher =
            registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    try {
                        val jsonString =
                            contentResolver.openInputStream(uri)?.readBytes()
                                ?: throw Exception("Error reading file")
                        val name = DocumentFile.fromSingleUri(this, uri)?.name ?: "settings"
                        if (name.endsWith(".sani")) {
                            passwordAlertDialog(false) { password ->
                                if (password != null) {
                                    if (jsonString.size <= 16) {
                                        toast(getString(R.string.error_importing_settings))
                                        return@passwordAlertDialog
                                    }
                                    val salt = jsonString.copyOfRange(0, 16)
                                    val encrypted = jsonString.copyOfRange(16, jsonString.size)
                                    val decryptedJson =
                                        try {
                                            PreferenceKeystore.decryptWithPassword(
                                                password,
                                                encrypted,
                                                salt,
                                            )
                                        } catch (e: Exception) {
                                            toast(getString(R.string.incorrect_password))
                                            return@passwordAlertDialog
                                        }
                                    if (PreferencePackager.unpack(decryptedJson)) restartApp()
                                } else {
                                    toast(getString(R.string.password_cannot_be_empty))
                                }
                            }
                        } else if (name.endsWith(".ani")) {
                            val decryptedJson = jsonString.toString(Charsets.UTF_8)
                            if (PreferencePackager.unpack(decryptedJson)) restartApp()
                        } else {
                            toast(getString(R.string.unknown_file_type))
                        }
                    } catch (e: Exception) {
                        Logger.log(e)
                        toast(getString(R.string.error_importing_settings))
                    }
                }
            }

        updateStorageInfo()
        setupRecyclerView(openDocumentLauncher)
        calculateCacheSize()
    }

    override fun onResume() {
        super.onResume()
        if (DataDefinitions.downloadsEnabled()) calculateDownloadStorage()
    }

    private fun createBackup() {
        val exportableLocations = Location.entries.filter { it.exportable }
        val timestampStr = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault()).format(Date())
        savePrefsToDownloads(
            "Kiwami_${timestampStr}",
            PrefManager.exportAllPrefs(exportableLocations),
            this
        )
    }

    private fun calculateDownloadStorage() {
        val manager = Injekt.get<DownloadsManager>()
        if (DownloadStorageStats.isCurrent(manager)) {
            binding.dataSettingsRecyclerView.adapter?.notifyDataSetChanged()
            return
        }
        lifecycleScope.launch {
            DownloadStorageStats.calculate(this@SettingsDataActivity, manager)
            binding.dataSettingsRecyclerView.adapter?.notifyDataSetChanged()
        }
    }

    private fun updateStorageInfo() {
        try {
            val path = Environment.getDataDirectory().path
            val stat = StatFs(path)
            val blockSize = stat.blockSizeLong
            val totalBlocks = stat.blockCountLong
            val availableBlocks = stat.availableBlocksLong

            val totalBytes = totalBlocks * blockSize
            val availableBytes = availableBlocks * blockSize
            val usedBytes = totalBytes - availableBytes

            val progress = if (totalBytes > 0) ((usedBytes * 100) / totalBytes).toInt() else 0
            binding.storageProgressBar.progress = progress

            val freeFormatted = Formatter.formatFileSize(this, availableBytes)
            val totalFormatted = Formatter.formatFileSize(this, totalBytes)
            binding.storageAvailableText.text =
                getString(R.string.storage_available_info, freeFormatted, totalFormatted)

            binding.storageDirectoryText.isVisible = DataDefinitions.downloadsEnabled()
            if (!DataDefinitions.downloadsEnabled()) return
            val downloadsDirUri = PrefManager.getVal<String>(PrefName.DownloadsDir)
            val displayPath = getReadableDownloadPath(downloadsDirUri)
            binding.storageDirectoryText.text = displayPath
        } catch (e: Exception) {
            Logger.log(e)
        }
    }

    private fun getReadableDownloadPath(uriString: String): String {
        val defaultPath = "${Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).path}/Kiwami"
        if (uriString.isBlank()) return defaultPath

        return try {
            val uri = Uri.parse(uriString)

            val docFile = DocumentFile.fromTreeUri(this, uri)
            val resolvedPath = runCatching { docFile?.getAbsolutePath(this) }.getOrNull()
            if (!resolvedPath.isNullOrBlank() && !resolvedPath.contains("/tree/") && !resolvedPath.contains("msd:")) {
                return resolvedPath
            }

            val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
                ?: uri.lastPathSegment ?: ""
            if (docId.startsWith("msd:") || uriString.contains("msd:")) {
                val mediaId = docId.substringAfterLast(":")
                if (mediaId.isNotEmpty() && mediaId.all { it.isDigit() }) {
                    val contentUri = MediaStore.Files.getContentUri("external")
                    val projection = arrayOf(
                        MediaStore.MediaColumns.DATA,
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        MediaStore.MediaColumns.DISPLAY_NAME
                    )
                    contentResolver.query(
                        contentUri,
                        projection,
                        "${MediaStore.MediaColumns._ID} = ?",
                        arrayOf(mediaId),
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                            if (dataIdx != -1) {
                                val path = cursor.getString(dataIdx)
                                if (!path.isNullOrBlank()) return path
                            }
                            val relIdx = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                            val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                            val rel = if (relIdx != -1) cursor.getString(relIdx) else null
                            val name = if (nameIdx != -1) cursor.getString(nameIdx) else null
                            if (!rel.isNullOrBlank()) {
                                val sub = rel.trimEnd('/')
                                return "/storage/emulated/0/$sub"
                            } else if (!name.isNullOrBlank()) {
                                return "/storage/emulated/0/Download/$name"
                            }
                        }
                    }
                }
            }

            if (docId.contains("primary:") || uriString.contains("primary:") || uriString.contains("primary%3A")) {
                val decoded = Uri.decode(docId)
                val relative = decoded.substringAfter("primary:").substringAfter("primary%3A").trimStart('/')
                return "/storage/emulated/0/$relative"
            }

            if (docId.contains(":")) {
                val volume = docId.substringBefore(":")
                val relative = docId.substringAfter(":").trimStart('/')
                if (volume.matches(Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}"))) {
                    return "/storage/$volume/$relative"
                }
            }

            val docName = docFile?.name
            if (!docName.isNullOrBlank() && !docName.contains("msd:")) {
                return "/storage/emulated/0/Download/$docName"
            }

            defaultPath
        } catch (e: Exception) {
            defaultPath
        }
    }

    private fun calculateCacheSize() {
        lifecycleScope.launch(Dispatchers.IO) {
            var size = 0L
            cacheDir?.let { size += getFolderSize(it) }
            externalCacheDir?.let { size += getFolderSize(it) }
            cacheSize = size
            cacheCalculated = true
            withContext(Dispatchers.Main) {
                binding.dataSettingsRecyclerView.adapter?.notifyDataSetChanged()
            }
        }
    }

    private fun getFolderSize(dir: File): Long {
        var size = 0L
        val files = dir.listFiles() ?: return 0L
        for (file in files) {
            size += if (file.isDirectory) getFolderSize(file) else file.length()
        }
        return size
    }

    private fun clearAppCache() {
        lifecycleScope.launch(Dispatchers.IO) {
            val sizeToClear = cacheSize
            try {
                cacheDir?.deleteRecursively()
                externalCacheDir?.deleteRecursively()
            } catch (e: Exception) {
                Logger.log(e)
            }
            cacheSize = 0L
            withContext(Dispatchers.Main) {
                val formatted = Formatter.formatFileSize(this@SettingsDataActivity, sizeToClear)
                toast(getString(R.string.cache_cleared, formatted))
                binding.dataSettingsRecyclerView.adapter?.notifyDataSetChanged()
                calculateCacheSize()
                updateStorageInfo()
            }
        }
    }

    @SuppressLint("SimpleDateFormat")
    private fun setupRecyclerView(openDocumentLauncher: androidx.activity.result.ActivityResultLauncher<Array<String>>) {
        val context = this
        val intervals = arrayOf(
            getString(R.string.auto_backup_interval_off),
            getString(R.string.auto_backup_interval_6h),
            getString(R.string.auto_backup_interval_12h),
            getString(R.string.auto_backup_interval_24h),
            getString(R.string.auto_backup_interval_48h),
            getString(R.string.auto_backup_interval_weekly)
        )
        val copyCounts = arrayOf("1", "2", "3", "5")

        val managers = arrayOf(getString(R.string.settings_default_manager), "1DM", "ADM")
        val limits = Array(11) { if (it == 0) getString(R.string.settings_sequential) else it.toString() }
        val list = binding.dataSettingsRecyclerView
        list.layoutManager = LinearLayoutManager(context)
        list.adapter = detailAdapter(SettingsPage.DATA) {
            description(DataDefinitions.downloadStorage) {
                if (DownloadStorageStats.calculatedOnce) {
                    getString(
                        R.string.download_storage_row_desc,
                        SizeFormatter.formatBytes(DownloadStorageStats.totalBytes())
                    )
                } else {
                    getString(R.string.cache_calculating)
                }
            }
            description(DataDefinitions.clearCache) {
                getString(
                    R.string.clear_cache_desc,
                    if (cacheCalculated) Formatter.formatFileSize(context, cacheSize)
                    else getString(R.string.cache_calculating)
                )
            }
            description(DataDefinitions.autoBackupInterval) {
                intervals.getOrElse(PrefManager.getVal<Int>(PrefName.AutoBackupInterval)) { intervals[0] }
            }
            description(DataDefinitions.autoBackupMaxCopies) {
                getString(R.string.settings_copies, PrefManager.getVal<Int>(PrefName.AutoBackupMaxCopies))
            }
            description(DataDefinitions.autoBackup) {
                val timestamp = PrefManager.getVal<Long>(PrefName.LastAutoBackupTimestamp)
                if (timestamp > 0) {
                    val formattedDate = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
                    getString(R.string.last_auto_backup, formattedDate)
                } else {
                    getString(R.string.last_auto_backup_never)
                }
            }
            controlledSwitch(DataDefinitions.autoDeleteDownloads, {
                PrefManager.getCustomVal("auto_delete_downloads", false)
            }) { enabled, _ -> PrefManager.setCustomVal("auto_delete_downloads", enabled) }

            fun choice(definition: SettingDefinition, key: PrefName, options: Array<String>) {
                fun index() = PrefManager.getVal<Int>(key).coerceIn(options.indices)
                description(definition) { options[index()] }
                onClick(definition) {
                    context.customAlertDialog().apply {
                        setTitle(definition.title)
                        singleChoiceItems(options, index()) { selected ->
                            PrefManager.setVal(key, selected)
                            list.adapter?.notifyDataSetChanged()
                        }
                        show()
                    }
                }
            }
            choice(DataDefinitions.downloadManagerSelect, PrefName.DownloadManager, managers)
            choice(DataDefinitions.parallel, PrefName.MaxParallelDownloads, limits)
            description(DataDefinitions.preferredDownloadResolutions) {
                PrefManager.getPreferredDownloadResolutions(null).joinToString(", ")
            }
            onClick(DataDefinitions.preferredDownloadResolutions) {
                ResolutionPriorityDialog.show(context) { list.adapter?.notifyDataSetChanged() }
            }
            onClick(DataDefinitions.downloadStorage) {
                startActivity(Intent(context, DownloadStorageActivity::class.java))
            }
            onClick(DataDefinitions.clearFetchedImages) {
                this@SettingsDataActivity.customAlertDialog().apply {
                    setTitle(R.string.fetched_images_clear)
                    setMessage(R.string.fetched_images_confirm)
                    setPosButton(R.string.ok) {
                        lifecycleScope.launch {
                            withContext(Dispatchers.IO) { nox.kiwami.media.images.ImageSources.clear() }
                            toast(getString(R.string.fetched_images_done))
                        }
                    }
                    setNegButton(R.string.cancel)
                    show()
                }
            }
            onClick(DataDefinitions.clearCache) {
                context.customAlertDialog().apply {
                    setTitle(R.string.clear_cache)
                    setMessage(R.string.clear_cache)
                    setPosButton(R.string.ok) {
                        clearAppCache()
                    }
                    setNegButton(R.string.cancel)
                    show()
                }
            }
            onClick(DataDefinitions.autoBackupInterval) {
                val current = PrefManager.getVal<Int>(PrefName.AutoBackupInterval)
                context.customAlertDialog().apply {
                    setTitle(R.string.auto_backup_interval)
                    singleChoiceItems(intervals, current) { which ->
                        PrefManager.setVal(PrefName.AutoBackupInterval, which)
                        AutoBackupWorker.schedule(context, which)
                        binding.dataSettingsRecyclerView.adapter?.notifyDataSetChanged()
                    }
                    setPosButton(R.string.ok)
                    show()
                }
            }
            onClick(DataDefinitions.autoBackupMaxCopies) {
                val current = PrefManager.getVal<Int>(PrefName.AutoBackupMaxCopies)
                val currentIndex = copyCounts.indexOf(current.toString()).coerceAtLeast(0)
                context.customAlertDialog().apply {
                    setTitle(R.string.auto_backup_max_copies)
                    singleChoiceItems(copyCounts, currentIndex) { which ->
                        val copies = copyCounts[which].toIntOrNull() ?: 3
                        PrefManager.setVal(PrefName.AutoBackupMaxCopies, copies)
                        binding.dataSettingsRecyclerView.adapter?.notifyDataSetChanged()
                    }
                    setPosButton(R.string.ok)
                    show()
                }
            }
            onClick(DataDefinitions.backupNow) {
                StoragePermissions.downloadsPermission(context)
                if (PrefManager.getVal<Boolean>(PrefName.BackupWarningAccepted)) {
                    createBackup()
                } else {
                    context.customAlertDialog().apply {
                        setTitle(R.string.backup_warning_title)
                        setMessage(R.string.backup_warning_message)
                        setPosButton(R.string.backup_warning_continue) {
                            PrefManager.setVal(PrefName.BackupWarningAccepted, true)
                            createBackup()
                        }
                        setNegButton(R.string.cancel)
                        show()
                    }
                }
            }
            onClick(DataDefinitions.restoreBackup) {
                StoragePermissions.downloadsPermission(context)
                openDocumentLauncher.launch(arrayOf("*/*"))
            }
            onClick(DataDefinitions.changeDownloadDirectory) {
                val oldUri = PrefManager.getVal<String>(PrefName.DownloadsDir)
                context.customAlertDialog().apply {
                    setTitle(R.string.change_download_directory)
                    setMessage(R.string.change_download_directory_confirm)
                    setPosButton(R.string.ok) {
                        launcher.registerForCallback { success ->
                            if (success) {
                                toast(getString(R.string.please_wait))
                                val newUri = PrefManager.getVal<String>(PrefName.DownloadsDir)
                                lifecycleScope.launch(Dispatchers.IO) {
                                    Injekt.get<DownloadsManager>().moveDownloadsDir(
                                        context,
                                        Uri.parse(oldUri),
                                        Uri.parse(newUri),
                                    ) { finished, message ->
                                        if (finished) {
                                            toast(getString(R.string.success))
                                            runOnUiThread { updateStorageInfo() }
                                        } else {
                                            toast(message)
                                        }
                                    }
                                }
                            } else {
                                toast(getString(R.string.error))
                            }
                        }
                        launcher.launch()
                    }
                    setNegButton(R.string.cancel)
                    show()
                }
            }
            onClick(DataDefinitions.rebuildDownloadIndex) {
                context.customAlertDialog().apply {
                    setTitle(R.string.rebuild_download_index)
                    setMessage(R.string.rebuild_download_index_msg)
                    setPosButton(R.string.ok) {
                        toast(getString(R.string.please_wait))
                        lifecycleScope.launch(Dispatchers.IO) {
                            val recovered = Injekt.get<DownloadsManager>().rebuildIndexFromDisk()
                            withContext(Dispatchers.Main) {
                                toast(getString(R.string.rebuild_download_index_done, recovered))
                                updateStorageInfo()
                                calculateDownloadStorage()
                            }
                        }
                    }
                    setNegButton(R.string.cancel)
                    show()
                }
            }

            onClick(DataDefinitions.selective) { selectiveBackup() }
            onClick(DataDefinitions.purgeDownloads) { chooseDownloads() }
        }
    }

    private fun chooseDownloads() {
        val types = listOf(MediaType.ANIME, MediaType.MANGA, MediaType.NOVEL)
        val labels = arrayOf(getString(R.string.anime), getString(R.string.manga), getString(R.string.novels))
        val selected = BooleanArray(types.size)
        customAlertDialog().apply {
            setTitle(R.string.settings_delete_downloads)
            multiChoiceItems(labels, selected) { checked -> checked.copyInto(selected) }
            setNegButton(R.string.cancel)
            setPosButton(R.string.ok) {
                val chosen = types.indices.filter { selected[it] }
                if (chosen.isEmpty()) return@setPosButton
                this@SettingsDataActivity.customAlertDialog().apply {
                    setTitle(R.string.settings_delete_downloads)
                    setMessage(R.string.purge_confirm, chosen.joinToString { labels[it] })
                    setNegButton(R.string.cancel)
                    setPosButton(R.string.yes) {
                        val manager = Injekt.get<DownloadsManager>()
                        chosen.forEach { manager.purgeDownloads(types[it]) }
                        updateStorageInfo()
                        calculateDownloadStorage()
                    }
                    show()
                }
            }
            show()
        }
    }

    private fun selectiveBackup() {
        val context = this
        StoragePermissions.downloadsPermission(context)
        val filteredLocations = Location.entries.filter { it.exportable }
        val selectedArray = BooleanArray(filteredLocations.size) { false }
        context.customAlertDialog().apply {
            setTitle(R.string.settings_selective)
            multiChoiceItems(
                filteredLocations.map { it.name }.toTypedArray(),
                selectedArray,
            ) { updatedSelection ->
                for (i in updatedSelection.indices) {
                    selectedArray[i] = updatedSelection[i]
                }
            }
            setPosButton(R.string.button_backup) {
                if (!selectedArray.contains(true)) {
                    toast(R.string.no_location_selected)
                    return@setPosButton
                }
                val selected =
                    filteredLocations.filterIndexed { index, _ -> selectedArray[index] }
                if (selected.contains(Location.Protected)) {
                    passwordAlertDialog(true) { password ->
                        if (password != null) {
                            savePrefsToDownloads(
                                "KiwamiSettings",
                                PrefManager.exportAllPrefs(selected),
                                context,
                                password,
                            )
                        } else {
                            toast(R.string.password_cannot_be_empty)
                        }
                    }
                } else {
                    savePrefsToDownloads(
                        "KiwamiSettings",
                        PrefManager.exportAllPrefs(selected),
                        context,
                        null,
                    )
                }
            }
            setNegButton(R.string.cancel) {}
            show()
        }
    }

    private fun passwordAlertDialog(
        isExporting: Boolean,
        callback: (CharArray?) -> Unit,
    ) {
        val password = CharArray(16).apply { fill('0') }

        val dialogView = DialogUserAgentBinding.inflate(layoutInflater)
        val box = dialogView.userAgentTextBox
        box.hint = getString(R.string.password)
        box.setSingleLine()

        val dialog =
            AlertDialog
                .Builder(this, R.style.MyPopup)
                .setTitle(getString(R.string.enter_password))
                .setView(dialogView.root)
                .setPositiveButton(R.string.ok, null)
                .setNegativeButton(R.string.cancel) { dialog, _ ->
                    password.fill('0')
                    dialog.dismiss()
                    callback(null)
                }.create()

        fun handleOkAction() {
            val editText = dialogView.userAgentTextBox
            if (editText.text?.isNotBlank() == true) {
                val entered = editText.text.toString().trim()
                if (entered.length > password.size) {
                    editText.error = getString(R.string.settings_backup_password_length, password.size)
                    return
                }
                entered.toCharArray(password)
                dialog.dismiss()
                callback(password)
            } else {
                toast(getString(R.string.password_cannot_be_empty))
            }
        }
        box.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                handleOkAction()
                true
            } else {
                false
            }
        }
        dialogView.subtitle.visibility = View.VISIBLE
        if (!isExporting) {
            dialogView.subtitle.text =
                getString(R.string.enter_password_to_decrypt_file)
        }

        dialog.window?.apply {
            setDimAmount(0.8f)
            attributes.windowAnimations = android.R.style.Animation_Dialog
        }
        dialog.show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            handleOkAction()
        }
    }
}
