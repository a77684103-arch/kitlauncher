package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AccentPreset
import com.example.model.AccentTheme
import com.example.model.ClockStyle
import com.example.model.DrawerTheme
import com.example.model.FolderData
import com.example.model.GridPreset
import com.example.model.IconSizePreset
import com.example.model.IconStyle
import com.example.model.LauncherStyle
import com.example.model.SpringStiffness
import com.example.model.WallpaperMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Lightweight SharedPreferences store with folders, appearance sliders,
 * and JSON backup/restore (100% compatible with API 19 KitKat through API 37).
 */
class LauncherPrefs(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var gridPreset: GridPreset
        get() = GridPreset.fromName(prefs.getString(KEY_GRID, GridPreset.CLASSIC_4X5.name))
        set(value) = prefs.edit().putString(KEY_GRID, value.name).apply()

    var iconSizePreset: IconSizePreset
        get() = IconSizePreset.fromName(prefs.getString(KEY_ICON_SIZE, IconSizePreset.MEDIUM.name))
        set(value) = prefs.edit().putString(KEY_ICON_SIZE, value.name).apply()

    var iconStyle: IconStyle
        get() = IconStyle.fromName(prefs.getString(KEY_ICON_STYLE, IconStyle.KIT_NEON_PACK.name))
        set(value) = prefs.edit().putString(KEY_ICON_STYLE, value.name).apply()

    /** Corner radius of glass icon tiles in dp (0 = square, 14 = rounded square, 28 = circle). */
    var tileCornerRadiusDp: Int
        get() = prefs.getInt(KEY_TILE_RADIUS, 14).coerceIn(0, 28)
        set(value) = prefs.edit().putInt(KEY_TILE_RADIUS, value.coerceIn(0, 28)).apply()

    /** Glass fill opacity of icon tiles in percent (0 = transparent, 100 = dense glass). */
    var tileOpacityPercent: Int
        get() = prefs.getInt(KEY_TILE_OPACITY, 60).coerceIn(0, 100)
        set(value) = prefs.edit().putInt(KEY_TILE_OPACITY, value.coerceIn(0, 100)).apply()

    var showHomeLabels: Boolean
        get() = prefs.getBoolean(KEY_SHOW_LABELS, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_LABELS, value).apply()

    var showSysMonitor: Boolean
        get() = prefs.getBoolean(KEY_SHOW_MONITOR, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_MONITOR, value).apply()

    var use24HourClock: Boolean
        get() = prefs.getBoolean(KEY_CLOCK_24H, true)
        set(value) = prefs.edit().putBoolean(KEY_CLOCK_24H, value).apply()

    var clockStyle: ClockStyle
        get() = ClockStyle.fromName(prefs.getString(KEY_CLOCK_STYLE, ClockStyle.CLASSIC.name))
        set(value) = prefs.edit().putString(KEY_CLOCK_STYLE, value.name).apply()

    var drawerTheme: DrawerTheme
        get() = DrawerTheme.fromName(prefs.getString(KEY_DRAWER_THEME, DrawerTheme.DARK.name))
        set(value) = prefs.edit().putString(KEY_DRAWER_THEME, value.name).apply()

    var wallpaperMode: WallpaperMode
        get() = WallpaperMode.fromName(prefs.getString(KEY_WALLPAPER_MODE, WallpaperMode.VIOLET_LIGHTNING.name))
        set(value) = prefs.edit().putString(KEY_WALLPAPER_MODE, value.name).apply()

    var accentPreset: AccentPreset
        get() = AccentPreset.fromName(prefs.getString(KEY_ACCENT, AccentPreset.VIOLET_GLOW.name))
        set(value) = prefs.edit().putString(KEY_ACCENT, value.name).apply()

    var useCustomAccent: Boolean
        get() = prefs.getBoolean(KEY_USE_CUSTOM_ACCENT, false)
        set(value) = prefs.edit().putBoolean(KEY_USE_CUSTOM_ACCENT, value).apply()

    var customAccentColor: Int
        get() = prefs.getInt(KEY_CUSTOM_ACCENT_COLOR, AccentPreset.VIOLET_GLOW.color) or 0xFF000000.toInt()
        set(value) = prefs.edit().putInt(KEY_CUSTOM_ACCENT_COLOR, value or 0xFF000000.toInt()).apply()

    var launcherStyle: LauncherStyle
        get() = LauncherStyle.fromName(prefs.getString(KEY_LAUNCHER_STYLE, LauncherStyle.N1X_GLASS.name))
        set(value) {
            prefs.edit().putString(KEY_LAUNCHER_STYLE, value.name).apply()
            // Keep DrawerTheme in sync with Pixel Light/Dark/N1x Glass
            drawerTheme = when (value) {
                LauncherStyle.PIXEL_LIGHT -> DrawerTheme.LIGHT
                LauncherStyle.PIXEL_DARK -> DrawerTheme.DARK
                LauncherStyle.N1X_GLASS -> DrawerTheme.DARK
            }
        }

    var springStiffness: SpringStiffness
        get() = SpringStiffness.fromName(prefs.getString(KEY_SPRING_STIFFNESS, SpringStiffness.PIXEL.name))
        set(value) = prefs.edit().putString(KEY_SPRING_STIFFNESS, value.name).apply()

    var adaptiveWallpaperColor: Boolean
        get() = prefs.getBoolean(KEY_ADAPTIVE_WP_COLOR, false)
        set(value) = prefs.edit().putBoolean(KEY_ADAPTIVE_WP_COLOR, value).apply()

    var adaptiveExtractedColor: Int
        get() = prefs.getInt(KEY_ADAPTIVE_EXTRACTED_COLOR, AccentPreset.VIOLET_GLOW.color) or 0xFF000000.toInt()
        set(value) = prefs.edit().putInt(KEY_ADAPTIVE_EXTRACTED_COLOR, value or 0xFF000000.toInt()).apply()

    /** Active accent theme combining manual custom color, Material You wallpaper color, or preset. */
    val activeTheme: AccentTheme
        get() = when {
            useCustomAccent -> AccentTheme.fromCustomColor(customAccentColor)
            adaptiveWallpaperColor -> AccentTheme.fromCustomColor(adaptiveExtractedColor, label = "Обои")
            else -> AccentTheme.fromPreset(accentPreset)
        }

    var sortAscending: Boolean
        get() = prefs.getBoolean(KEY_SORT_ASC, true)
        set(value) = prefs.edit().putBoolean(KEY_SORT_ASC, value).apply()

    var hasInitializedDefaults: Boolean
        get() = prefs.getBoolean(KEY_INITIALIZED, false)
        set(value) = prefs.edit().putBoolean(KEY_INITIALIZED, value).apply()

    var hasAddedMiniAppsFolder: Boolean
        get() = prefs.getBoolean(KEY_MINI_APPS_ADDED, false)
        set(value) = prefs.edit().putBoolean(KEY_MINI_APPS_ADDED, value).apply()

    var replaceSystemApps: Boolean
        get() = prefs.getBoolean(KEY_REPLACE_SYSTEM_APPS, true)
        set(value) = prefs.edit().putBoolean(KEY_REPLACE_SYSTEM_APPS, value).apply()

    var hasAddedMediaMiniApps: Boolean
        get() = prefs.getBoolean(KEY_MEDIA_MINI_ADDED, false)
        set(value) = prefs.edit().putBoolean(KEY_MEDIA_MINI_ADDED, value).apply()

    var hasAddedBrowserMiniApp: Boolean
        get() = prefs.getBoolean(KEY_BROWSER_MINI_ADDED, false)
        set(value) = prefs.edit().putBoolean(KEY_BROWSER_MINI_ADDED, value).apply()

    // --- Built-in KitKeyboard preferences ---

    var kbShowNumberRow: Boolean
        get() = prefs.getBoolean(KEY_KB_NUMBER_ROW, true)
        set(value) = prefs.edit().putBoolean(KEY_KB_NUMBER_ROW, value).apply()

    var kbVibrate: Boolean
        get() = prefs.getBoolean(KEY_KB_VIBRATE, true)
        set(value) = prefs.edit().putBoolean(KEY_KB_VIBRATE, value).apply()

    var kbSound: Boolean
        get() = prefs.getBoolean(KEY_KB_SOUND, false)
        set(value) = prefs.edit().putBoolean(KEY_KB_SOUND, value).apply()

    /** Key height preset index: 0 = compact, 1 = medium, 2 = tall. */
    var kbHeightPreset: Int
        get() = prefs.getInt(KEY_KB_HEIGHT, 1).coerceIn(0, 2)
        set(value) = prefs.edit().putInt(KEY_KB_HEIGHT, value.coerceIn(0, 2)).apply()

    var kbLanguage: String
        get() = prefs.getString(KEY_KB_LANG, "ru") ?: "ru"
        set(value) = prefs.edit().putString(KEY_KB_LANG, value).apply()

    // --- Built-in Mini Notes persistence ---

    fun getNotesJson(): String = prefs.getString(KEY_NOTES_JSON, "[]") ?: "[]"

    fun saveNotesJson(json: String) {
        prefs.edit().putString(KEY_NOTES_JSON, json).apply()
    }

    // --- Built-in Calendar events persistence ---

    fun getCalendarJson(): String = prefs.getString(KEY_CALENDAR_JSON, "{}") ?: "{}"

    fun saveCalendarJson(json: String) {
        prefs.edit().putString(KEY_CALENDAR_JSON, json).apply()
    }

    // --- Built-in Browser bookmarks persistence ---

    fun getBookmarksJson(): String = prefs.getString(KEY_BOOKMARKS_JSON, "") ?: ""

    fun saveBookmarksJson(json: String) {
        prefs.edit().putString(KEY_BOOKMARKS_JSON, json).apply()
    }

    fun getPhotosDir(): File = File(appContext.filesDir, PHOTOS_DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    fun getRecordingsDir(): File = File(appContext.filesDir, RECORDINGS_DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    fun getFavorites(): Set<String> =
        HashSet(prefs.getStringSet(KEY_FAVORITES, emptySet()) ?: emptySet())

    fun setFavorite(componentKey: String, favorite: Boolean) {
        val current = getFavorites().toMutableSet()
        if (favorite) current.add(componentKey) else current.remove(componentKey)
        prefs.edit().putStringSet(KEY_FAVORITES, current).apply()
    }

    fun getHiddenApps(): Set<String> =
        HashSet(prefs.getStringSet(KEY_HIDDEN, emptySet()) ?: emptySet())

    fun setHidden(componentKey: String, hidden: Boolean) {
        val current = getHiddenApps().toMutableSet()
        if (hidden) current.add(componentKey) else current.remove(componentKey)
        prefs.edit().putStringSet(KEY_HIDDEN, current).apply()
    }

    // --- Home Pins (ordered list of app component keys AND "folder:<id>" keys) ---

    fun getHomePins(): List<String> {
        val raw = prefs.getString(KEY_HOME_PINS, "") ?: ""
        if (raw.isEmpty()) return emptyList()
        return raw.split(SEP).filter { it.isNotEmpty() }
    }

    fun saveHomePins(keys: List<String>) {
        prefs.edit().putString(KEY_HOME_PINS, keys.joinToString(SEP)).apply()
    }

    fun addHomePin(itemKey: String, maxSlots: Int): Boolean {
        val list = getHomePins().toMutableList()
        if (list.contains(itemKey)) return true
        if (list.size >= maxSlots) return false
        list.add(itemKey)
        saveHomePins(list)
        return true
    }

    fun removeHomePin(itemKey: String) {
        val list = getHomePins().toMutableList()
        if (list.remove(itemKey)) {
            saveHomePins(list)
        }
    }

    fun swapHomeItems(keyA: String, keyB: String): Boolean {
        if (keyA == keyB) return false
        val list = getHomePins().toMutableList()
        val idxA = list.indexOf(keyA)
        val idxB = list.indexOf(keyB)
        if (idxA < 0 || idxB < 0) return false
        val tmp = list[idxA]
        list[idxA] = list[idxB]
        list[idxB] = tmp
        saveHomePins(list)
        return true
    }

    fun moveHomeItem(itemKey: String, delta: Int): Boolean {
        val list = getHomePins().toMutableList()
        val idx = list.indexOf(itemKey)
        if (idx < 0) return false
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return false
        list.removeAt(idx)
        list.add(target, itemKey)
        saveHomePins(list)
        return true
    }

    // --- Folders persistence (JSON stored in SharedPreferences, API 1+) ---

    fun getFolders(): Map<String, FolderData> {
        val raw = prefs.getString(KEY_FOLDERS_JSON, null) ?: return emptyMap()
        return try {
            val arr = JSONArray(raw)
            val map = LinkedHashMap<String, FolderData>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").ifEmpty { continue }
                val name = obj.optString("name", "Папка")
                val appsArr = obj.optJSONArray("apps") ?: JSONArray()
                val keys = ArrayList<String>(appsArr.length())
                for (j in 0 until appsArr.length()) {
                    val k = appsArr.optString(j, "")
                    if (k.isNotEmpty()) keys.add(k)
                }
                map[id] = FolderData(id, name, keys)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveFolders(map: Map<String, FolderData>) {
        val arr = JSONArray()
        for (folder in map.values) {
            val obj = JSONObject()
            obj.put("id", folder.id)
            obj.put("name", folder.name)
            val appsArr = JSONArray()
            for (k in folder.appKeys) appsArr.put(k)
            obj.put("apps", appsArr)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_FOLDERS_JSON, arr.toString()).apply()
    }

    fun getFolder(folderId: String): FolderData? = getFolders()[folderId]

    fun createFolderFromApps(name: String, firstAppKey: String, secondAppKey: String): FolderData {
        val id = UUID.randomUUID().toString().take(8)
        val keys = ArrayList<String>()
        keys.add(firstAppKey)
        if (secondAppKey != firstAppKey) keys.add(secondAppKey)
        val folder = FolderData(id, name.ifBlank { "Папка" }, keys)

        val folders = getFolders().toMutableMap()
        folders[id] = folder
        saveFolders(folders)

        val pins = getHomePins().toMutableList()
        val targetIndex = pins.indexOf(secondAppKey).takeIf { it >= 0 }
            ?: pins.indexOf(firstAppKey).takeIf { it >= 0 }
        pins.remove(firstAppKey)
        pins.remove(secondAppKey)
        if (targetIndex != null) {
            val safeIdx = targetIndex.coerceIn(0, pins.size)
            pins.add(safeIdx, folder.itemKey)
        } else {
            pins.add(folder.itemKey)
        }
        saveHomePins(pins)
        return folder
    }

    fun createFolderFromMultipleApps(name: String, appKeys: List<String>): FolderData? {
        val unique = appKeys.filter { it.isNotEmpty() && !FolderData.isFolderKey(it) }.distinct()
        if (unique.isEmpty()) return null
        val id = UUID.randomUUID().toString().take(8)
        val folder = FolderData(id, name.trim().ifEmpty { "Папка" }, unique)

        val folders = getFolders().toMutableMap()
        folders[id] = folder
        saveFolders(folders)

        val pins = getHomePins().toMutableList()
        val firstIdx = unique.mapNotNull { key -> pins.indexOf(key).takeIf { it >= 0 } }.minOrNull()
        val uniqueSet = unique.toSet()
        pins.removeAll { it in uniqueSet }
        if (firstIdx != null) {
            pins.add(firstIdx.coerceIn(0, pins.size), folder.itemKey)
        } else {
            pins.add(folder.itemKey)
        }
        saveHomePins(pins)
        return folder
    }

    fun removeHomePinsBatch(itemKeys: Collection<String>): Int {
        if (itemKeys.isEmpty()) return 0
        val toRemove = itemKeys.toSet()
        val pins = getHomePins()
        val filtered = pins.filter { it !in toRemove }
        val removed = pins.size - filtered.size
        if (removed > 0) saveHomePins(filtered)
        return removed
    }

    fun renameFolder(folderId: String, newName: String) {
        val folders = getFolders().toMutableMap()
        val existing = folders[folderId] ?: return
        folders[folderId] = existing.copy(name = newName.trim().ifEmpty { "Папка" })
        saveFolders(folders)
    }

    fun addAppToFolder(folderId: String, appKey: String): Boolean {
        val folders = getFolders().toMutableMap()
        val existing = folders[folderId] ?: return false
        if (existing.appKeys.contains(appKey)) return true
        val updatedKeys = existing.appKeys.toMutableList().apply { add(appKey) }
        folders[folderId] = existing.copy(appKeys = updatedKeys)
        saveFolders(folders)
        // Remove loose duplicate from Home grid if it was sitting outside the folder.
        removeHomePin(appKey)
        return true
    }

    fun removeAppFromFolder(folderId: String, appKey: String, moveBackToHome: Boolean, maxHomeSlots: Int) {
        val folders = getFolders().toMutableMap()
        val existing = folders[folderId] ?: return
        val updatedKeys = existing.appKeys.toMutableList().apply { remove(appKey) }
        if (updatedKeys.isEmpty()) {
            folders.remove(folderId)
            removeHomePin(existing.itemKey)
        } else {
            folders[folderId] = existing.copy(appKeys = updatedKeys)
        }
        saveFolders(folders)
        if (moveBackToHome) {
            addHomePin(appKey, maxHomeSlots)
        }
    }

    fun dissolveFolder(folderId: String, maxHomeSlots: Int) {
        val folders = getFolders().toMutableMap()
        val existing = folders.remove(folderId) ?: return
        saveFolders(folders)

        val pins = getHomePins().toMutableList()
        val idx = pins.indexOf(existing.itemKey)
        if (idx >= 0) {
            pins.removeAt(idx)
            var insertAt = idx
            for (k in existing.appKeys) {
                if (!pins.contains(k) && pins.size < maxHomeSlots) {
                    pins.add(insertAt.coerceIn(0, pins.size), k)
                    insertAt++
                }
            }
        } else {
            for (k in existing.appKeys) {
                if (!pins.contains(k) && pins.size < maxHomeSlots) pins.add(k)
            }
        }
        saveHomePins(pins)
    }

    fun findFolderContainingApp(appKey: String): FolderData? =
        getFolders().values.firstOrNull { it.appKeys.contains(appKey) }

    // --- Dock Slots ---

    fun getDockSlots(): Array<String?> {
        val slots = Array<String?>(DOCK_APP_SLOTS) { null }
        for (i in 0 until DOCK_APP_SLOTS) {
            val value = prefs.getString("$KEY_DOCK_PREFIX$i", null)
            slots[i] = if (value.isNullOrEmpty()) null else value
        }
        return slots
    }

    fun setDockSlot(slotIndex: Int, componentKey: String?) {
        if (slotIndex !in 0 until DOCK_APP_SLOTS) return
        val editor = prefs.edit()
        if (!componentKey.isNullOrEmpty()) {
            for (i in 0 until DOCK_APP_SLOTS) {
                if (i != slotIndex && prefs.getString("$KEY_DOCK_PREFIX$i", null) == componentKey) {
                    editor.remove("$KEY_DOCK_PREFIX$i")
                }
            }
            editor.putString("$KEY_DOCK_PREFIX$slotIndex", componentKey)
        } else {
            editor.remove("$KEY_DOCK_PREFIX$slotIndex")
        }
        editor.apply()
    }

    // --- Layout & Settings Backup / Restore (JSON) ---

    fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("grid", gridPreset.name)
        root.put("iconSize", iconSizePreset.name)
        root.put("iconStyle", iconStyle.name)
        root.put("tileRadius", tileCornerRadiusDp)
        root.put("tileOpacity", tileOpacityPercent)
        root.put("showLabels", showHomeLabels)
        root.put("showMonitor", showSysMonitor)
        root.put("clock24h", use24HourClock)
        root.put("clockStyle", clockStyle.name)
        root.put("drawerTheme", drawerTheme.name)
        root.put("wallpaperMode", wallpaperMode.name)
        root.put("accent", accentPreset.name)
        root.put("useCustomAccent", useCustomAccent)
        root.put("customAccentColor", customAccentColor)
        root.put("launcherStyle", launcherStyle.name)
        root.put("springStiffness", springStiffness.name)
        root.put("adaptiveWallpaperColor", adaptiveWallpaperColor)
        root.put("sortAsc", sortAscending)
        root.put("replaceSystemApps", replaceSystemApps)

        val pinsArr = JSONArray()
        for (k in getHomePins()) pinsArr.put(k)
        root.put("homePins", pinsArr)

        val dockArr = JSONArray()
        for (slot in getDockSlots()) dockArr.put(slot ?: "")
        root.put("dock", dockArr)

        val favArr = JSONArray()
        for (k in getFavorites()) favArr.put(k)
        root.put("favorites", favArr)

        val hidArr = JSONArray()
        for (k in getHiddenApps()) hidArr.put(k)
        root.put("hidden", hidArr)

        val foldersRaw = prefs.getString(KEY_FOLDERS_JSON, "[]") ?: "[]"
        root.put("folders", JSONArray(foldersRaw))
        return root.toString(2)
    }

    fun importBackupJson(jsonText: String): Boolean {
        return try {
            val root = JSONObject(jsonText)
            val editor = prefs.edit()
            editor.putString(KEY_GRID, GridPreset.fromName(root.optString("grid")).name)
            editor.putString(KEY_ICON_SIZE, IconSizePreset.fromName(root.optString("iconSize")).name)
            editor.putString(KEY_ICON_STYLE, IconStyle.fromName(root.optString("iconStyle")).name)
            editor.putInt(KEY_TILE_RADIUS, root.optInt("tileRadius", 14).coerceIn(0, 28))
            editor.putInt(KEY_TILE_OPACITY, root.optInt("tileOpacity", 60).coerceIn(0, 100))
            editor.putBoolean(KEY_SHOW_LABELS, root.optBoolean("showLabels", true))
            editor.putBoolean(KEY_SHOW_MONITOR, root.optBoolean("showMonitor", true))
            editor.putBoolean(KEY_CLOCK_24H, root.optBoolean("clock24h", true))
            editor.putString(KEY_CLOCK_STYLE, ClockStyle.fromName(root.optString("clockStyle")).name)
            editor.putString(KEY_DRAWER_THEME, DrawerTheme.fromName(root.optString("drawerTheme")).name)
            val wpMode = WallpaperMode.fromName(root.optString("wallpaperMode"))
            val customWpExists = getCustomWallpaperFile().exists()
            editor.putString(
                KEY_WALLPAPER_MODE,
                if (wpMode == WallpaperMode.CUSTOM_GALLERY && !customWpExists) WallpaperMode.VIOLET_LIGHTNING.name else wpMode.name
            )
            editor.putString(KEY_ACCENT, AccentPreset.fromName(root.optString("accent")).name)
            editor.putBoolean(KEY_USE_CUSTOM_ACCENT, root.optBoolean("useCustomAccent", false))
            if (root.has("customAccentColor")) {
                editor.putInt(KEY_CUSTOM_ACCENT_COLOR, root.optInt("customAccentColor", AccentPreset.VIOLET_GLOW.color) or 0xFF000000.toInt())
            }
            if (root.has("launcherStyle")) {
                editor.putString(KEY_LAUNCHER_STYLE, LauncherStyle.fromName(root.optString("launcherStyle")).name)
            }
            if (root.has("springStiffness")) {
                editor.putString(KEY_SPRING_STIFFNESS, SpringStiffness.fromName(root.optString("springStiffness")).name)
            }
            editor.putBoolean(KEY_ADAPTIVE_WP_COLOR, root.optBoolean("adaptiveWallpaperColor", false))
            editor.putBoolean(KEY_SORT_ASC, root.optBoolean("sortAsc", true))
            editor.putBoolean(KEY_REPLACE_SYSTEM_APPS, root.optBoolean("replaceSystemApps", true))
            editor.putBoolean(KEY_INITIALIZED, true)

            root.optJSONArray("homePins")?.let { arr ->
                val list = ArrayList<String>(arr.length())
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "")
                    if (v.isNotEmpty()) list.add(v)
                }
                editor.putString(KEY_HOME_PINS, list.joinToString(SEP))
            }

            root.optJSONArray("dock")?.let { arr ->
                for (i in 0 until DOCK_APP_SLOTS) {
                    val v = if (i < arr.length()) arr.optString(i, "") else ""
                    if (v.isNotEmpty()) {
                        editor.putString("$KEY_DOCK_PREFIX$i", v)
                    } else {
                        editor.remove("$KEY_DOCK_PREFIX$i")
                    }
                }
            }

            root.optJSONArray("favorites")?.let { arr ->
                val set = HashSet<String>()
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "")
                    if (v.isNotEmpty()) set.add(v)
                }
                editor.putStringSet(KEY_FAVORITES, set)
            }

            root.optJSONArray("hidden")?.let { arr ->
                val set = HashSet<String>()
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "")
                    if (v.isNotEmpty()) set.add(v)
                }
                editor.putStringSet(KEY_HIDDEN, set)
            }

            root.optJSONArray("folders")?.let { arr ->
                editor.putString(KEY_FOLDERS_JSON, arr.toString())
            }

            editor.apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getInternalBackupFile(): File = File(appContext.filesDir, INTERNAL_BACKUP_NAME)

    fun saveInternalBackup(): Boolean = try {
        getInternalBackupFile().writeText(exportBackupJson(), Charsets.UTF_8)
        true
    } catch (_: Exception) {
        false
    }

    fun restoreInternalBackup(): Boolean {
        val file = getInternalBackupFile()
        if (!file.exists()) return false
        return try {
            importBackupJson(file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            false
        }
    }

    fun getInternalBackupTimestamp(): Long? {
        val file = getInternalBackupFile()
        return if (file.exists() && file.length() > 0L) file.lastModified() else null
    }

    fun getCustomWallpaperFile(): File = File(appContext.filesDir, CUSTOM_WALLPAPER_NAME)

    fun resetAll() {
        prefs.edit().clear().apply()
        val wp = getCustomWallpaperFile()
        if (wp.exists()) wp.delete()
    }

    companion object {
        const val DOCK_APP_SLOTS = 4
        private const val PREFS_NAME = "kitlauncher_prefs"
        private const val INTERNAL_BACKUP_NAME = "layout_backup.json"
        private const val CUSTOM_WALLPAPER_NAME = "custom_wallpaper.jpg"
        private const val PHOTOS_DIR_NAME = "kit_photos"
        private const val RECORDINGS_DIR_NAME = "kit_recordings"
        private const val SEP = "||"

        private const val KEY_GRID = "grid_preset"
        private const val KEY_ICON_SIZE = "icon_size"
        private const val KEY_ICON_STYLE = "icon_style"
        private const val KEY_TILE_RADIUS = "tile_corner_radius"
        private const val KEY_TILE_OPACITY = "tile_opacity_percent"
        private const val KEY_SHOW_LABELS = "show_home_labels"
        private const val KEY_SHOW_MONITOR = "show_sys_monitor"
        private const val KEY_CLOCK_24H = "clock_24h"
        private const val KEY_CLOCK_STYLE = "clock_style"
        private const val KEY_DRAWER_THEME = "drawer_theme"
        private const val KEY_WALLPAPER_MODE = "wallpaper_mode"
        private const val KEY_ACCENT = "accent_preset"
        private const val KEY_USE_CUSTOM_ACCENT = "use_custom_accent"
        private const val KEY_CUSTOM_ACCENT_COLOR = "custom_accent_color"
        private const val KEY_LAUNCHER_STYLE = "launcher_style"
        private const val KEY_SPRING_STIFFNESS = "spring_stiffness"
        private const val KEY_ADAPTIVE_WP_COLOR = "adaptive_wallpaper_color"
        private const val KEY_ADAPTIVE_EXTRACTED_COLOR = "adaptive_extracted_color"
        private const val KEY_SORT_ASC = "sort_asc"
        private const val KEY_INITIALIZED = "initialized_defaults"
        private const val KEY_MINI_APPS_ADDED = "added_mini_apps_folder"
        private const val KEY_MEDIA_MINI_ADDED = "added_media_mini_apps"
        private const val KEY_BROWSER_MINI_ADDED = "added_browser_mini_app"
        private const val KEY_REPLACE_SYSTEM_APPS = "replace_system_apps"
        private const val KEY_NOTES_JSON = "mini_notes_json"
        private const val KEY_CALENDAR_JSON = "mini_calendar_json"
        private const val KEY_BOOKMARKS_JSON = "mini_bookmarks_json"
        private const val KEY_KB_NUMBER_ROW = "kb_show_number_row"
        private const val KEY_KB_VIBRATE = "kb_vibrate"
        private const val KEY_KB_SOUND = "kb_sound"
        private const val KEY_KB_HEIGHT = "kb_height_preset"
        private const val KEY_KB_LANG = "kb_language"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_HIDDEN = "hidden_apps"
        private const val KEY_HOME_PINS = "home_pins"
        private const val KEY_FOLDERS_JSON = "folders_json"
        private const val KEY_DOCK_PREFIX = "dock_slot_"
    }
}
