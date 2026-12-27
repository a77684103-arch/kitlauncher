package com.example

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import com.example.data.AppRepository
import com.example.data.LauncherPrefs
import com.example.model.AppEntry
import com.example.model.DrawerTab
import com.example.model.DrawerTheme
import com.example.model.FolderData
import com.example.model.WallpaperMode
import com.example.ui.AppDrawerView
import com.example.ui.AppOptionsDialog
import com.example.ui.FolderDialog
import com.example.ui.HomeScreenView
import com.example.ui.KitCompat
import com.example.ui.KitSpring
import com.example.ui.SettingsView
import com.example.ui.SystemInsets
import com.example.ui.mini.MiniAppScreen
import com.example.ui.mini.MiniAppType
import com.example.ui.mini.MiniApps
import com.example.ui.mini.MiniCalcView
import com.example.ui.mini.MiniCalendarView
import com.example.ui.mini.MiniCameraView
import com.example.ui.mini.MiniBrowserView
import com.example.ui.mini.MiniDrawView
import com.example.ui.mini.MiniGalleryView
import com.example.ui.mini.MiniNotesView
import com.example.ui.mini.MiniRecorderView
import com.example.ui.mini.MiniTimerView
import com.example.ui.mini.MiniTorchView

/**
 * KitLauncher MainActivity — 100% pure Android SDK (android.app.Activity),
 * genuinely runnable on Android 4.4 KitKat (API 19) right up to Android 16+ (API 37).
 */
class MainActivity : Activity() {

    private lateinit var prefs: LauncherPrefs
    private lateinit var repo: AppRepository

    private lateinit var rootContainer: FrameLayout
    private lateinit var homeView: HomeScreenView
    private lateinit var drawerView: AppDrawerView
    private lateinit var settingsView: SettingsView
    private lateinit var miniAppHost: FrameLayout
    private var activeMiniView: View? = null
    private var activeMiniScreen: MiniAppScreen? = null
    private var lastInsets = SystemInsets(0, 0, 0, 0)

    private var rawApps: List<AppEntry> = emptyList()
    private var installedApps: List<AppEntry> = emptyList()
    private var systemAliasToMiniKey: Map<String, String> = emptyMap()
    private var miniTypeToSystemApps: Map<MiniAppType, List<AppEntry>> = emptyMap()
    private var isDrawerOpen = false
    private var isSettingsOpen = false
    private var receiversRegistered = false
    private var lastLaunchSourceRect: Rect? = null
    private var lastAdaptiveMode: WallpaperMode? = null

    private val statsHandler = Handler(Looper.getMainLooper())
    private val statsRunnable = object : Runnable {
        override fun run() {
            homeView.updateSystemStats()
            statsHandler.postDelayed(this, STATS_INTERVAL_MS)
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_TIME_TICK,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED -> homeView.updateClock()
                Intent.ACTION_BATTERY_CHANGED -> homeView.updateBattery()
            }
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            repo.clearIconCache()
            reloadApps(showToast = false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        KitCompat.applyTranslucentSystemBars(this)

        prefs = LauncherPrefs(this)
        repo = AppRepository(this)

        rootContainer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        homeView = HomeScreenView(this, prefs, repo).apply {
            onSearchClick = { openDrawer(focusSearch = true) }
            onAllAppsClick = { openDrawer(focusSearch = false) }
            onSettingsClick = { openSettings() }
            onClockClick = {
                if (prefs.replaceSystemApps) {
                    openMiniApp(MiniAppType.TIMER)
                } else {
                    repo.openClockApp(rawApps)
                }
            }
            onMusicClick = {
                if (!repo.openMusicApp(installedApps)) {
                    Toast.makeText(this@MainActivity, R.string.toast_music_missing, Toast.LENGTH_SHORT).show()
                }
            }
            onAppClick = { entry -> launchEntry(entry, null) }
            onAppClickFromView = { entry, sourceView -> launchEntry(entry, sourceView) }
            onAppLongClick = { entry, isDock, slotIdx ->
                showAppOptions(entry, isDock, slotIdx, fromFolderId = null)
            }
            onFolderClick = { folder -> openFolder(folder) }
            onFolderLongClick = { folder -> showFolderOptions(folder) }
            onItemDropped = { srcKey, targetKey -> handleDrop(srcKey, targetKey) }
            onMoveItemToEnd = { srcKey -> handleMoveToEnd(srcKey) }
            onWallpaperLongClick = { showDesktopMenu() }
            onBatchRemoveHome = { keys -> handleBatchRemoveHome(keys) }
            onBatchCreateFolder = { keys -> handleBatchCreateFolder(keys) }
            onBatchUninstall = { keys -> handleBatchUninstall(keys) }
        }

        drawerView = AppDrawerView(this, prefs, repo).apply {
            visibility = View.GONE
            onCloseClick = { closeDrawer() }
            onSettingsClick = { openSettings() }
            onDragProgress = { progress -> homeView.setBackdropBlurProgress(progress) }
            onRefreshClick = {
                repo.clearIconCache()
                reloadApps(showToast = true)
            }
            onAppClick = { entry -> launchEntry(entry, null) }
            onAppLongClick = { entry -> showAppOptions(entry, false, -1, fromFolderId = null) }
        }

        settingsView = SettingsView(this, prefs, repo).apply {
            visibility = View.GONE
            onClose = { closeSettings() }
            onSettingsChanged = {
                applyAllAppearance()
                if (prefs.adaptiveWallpaperColor && lastAdaptiveMode != prefs.wallpaperMode) {
                    refreshAdaptiveWallpaperColor(force = false)
                }
            }
            onAdaptiveColorChanged = { enabled ->
                if (enabled) {
                    refreshAdaptiveWallpaperColor(force = true)
                } else {
                    applyAllAppearance()
                }
            }
            onOpenHiddenApps = {
                closeSettings()
                drawerView.openTab(DrawerTab.HIDDEN)
                openDrawer(focusSearch = false)
            }
            onPickGalleryWallpaper = { launchGalleryPicker() }
            onApplyWallpaperToSystem = { applyCurrentWallpaperToSystem() }
            onSaveLocalBackup = {
                val ok = prefs.saveInternalBackup()
                Toast.makeText(
                    this@MainActivity,
                    if (ok) R.string.toast_backup_saved else R.string.toast_backup_error,
                    Toast.LENGTH_SHORT
                ).show()
                settingsView.rebuild()
            }
            onRestoreLocalBackup = {
                if (prefs.restoreInternalBackup()) {
                    homeView.reloadCustomWallpaper()
                    applyAllAppearance()
                    Toast.makeText(this@MainActivity, R.string.toast_backup_restored, Toast.LENGTH_SHORT).show()
                    settingsView.rebuild()
                } else {
                    Toast.makeText(this@MainActivity, R.string.toast_backup_error, Toast.LENGTH_SHORT).show()
                }
            }
            onExportBackupFile = { launchBackupExport() }
            onImportBackupFile = { launchBackupImport() }
            onResetDefaults = {
                prefs.resetAll()
                repo.clearIconCache()
                homeView.reloadCustomWallpaper()
                applyAllAppearance()
                reloadApps(showToast = false)
                Toast.makeText(this@MainActivity, R.string.toast_reset_done, Toast.LENGTH_SHORT).show()
            }
            onReplaceSystemAppsChanged = { enabled ->
                rebuildVisibleApps()
                bindHome()
                drawerView.bindApps(installedApps)
                Toast.makeText(
                    this@MainActivity,
                    if (enabled) R.string.toast_replace_system_on else R.string.toast_replace_system_off,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        miniAppHost = FrameLayout(this).apply {
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        rootContainer.addView(homeView)
        rootContainer.addView(drawerView)
        rootContainer.addView(settingsView)
        rootContainer.addView(miniAppHost)
        setContentView(rootContainer)

        KitCompat.observeSystemInsets(rootContainer, this) { insets ->
            lastInsets = insets
            homeView.applyInsets(insets)
            drawerView.applyInsets(insets)
            settingsView.applyInsets(insets)
            activeMiniScreen?.applyInsets(insets)
        }

        registerReceivers()
        if (prefs.adaptiveWallpaperColor) {
            refreshAdaptiveWallpaperColor(force = false)
        }
        reloadApps(showToast = false)
    }

    private val pendingUninstallQueue = ArrayDeque<AppEntry>()

    override fun onResume() {
        super.onResume()
        homeView.updateClock()
        homeView.updateBattery()
        homeView.updateSystemStats()
        statsHandler.removeCallbacks(statsRunnable)
        statsHandler.postDelayed(statsRunnable, STATS_INTERVAL_MS)
        if (isSettingsOpen) {
            settingsView.rebuild()
        }
        if (pendingUninstallQueue.isNotEmpty()) {
            val next = pendingUninstallQueue.removeFirst()
            repo.uninstallApp(next)
        }
    }

    override fun onPause() {
        super.onPause()
        statsHandler.removeCallbacks(statsRunnable)
        activeMiniScreen?.onPauseHost()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent?.hasCategory(Intent.CATEGORY_HOME) == true || intent?.action == Intent.ACTION_MAIN) {
            if (activeMiniView != null) closeMiniApp()
            if (isSettingsOpen) closeSettings()
            if (isDrawerOpen) closeDrawer()
            if (homeView.isInMultiSelectMode) homeView.exitMultiSelect()
            homeView.returnToHomePage(animate = true)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            activeMiniScreen != null -> {
                if (activeMiniScreen?.onBack() != true) closeMiniApp()
            }
            isSettingsOpen -> closeSettings()
            isDrawerOpen -> closeDrawer()
            homeView.isInMultiSelectMode -> homeView.exitMultiSelect()
            else -> homeView.returnToHomePage(animate = true)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return

        when (requestCode) {
            REQ_PICK_WALLPAPER -> handlePickedWallpaper(uri)
            REQ_EXPORT_BACKUP -> handleExportBackup(uri)
            REQ_IMPORT_BACKUP -> handleImportBackup(uri)
            REQ_GALLERY_IMPORT -> activeMiniScreen?.onExternalPhotoPicked(uri)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        activeMiniScreen?.onPermissionResult(requestCode, granted)
    }

    override fun onDestroy() {
        super.onDestroy()
        activeMiniScreen?.onRelease()
        activeMiniScreen = null
        activeMiniView = null
        unregisterReceivers()
        homeView.releaseBitmaps()
        repo.shutdown()
    }

    private fun launchGalleryPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_PICK_WALLPAPER)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(Intent.createChooser(fallback, null), REQ_PICK_WALLPAPER)
            } catch (_: Exception) {
                Toast.makeText(this, R.string.toast_wallpaper_error, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun handlePickedWallpaper(uri: Uri) {
        val dest = prefs.getCustomWallpaperFile()
        Thread {
            val ok = KitCompat.saveCustomWallpaperFromUri(this, uri, dest)
            runOnUiThread {
                if (ok) {
                    prefs.wallpaperMode = WallpaperMode.CUSTOM_GALLERY
                    homeView.reloadCustomWallpaper()
                    if (prefs.adaptiveWallpaperColor) refreshAdaptiveWallpaperColor(force = true)
                    if (isSettingsOpen) settingsView.rebuild()
                    val isDark = prefs.drawerTheme != DrawerTheme.LIGHT
                    val themeRes = if (isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
                    AlertDialog.Builder(this, themeRes)
                        .setTitle(R.string.wp_apply_dialog_title)
                        .setItems(arrayOf(
                            getString(R.string.wp_apply_launcher_only),
                            getString(R.string.wp_apply_both)
                        )) { _, which ->
                            if (which == 1) {
                                applyCurrentWallpaperToSystem()
                            } else {
                                Toast.makeText(this, R.string.toast_wallpaper_updated, Toast.LENGTH_SHORT).show()
                            }
                        }
                        .setNegativeButton(R.string.option_cancel) { _, _ ->
                            Toast.makeText(this, R.string.toast_wallpaper_updated, Toast.LENGTH_SHORT).show()
                        }
                        .show()
                } else {
                    Toast.makeText(this, R.string.toast_wallpaper_error, Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private fun showDesktopMenu() {
        val isDark = prefs.drawerTheme != DrawerTheme.LIGHT
        val themeRes = if (isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        val items = arrayOf(
            getString(R.string.desktop_menu_multi_select),
            getString(R.string.desktop_menu_apply_wp),
            getString(R.string.desktop_menu_pick_wp),
            getString(R.string.menu_settings)
        )
        AlertDialog.Builder(this, themeRes)
            .setTitle(R.string.desktop_menu_title)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> homeView.enterMultiSelect(null)
                    1 -> applyCurrentWallpaperToSystem()
                    2 -> launchGalleryPicker()
                    3 -> openSettings()
                }
            }
            .show()
    }

    private fun applyCurrentWallpaperToSystem() {
        val mode = prefs.wallpaperMode
        if (mode == WallpaperMode.SYSTEM) {
            Toast.makeText(this, R.string.toast_wp_already_system, Toast.LENGTH_SHORT).show()
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 24) {
            val isDark = prefs.drawerTheme != DrawerTheme.LIGHT
            val themeRes = if (isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
            AlertDialog.Builder(this, themeRes)
                .setTitle(R.string.wp_target_title)
                .setItems(arrayOf(
                    getString(R.string.wp_target_home),
                    getString(R.string.wp_target_lock),
                    getString(R.string.wp_target_both)
                )) { _, which ->
                    val flags = when (which) {
                        0 -> android.app.WallpaperManager.FLAG_SYSTEM
                        1 -> android.app.WallpaperManager.FLAG_LOCK
                        else -> android.app.WallpaperManager.FLAG_SYSTEM or android.app.WallpaperManager.FLAG_LOCK
                    }
                    executeApplyWallpaper(mode, flags)
                }
                .setNegativeButton(R.string.option_cancel, null)
                .show()
        } else {
            executeApplyWallpaper(mode, 0)
        }
    }

    private fun executeApplyWallpaper(mode: WallpaperMode, targetFlags: Int) {
        val preset = prefs.activeTheme
        val customFile = prefs.getCustomWallpaperFile()
        Toast.makeText(this, R.string.wp_applying, Toast.LENGTH_SHORT).show()
        Thread {
            val ok = KitCompat.applyWallpaperToSystem(
                context = this,
                mode = mode,
                accentPreset = preset,
                customFile = customFile,
                builtinResId = R.drawable.img_kitkat_wallpaper,
                targetFlags = targetFlags
            )
            runOnUiThread {
                Toast.makeText(
                    this,
                    if (ok) R.string.toast_wp_applied_system else R.string.toast_wp_apply_error,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }.start()
    }

    private fun launchBackupExport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "kitlauncher_backup.json")
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_EXPORT_BACKUP)
        } catch (_: Exception) {
            // Fall back silently to internal backup when no SAF document provider exists
            val ok = prefs.saveInternalBackup()
            Toast.makeText(
                this,
                if (ok) R.string.toast_backup_saved else R.string.toast_backup_error,
                Toast.LENGTH_SHORT
            ).show()
            settingsView.rebuild()
        }
    }

    private fun handleExportBackup(uri: Uri) {
        try {
            val json = prefs.exportBackupJson()
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            prefs.saveInternalBackup()
            if (isSettingsOpen) settingsView.rebuild()
            Toast.makeText(this, R.string.toast_backup_saved, Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, R.string.toast_backup_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchBackupImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_IMPORT_BACKUP)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.toast_backup_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleImportBackup(uri: Uri) {
        try {
            val text = contentResolver.openInputStream(uri)?.use { inp ->
                inp.bufferedReader(Charsets.UTF_8).readText()
            } ?: ""
            if (text.isNotEmpty() && prefs.importBackupJson(text)) {
                homeView.reloadCustomWallpaper()
                applyAllAppearance()
                if (isSettingsOpen) settingsView.rebuild()
                Toast.makeText(this, R.string.toast_backup_restored, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, R.string.toast_backup_error, Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, R.string.toast_backup_error, Toast.LENGTH_SHORT).show()
        }
    }

    // --- Drag-and-Drop Reorder & Folder Merge ---

    private fun handleDrop(srcKey: String, targetKey: String) {
        if (srcKey == targetKey) return
        val srcIsFolder = FolderData.isFolderKey(srcKey)
        val dstIsFolder = FolderData.isFolderKey(targetKey)

        when {
            !srcIsFolder && dstIsFolder -> {
                val folderId = FolderData.extractId(targetKey)
                prefs.addAppToFolder(folderId, srcKey)
                bindHome()
                Toast.makeText(this, R.string.toast_added_to_folder, Toast.LENGTH_SHORT).show()
            }
            !srcIsFolder && !dstIsFolder -> {
                val isDark = prefs.drawerTheme != DrawerTheme.LIGHT
                val themeRes = if (isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
                val items = arrayOf(
                    getString(R.string.drop_swap),
                    getString(R.string.drop_merge_folder)
                )
                AlertDialog.Builder(this, themeRes)
                    .setTitle(R.string.drop_action_title)
                    .setItems(items) { _, which ->
                        if (which == 0) {
                            if (prefs.swapHomeItems(srcKey, targetKey)) {
                                bindHome()
                                Toast.makeText(this, R.string.toast_swapped, Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            prefs.createFolderFromApps(
                                getString(R.string.folder_default_name),
                                targetKey,
                                srcKey
                            )
                            bindHome()
                            Toast.makeText(this, R.string.toast_folder_created, Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton(R.string.option_cancel, null)
                    .show()
            }
            else -> {
                if (prefs.swapHomeItems(srcKey, targetKey)) {
                    bindHome()
                    Toast.makeText(this, R.string.toast_swapped, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun handleMoveToEnd(srcKey: String) {
        val pins = prefs.getHomePins().toMutableList()
        val idx = pins.indexOf(srcKey)
        if (idx >= 0 && idx < pins.lastIndex) {
            pins.removeAt(idx)
            pins.add(srcKey)
            prefs.saveHomePins(pins)
            bindHome()
            Toast.makeText(this, R.string.toast_swapped, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleBatchRemoveHome(keys: List<String>) {
        val removed = prefs.removeHomePinsBatch(keys)
        homeView.exitMultiSelect()
        bindHome()
        Toast.makeText(this, getString(R.string.multi_removed_fmt, removed), Toast.LENGTH_SHORT).show()
    }

    private fun handleBatchCreateFolder(keys: List<String>) {
        val isDark = prefs.drawerTheme != DrawerTheme.LIGHT
        val themeRes = if (isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        val input = android.widget.EditText(this).apply {
            hint = getString(R.string.multi_folder_name_hint)
            setText(getString(R.string.folder_default_name))
            setSelection(text.length)
            isSingleLine = true
            val pad = KitCompat.dp(this@MainActivity, 14)
            setPadding(pad, pad, pad, pad)
        }
        AlertDialog.Builder(this, themeRes)
            .setTitle(R.string.multi_folder_create_title)
            .setView(input)
            .setPositiveButton(R.string.option_ok) { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty().ifEmpty { getString(R.string.folder_default_name) }
                val folder = prefs.createFolderFromMultipleApps(name, keys)
                homeView.exitMultiSelect()
                bindHome()
                if (folder != null) {
                    Toast.makeText(this, getString(R.string.multi_folder_created_fmt, folder.appKeys.size), Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun handleBatchUninstall(keys: List<String>) {
        val appsByKey = installedApps.associateBy { it.componentKey }
        val resolved = keys.mapNotNull { key ->
            val mapped = systemAliasToMiniKey[key] ?: key
            appsByKey[mapped]
        }.distinctBy { it.packageName }
        val removable = resolved.filter { !it.isSystemApp && !it.isBuiltinMiniApp }
        val skipped = resolved.size - removable.size
        if (removable.isEmpty()) {
            Toast.makeText(this, R.string.multi_uninstall_none, Toast.LENGTH_SHORT).show()
            return
        }
        val msg = if (skipped > 0) {
            "${getString(R.string.multi_uninstall_confirm_fmt, removable.size)}\n${getString(R.string.multi_uninstall_skipped_fmt, skipped)}"
        } else {
            getString(R.string.multi_uninstall_confirm_fmt, removable.size)
        }
        val isDark = prefs.drawerTheme != DrawerTheme.LIGHT
        val themeRes = if (isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        AlertDialog.Builder(this, themeRes)
            .setTitle(R.string.multi_action_uninstall)
            .setMessage(msg)
            .setPositiveButton(R.string.multi_action_uninstall) { _, _ ->
                homeView.exitMultiSelect()
                pendingUninstallQueue.clear()
                pendingUninstallQueue.addAll(removable)
                if (pendingUninstallQueue.isNotEmpty()) {
                    val first = pendingUninstallQueue.removeFirst()
                    repo.uninstallApp(first)
                }
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun maxHomeSlots(): Int = prefs.gridPreset.cols * (prefs.gridPreset.homeRows + 4)

    private fun openFolder(folder: FolderData) {
        val fresh = prefs.getFolder(folder.id) ?: return
        FolderDialog.show(
            context = this,
            folder = fresh,
            allApps = installedApps,
            prefs = prefs,
            repo = repo,
            callbacks = FolderDialog.Callbacks(
                onLaunchApp = { entry -> launchEntry(entry) },
                onRename = { newName ->
                    prefs.renameFolder(fresh.id, newName)
                    bindHome()
                    prefs.getFolder(fresh.id)?.let { openFolder(it) }
                },
                onAddApp = { app ->
                    prefs.addAppToFolder(fresh.id, app.componentKey)
                    bindHome()
                    Toast.makeText(this, R.string.toast_added_to_folder, Toast.LENGTH_SHORT).show()
                    prefs.getFolder(fresh.id)?.let { openFolder(it) }
                },
                onRemoveApp = { app ->
                    val storedKey = findStoredKey(app, fresh.appKeys) ?: app.componentKey
                    prefs.removeAppFromFolder(fresh.id, storedKey, moveBackToHome = true, maxHomeSlots = maxHomeSlots())
                    bindHome()
                    Toast.makeText(this, R.string.toast_removed_from_folder, Toast.LENGTH_SHORT).show()
                },
                onDissolve = {
                    prefs.dissolveFolder(fresh.id, maxHomeSlots())
                    bindHome()
                    Toast.makeText(this, R.string.toast_folder_dissolved, Toast.LENGTH_SHORT).show()
                },
                onAppLongPress = { app ->
                    showAppOptions(app, isFromDock = false, dockSlotIndex = -1, fromFolderId = fresh.id)
                }
            ),
            keyAliases = systemAliasToMiniKey
        )
    }

    private fun showFolderOptions(folder: FolderData) {
        val isDark = prefs.drawerTheme != DrawerTheme.LIGHT
        val themeRes = if (isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        val options = arrayOf(
            getString(R.string.folder_rename),
            getString(R.string.action_move_left),
            getString(R.string.action_move_right),
            getString(R.string.folder_dissolve)
        )
        AlertDialog.Builder(this, themeRes)
            .setTitle(folder.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> FolderDialog.showRenameDialog(this, folder.name, isDark) { newName ->
                        prefs.renameFolder(folder.id, newName)
                        bindHome()
                    }
                    1 -> {
                        if (prefs.moveHomeItem(folder.itemKey, -1)) bindHome()
                    }
                    2 -> {
                        if (prefs.moveHomeItem(folder.itemKey, 1)) bindHome()
                    }
                    3 -> {
                        prefs.dissolveFolder(folder.id, maxHomeSlots())
                        bindHome()
                        Toast.makeText(this, R.string.toast_folder_dissolved, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun showAddToFolderPicker(entry: AppEntry) {
        val folders = prefs.getFolders().values.toList()
        val isDark = prefs.drawerTheme != DrawerTheme.LIGHT
        val themeRes = if (isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        val items = ArrayList<String>(folders.size + 1)
        items.add(getString(R.string.create_new_folder))
        folders.forEach { items.add(it.name) }

        AlertDialog.Builder(this, themeRes)
            .setTitle(R.string.pick_folder)
            .setItems(items.toTypedArray()) { _, which ->
                if (which == 0) {
                    prefs.createFolderFromApps(
                        getString(R.string.folder_default_name),
                        entry.componentKey,
                        entry.componentKey
                    )
                    bindHome()
                    Toast.makeText(this, R.string.toast_folder_created, Toast.LENGTH_SHORT).show()
                } else {
                    val target = folders[which - 1]
                    prefs.addAppToFolder(target.id, entry.componentKey)
                    bindHome()
                    Toast.makeText(this, R.string.toast_added_to_folder, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun registerReceivers() {
        if (receiversRegistered) return
        val sysFilter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        KitCompat.registerReceiverCompat(this, systemReceiver, sysFilter, exported = false)

        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        KitCompat.registerReceiverCompat(this, packageReceiver, pkgFilter, exported = true)
        receiversRegistered = true
    }

    private fun unregisterReceivers() {
        if (!receiversRegistered) return
        try {
            unregisterReceiver(systemReceiver)
        } catch (_: IllegalArgumentException) {
        }
        try {
            unregisterReceiver(packageReceiver)
        } catch (_: IllegalArgumentException) {
        }
        receiversRegistered = false
    }

    private fun reloadApps(showToast: Boolean) {
        repo.loadAppsAsync { apps ->
            rawApps = apps
            ensureSmartDefaults(apps)
            ensureMiniAppsFolder()
            rebuildVisibleApps()
            bindHome()
            drawerView.bindApps(installedApps)
            if (isSettingsOpen) settingsView.rebuild()
            if (showToast) {
                Toast.makeText(this, R.string.toast_refreshed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun bindHome() {
        homeView.bindApps(installedApps, systemAliasToMiniKey)
    }

    private fun rebuildVisibleApps() {
        val byMini = LinkedHashMap<MiniAppType, MutableList<AppEntry>>()
        val aliasMap = HashMap<String, String>()
        val replace = prefs.replaceSystemApps

        val filtered = ArrayList<AppEntry>(rawApps.size)
        for (app in rawApps) {
            val replacedType = MiniApps.findReplacedType(app)
            if (replacedType != null) {
                byMini.getOrPut(replacedType) { ArrayList() }.add(app)
                if (replace) {
                    aliasMap[app.componentKey] = replacedType.componentKey
                    continue
                }
            }
            filtered.add(app)
        }

        installedApps = filtered
        systemAliasToMiniKey = aliasMap
        miniTypeToSystemApps = byMini

        val replacedTitles = byMini.keys
            .sortedBy { it.ordinal }
            .map { getString(it.titleRes) }
        settingsView.setReplacedSummary(replacedTitles.joinToString(", "))
    }

    private fun findStoredKey(entry: AppEntry, keys: Collection<String>): String? {
        if (keys.contains(entry.componentKey)) return entry.componentKey
        if (systemAliasToMiniKey.isEmpty()) return null
        return keys.firstOrNull { systemAliasToMiniKey[it] == entry.componentKey }
    }

    private fun ensureMiniAppsFolder() {
        val allMiniKeys = MiniAppType.values().map { it.componentKey }
        val existingFolders = prefs.getFolders()
        if (!prefs.hasAddedMiniAppsFolder) {
            val alreadyHasMiniFolder = existingFolders.values.any { folder ->
                folder.appKeys.any { it.startsWith("${AppEntry.BUILTIN_MINI_APP_PKG}/") }
            }
            if (!alreadyHasMiniFolder) {
                val id = "kit_utils"
                val folder = FolderData(id, getString(R.string.mini_folder_name), allMiniKeys)
                val updated = existingFolders.toMutableMap()
                updated[id] = folder
                prefs.saveFolders(updated)
                val pins = prefs.getHomePins().toMutableList()
                if (!pins.contains(folder.itemKey)) {
                    pins.add(folder.itemKey)
                    prefs.saveHomePins(pins)
                }
            }
            prefs.hasAddedMiniAppsFolder = true
            prefs.hasAddedMediaMiniApps = true
            prefs.hasAddedBrowserMiniApp = true
            return
        }

        // Upgrade existing users once: add Calendar, Recorder, Gallery, Camera into their mini-apps folder
        if (!prefs.hasAddedMediaMiniApps) {
            val mediaKeys = listOf(
                MiniAppType.CALENDAR.componentKey,
                MiniAppType.RECORDER.componentKey,
                MiniAppType.GALLERY.componentKey,
                MiniAppType.CAMERA.componentKey
            )
            val targetFolder = existingFolders["kit_utils"]
                ?: existingFolders.values.firstOrNull { folder ->
                    folder.appKeys.any { it.startsWith("${AppEntry.BUILTIN_MINI_APP_PKG}/") }
                }
            if (targetFolder != null) {
                val merged = targetFolder.appKeys.toMutableList()
                for (k in mediaKeys) {
                    if (!merged.contains(k)) merged.add(k)
                }
                val updated = existingFolders.toMutableMap()
                updated[targetFolder.id] = targetFolder.copy(appKeys = merged)
                prefs.saveFolders(updated)
            }
            prefs.hasAddedMediaMiniApps = true
        }

        // Remove deprecated built-in File Manager key if present from previous version
        val oldFilesKey = "${AppEntry.BUILTIN_MINI_APP_PKG}/files"
        val foldersBeforeCleanup = prefs.getFolders()
        var cleanedFolders = false
        val cleanedMap = LinkedHashMap<String, FolderData>(foldersBeforeCleanup.size)
        for ((fid, folder) in foldersBeforeCleanup) {
            if (folder.appKeys.contains(oldFilesKey)) {
                cleanedFolders = true
                cleanedMap[fid] = folder.copy(appKeys = folder.appKeys.filter { it != oldFilesKey })
            } else {
                cleanedMap[fid] = folder
            }
        }
        if (cleanedFolders) prefs.saveFolders(cleanedMap)
        val currentPins = prefs.getHomePins()
        if (currentPins.contains(oldFilesKey)) {
            prefs.saveHomePins(currentPins.filter { it != oldFilesKey })
        }

        // Upgrade existing users once: add built-in Browser into their mini-apps folder
        if (!prefs.hasAddedBrowserMiniApp) {
            val foldersNow = prefs.getFolders()
            val targetFolder = foldersNow["kit_utils"]
                ?: foldersNow.values.firstOrNull { folder ->
                    folder.appKeys.any { it.startsWith("${AppEntry.BUILTIN_MINI_APP_PKG}/") }
                }
            if (targetFolder != null) {
                val merged = targetFolder.appKeys.toMutableList()
                val browserKey = MiniAppType.BROWSER.componentKey
                if (!merged.contains(browserKey)) {
                    merged.add(browserKey)
                    val updated = foldersNow.toMutableMap()
                    updated[targetFolder.id] = targetFolder.copy(appKeys = merged)
                    prefs.saveFolders(updated)
                }
            }
            prefs.hasAddedBrowserMiniApp = true
        }
    }

    private fun ensureSmartDefaults(apps: List<AppEntry>) {
        if (prefs.hasInitializedDefaults || apps.isEmpty()) return

        val dockDefaults = repo.findSmartDockDefaults(apps)
        dockDefaults.forEachIndexed { index, entry ->
            prefs.setDockSlot(index, entry.componentKey)
        }
        val dockKeys = dockDefaults.map { it.componentKey }.toSet()
        val maxHomeInitial = prefs.gridPreset.cols * prefs.gridPreset.homeRows
        val homeDefaults = repo.findSmartHomeDefaults(apps, dockKeys, limit = (maxHomeInitial - 1).coerceAtLeast(4))
        prefs.saveHomePins(homeDefaults.map { it.componentKey })

        dockDefaults.forEach { prefs.setFavorite(it.componentKey, true) }
        prefs.hasInitializedDefaults = true
    }

    private fun applyAllAppearance() {
        homeView.applyAppearance()
        bindHome()
        drawerView.applyAppearance()
    }

    private fun refreshAdaptiveWallpaperColor(force: Boolean) {
        val mode = prefs.wallpaperMode
        if (!force && lastAdaptiveMode == mode) return
        lastAdaptiveMode = mode
        val customFile = prefs.getCustomWallpaperFile()
        Thread {
            val extracted = KitCompat.extractWallpaperAccentColor(
                context = this,
                mode = mode,
                customFile = customFile,
                builtinResId = R.drawable.img_kitkat_wallpaper
            )
            runOnUiThread {
                if (extracted != null) {
                    prefs.adaptiveExtractedColor = extracted
                }
                if (prefs.adaptiveWallpaperColor) {
                    applyAllAppearance()
                    if (isSettingsOpen) settingsView.rebuild()
                }
            }
        }.start()
    }

    private fun launchEntry(entry: AppEntry, sourceView: View? = null) {
        val miniType = MiniAppType.fromEntry(entry)
            ?: if (prefs.replaceSystemApps) MiniApps.findReplacedType(entry) else null
        if (miniType != null) {
            val sourceRect = sourceView?.let { v ->
                Rect().also { r ->
                    if (!v.getGlobalVisibleRect(r)) return@let null
                }
            }
            openMiniApp(miniType, sourceRect)
            return
        }
        if (!repo.launchApp(entry)) {
            Toast.makeText(this, R.string.toast_launch_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openMiniApp(type: MiniAppType, sourceRect: Rect? = null) {
        val isFreshLaunch = activeMiniView == null
        if (isFreshLaunch) {
            lastLaunchSourceRect = sourceRect
        }
        activeMiniScreen?.onRelease()
        miniAppHost.removeAllViews()

        val view: View = when (type) {
            MiniAppType.CALC -> MiniCalcView(this, prefs) { closeMiniApp() }
            MiniAppType.NOTES -> MiniNotesView(this, prefs) { closeMiniApp() }
            MiniAppType.TIMER -> MiniTimerView(this, prefs) { closeMiniApp() }
            MiniAppType.TORCH -> MiniTorchView(this, prefs) { closeMiniApp() }
            MiniAppType.DRAW -> MiniDrawView(
                this,
                prefs,
                onClose = { closeMiniApp() },
                onWallpaperSaved = {
                    prefs.wallpaperMode = WallpaperMode.CUSTOM_GALLERY
                    homeView.reloadCustomWallpaper()
                    if (prefs.adaptiveWallpaperColor) refreshAdaptiveWallpaperColor(force = true)
                    if (isSettingsOpen) settingsView.rebuild()
                }
            )
            MiniAppType.CALENDAR -> MiniCalendarView(this, prefs) { closeMiniApp() }
            MiniAppType.RECORDER -> MiniRecorderView(this, prefs) { closeMiniApp() }
            MiniAppType.GALLERY -> MiniGalleryView(
                this,
                prefs,
                onClose = { closeMiniApp() },
                onOpenCamera = { openMiniApp(MiniAppType.CAMERA) },
                onImportPhotoRequest = { launchGalleryImportPicker() },
                onWallpaperSaved = {
                    prefs.wallpaperMode = WallpaperMode.CUSTOM_GALLERY
                    homeView.reloadCustomWallpaper()
                    if (prefs.adaptiveWallpaperColor) refreshAdaptiveWallpaperColor(force = true)
                    if (isSettingsOpen) settingsView.rebuild()
                }
            )
            MiniAppType.CAMERA -> MiniCameraView(
                this,
                prefs,
                onClose = { closeMiniApp() },
                onOpenGallery = { openMiniApp(MiniAppType.GALLERY) }
            )
            MiniAppType.BROWSER -> MiniBrowserView(this, prefs) { closeMiniApp() }
        }
        val screen = view as MiniAppScreen
        screen.applyInsets(lastInsets)
        activeMiniView = view
        activeMiniScreen = screen

        miniAppHost.addView(view)
        if (isFreshLaunch) {
            KitSpring.springLaunchMorph(
                overlay = miniAppHost,
                sourceRect = sourceRect,
                config = prefs.springStiffness,
                onProgress = { progress -> homeView.setBackdropBlurProgress(progress) }
            )
        } else {
            miniAppHost.visibility = View.VISIBLE
            miniAppHost.alpha = 1f
            miniAppHost.scaleX = 1f
            miniAppHost.scaleY = 1f
            miniAppHost.translationX = 0f
            miniAppHost.translationY = 0f
            homeView.setBackdropBlurProgress(1f)
        }
    }

    private fun closeMiniApp() {
        val screen = activeMiniScreen ?: return
        activeMiniScreen = null
        activeMiniView = null
        screen.onRelease()
        val rect = lastLaunchSourceRect

        KitSpring.springCloseMorph(
            overlay = miniAppHost,
            targetRect = rect,
            config = prefs.springStiffness,
            onProgress = { progress -> homeView.setBackdropBlurProgress(progress) },
            onEnd = {
                if (activeMiniView == null) {
                    miniAppHost.removeAllViews()
                    miniAppHost.visibility = View.GONE
                    lastLaunchSourceRect = null
                }
            }
        )
    }

    private fun showAppOptions(
        entry: AppEntry,
        isFromDock: Boolean,
        dockSlotIndex: Int,
        fromFolderId: String?
    ) {
        val homePins = prefs.getHomePins()
        val storedHomeKey = findStoredKey(entry, homePins)
        val isOnHome = storedHomeKey != null && fromFolderId == null && !isFromDock
        val miniType = MiniAppType.fromEntry(entry)
        val originalSysApp = if (prefs.replaceSystemApps && miniType != null) {
            miniTypeToSystemApps[miniType]?.firstOrNull()
        } else null
        AppOptionsDialog.show(
            context = this,
            entry = entry,
            prefs = prefs,
            repo = repo,
            isFromDock = isFromDock,
            dockSlotIndex = dockSlotIndex,
            actions = AppOptionsDialog.Actions(
                onOpen = { launchEntry(entry) },
                onToggleHomePin = {
                    val existingKey = findStoredKey(entry, prefs.getHomePins())
                    if (existingKey != null) {
                        prefs.removeHomePin(existingKey)
                        Toast.makeText(this, R.string.toast_unpinned_home, Toast.LENGTH_SHORT).show()
                    } else {
                        val added = prefs.addHomePin(entry.componentKey, maxHomeSlots())
                        Toast.makeText(
                            this,
                            if (added) R.string.toast_pinned_home else R.string.toast_home_full,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    bindHome()
                },
                onToggleFavorite = {
                    val isFav = prefs.getFavorites().contains(entry.componentKey)
                    prefs.setFavorite(entry.componentKey, !isFav)
                    drawerView.bindApps(installedApps)
                },
                onPinToDock = { slot ->
                    prefs.setDockSlot(slot, entry.componentKey)
                    bindHome()
                    Toast.makeText(this, R.string.toast_pinned_dock, Toast.LENGTH_SHORT).show()
                },
                onAddToFolder = if (fromFolderId == null) {
                    { showAddToFolderPicker(entry) }
                } else null,
                onRemoveFromFolder = if (fromFolderId != null) {
                    {
                        val folderKeys = prefs.getFolder(fromFolderId)?.appKeys ?: emptyList()
                        val keyToRemove = findStoredKey(entry, folderKeys) ?: entry.componentKey
                        prefs.removeAppFromFolder(fromFolderId, keyToRemove, moveBackToHome = true, maxHomeSlots = maxHomeSlots())
                        bindHome()
                        Toast.makeText(this, R.string.toast_removed_from_folder, Toast.LENGTH_SHORT).show()
                    }
                } else null,
                onMoveLeft = if (isOnHome && storedHomeKey != null) {
                    {
                        if (prefs.moveHomeItem(storedHomeKey, -1)) bindHome()
                    }
                } else null,
                onMoveRight = if (isOnHome && storedHomeKey != null) {
                    {
                        if (prefs.moveHomeItem(storedHomeKey, 1)) bindHome()
                    }
                } else null,
                onToggleHidden = {
                    val hidden = prefs.getHiddenApps().contains(entry.componentKey)
                    prefs.setHidden(entry.componentKey, !hidden)
                    drawerView.bindApps(installedApps)
                    Toast.makeText(
                        this,
                        if (hidden) R.string.toast_unhidden else R.string.toast_hidden,
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onAppInfo = { repo.openAppInfo(entry) },
                onUninstall = { repo.uninstallApp(entry) },
                onOpenOriginalSystem = if (originalSysApp != null) {
                    {
                        if (!repo.launchApp(originalSysApp)) {
                            Toast.makeText(this, R.string.toast_launch_error, Toast.LENGTH_SHORT).show()
                        }
                    }
                } else null,
                onMultiSelect = if (isOnHome && storedHomeKey != null) {
                    { homeView.enterMultiSelect(storedHomeKey) }
                } else null
            ),
            isPinnedHomeOverride = storedHomeKey != null
        )
    }

    private fun openDrawer(focusSearch: Boolean) {
        if (!isDrawerOpen) {
            isDrawerOpen = true
            KitSpring.springOpenOverlay(
                overlay = drawerView,
                fromTranslationY = KitCompat.dpF(this, 72f),
                config = prefs.springStiffness,
                onProgress = { progress -> homeView.setBackdropBlurProgress(progress) },
                onEnd = {
                    if (isDrawerOpen && focusSearch) drawerView.focusSearch()
                }
            )
        } else if (focusSearch) {
            drawerView.focusSearch()
        }
    }

    private fun closeDrawer() {
        if (!isDrawerOpen) return
        isDrawerOpen = false
        drawerView.hideKeyboard()
        KitSpring.springCloseOverlay(
            overlay = drawerView,
            toTranslationY = KitCompat.dpF(this, 64f),
            config = prefs.springStiffness,
            onProgress = { progress -> homeView.setBackdropBlurProgress(progress) },
            onEnd = {
                if (!isDrawerOpen) {
                    drawerView.visibility = View.GONE
                    drawerView.clearSearch()
                }
            }
        )
    }

    private fun openSettings() {
        if (isSettingsOpen) return
        isSettingsOpen = true
        settingsView.rebuild()
        KitSpring.springOpenOverlay(
            overlay = settingsView,
            fromTranslationY = KitCompat.dpF(this, 44f),
            config = prefs.springStiffness,
            onProgress = { progress -> homeView.setBackdropBlurProgress(progress * 0.85f) }
        )
    }

    private fun closeSettings() {
        if (!isSettingsOpen) return
        isSettingsOpen = false
        KitSpring.springCloseOverlay(
            overlay = settingsView,
            toTranslationY = KitCompat.dpF(this, 36f),
            config = prefs.springStiffness,
            onProgress = { progress -> homeView.setBackdropBlurProgress(progress * 0.85f) },
            onEnd = {
                if (!isSettingsOpen) {
                    settingsView.visibility = View.GONE
                }
            }
        )
    }

    private fun launchGalleryImportPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_GALLERY_IMPORT)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(Intent.createChooser(fallback, null), REQ_GALLERY_IMPORT)
            } catch (_: Exception) {
                Toast.makeText(this, R.string.mini_gal_import_err, Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        private const val STATS_INTERVAL_MS = 4000L
        private const val REQ_PICK_WALLPAPER = 1001
        private const val REQ_EXPORT_BACKUP = 1002
        private const val REQ_IMPORT_BACKUP = 1003
        private const val REQ_GALLERY_IMPORT = 1004
    }
}
