package com.example.data

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.Settings
import android.util.LruCache
import com.example.model.AppEntry
import com.example.ui.mini.MiniApps
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Loads real installed launchable apps and caches icons with low memory footprint
 * suitable for Android 4.4 KitKat devices (512 MB RAM) as well as modern devices.
 */
class AppRepository(private val context: Context) {

    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val loaderExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val iconExecutor: ExecutorService = Executors.newFixedThreadPool(2)

    private val iconCache: LruCache<String, Drawable> by lazy {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memClassMb = am?.memoryClass ?: 64
        // Cap icon cache to ~40 entries on low-RAM KitKat phones, more on modern devices.
        val maxEntries = (memClassMb / 2).coerceIn(48, 220)
        LruCache<String, Drawable>(maxEntries)
    }

    @Volatile
    private var cachedApps: List<AppEntry> = emptyList()

    fun getCachedApps(): List<AppEntry> = cachedApps

    fun getCachedIcon(componentKey: String): Drawable? = iconCache.get(componentKey)

    fun loadAppsAsync(onLoaded: (List<AppEntry>) -> Unit) {
        loaderExecutor.execute {
            val apps = queryLaunchableApps()
            cachedApps = apps
            mainHandler.post { onLoaded(apps) }
        }
    }

    @Suppress("DEPRECATION")
    private fun queryLaunchableApps(): List<AppEntry> {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveList: List<ResolveInfo> = try {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                pm.queryIntentActivities(intent, 0)
            }
        } catch (_: Exception) {
            emptyList()
        }

        val ownPackage = appContext.packageName
        val collator = Collator.getInstance(Locale.getDefault()).apply {
            strength = Collator.PRIMARY
        }

        val result = ArrayList<AppEntry>(resolveList.size)
        val seenKeys = HashSet<String>(resolveList.size)
        for (info in resolveList) {
            val actInfo = info.activityInfo ?: continue
            val pkg = actInfo.packageName ?: continue
            if (pkg == ownPackage) continue
            val cls = actInfo.name ?: continue
            val key = "$pkg/$cls"
            if (!seenKeys.add(key)) continue
            val label = try {
                info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            } catch (_: Exception) {
                pkg
            }
            val appFlags = actInfo.applicationInfo?.flags ?: 0
            val isSystem = (appFlags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appFlags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            result.add(AppEntry(pkg, cls, label, isSystem))
        }

        // Always include built-in lightweight KitLauncher mini-apps
        for (mini in MiniApps.buildEntries(appContext)) {
            if (seenKeys.add(mini.componentKey)) {
                result.add(mini)
            }
        }

        result.sortWith { a, b -> collator.compare(a.label, b.label) }
        return result
    }

    fun loadIconAsync(entry: AppEntry, targetPx: Int, callback: (Drawable?) -> Unit) {
        val cached = iconCache.get(entry.componentKey)
        if (cached != null) {
            callback(cached)
            return
        }
        iconExecutor.execute {
            val drawable = loadIconBlocking(entry, targetPx)
            if (drawable != null) {
                iconCache.put(entry.componentKey, drawable)
            }
            mainHandler.post { callback(drawable) }
        }
    }

    private fun loadIconBlocking(entry: AppEntry, targetPx: Int): Drawable? {
        val raw = try {
            val cn = ComponentName(entry.packageName, entry.activityName)
            pm.getActivityIcon(cn)
        } catch (_: Exception) {
            try {
                pm.getApplicationIcon(entry.packageName)
            } catch (_: Exception) {
                null
            }
        } ?: return null

        // Downscale oversized icons (modern adaptive icons can be 432x432+) to save RAM on KitKat.
        return normalizeDrawable(raw, targetPx)
    }

    private fun normalizeDrawable(drawable: Drawable, targetPx: Int): Drawable {
        if (targetPx <= 0) return drawable
        return try {
            val size = targetPx.coerceIn(48, 160)
            val rawBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val rawCanvas = Canvas(rawBitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(rawCanvas)

            // Clip ONCE inside cache to crisp rounded square (zero per-frame overhead on KitKat!)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val radius = size * 0.22f
            val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(rawBitmap, 0f, 0f, paint)
            rawBitmap.recycle()

            BitmapDrawable(appContext.resources, out)
        } catch (_: OutOfMemoryError) {
            drawable
        } catch (_: Exception) {
            drawable
        }
    }

    fun clearIconCache() {
        iconCache.evictAll()
    }

    fun launchApp(entry: AppEntry): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(entry.packageName, entry.activityName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return try {
            appContext.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun openAppInfo(entry: AppEntry) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", entry.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        tryStart(intent)
    }

    @Suppress("DEPRECATION")
    fun uninstallApp(entry: AppEntry) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", entry.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        tryStart(intent)
    }

    fun openClockApp(apps: List<AppEntry>) {
        val alarmIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStart(alarmIntent)) return
        val deskClock = apps.firstOrNull {
            it.packageName.contains("deskclock", true) ||
                it.packageName.contains("clock", true) ||
                it.label.contains("час", true)
        }
        if (deskClock != null) launchApp(deskClock)
    }

    fun openMusicApp(apps: List<AppEntry>): Boolean {
        val musicIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_MUSIC)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStart(musicIntent)) return true
        val match = apps.firstOrNull {
            val p = it.packageName
            val l = it.label
            p.contains("music", true) || p.contains("audio", true) || p.contains("spotify", true) ||
                p.contains("poweramp", true) || p.contains("aimp", true) || p.contains("vlc", true) ||
                l.contains("музык", true) || l.contains("плеер", true) || l.contains("audio", true)
        }
        return if (match != null) launchApp(match) else false
    }

    fun openWallpaperPicker() {
        val intent = Intent(Intent.ACTION_SET_WALLPAPER).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        tryStart(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openSystemSettings() {
        tryStart(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openDefaultHomeSettings() {
        if (Build.VERSION.SDK_INT >= 21) {
            val homeSettings = Intent(Settings.ACTION_HOME_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStart(homeSettings)) return
        }
        // Fallback for Android 4.4 KitKat: launch home chooser or system settings
        val chooser = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!tryStart(Intent.createChooser(chooser, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            openSystemSettings()
        }
    }

    @Suppress("DEPRECATION")
    fun isDefaultLauncher(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val resolveInfo = try {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        } catch (_: Exception) {
            null
        }
        return resolveInfo?.activityInfo?.packageName == appContext.packageName
    }

    private fun tryStart(intent: Intent): Boolean = try {
        appContext.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }

    /**
     * Picks up to 4 real installed apps for the classic KitKat dock:
     * Phone, Messages, Browser, Camera (falling back to whatever is installed).
     */
    fun findSmartDockDefaults(apps: List<AppEntry>): List<AppEntry> {
        val picked = ArrayList<AppEntry>(4)
        val used = HashSet<String>()
        val categories = listOf(
            listOf("dialer", "phone", "telecom", "телефон"),
            listOf("mms", "messaging", "messages", "sms", "сообщени"),
            listOf("chrome", "browser", "firefox", "opera", "браузер"),
            listOf("camera", "камер")
        )
        for (keywords in categories) {
            val match = apps.firstOrNull { entry ->
                entry.componentKey !in used && keywords.any { kw ->
                    entry.packageName.contains(kw, true) || entry.label.contains(kw, true)
                }
            }
            if (match != null) {
                picked.add(match)
                used.add(match.componentKey)
            }
        }
        for (entry in apps) {
            if (picked.size >= LauncherPrefs.DOCK_APP_SLOTS) break
            if (!entry.isBuiltinMiniApp && entry.componentKey !in used) {
                picked.add(entry)
                used.add(entry.componentKey)
            }
        }
        return picked
    }

    /**
     * Picks initial real installed apps to populate the Home workspace cleanly on first launch.
     */
    fun findSmartHomeDefaults(apps: List<AppEntry>, excludeKeys: Set<String>, limit: Int): List<AppEntry> {
        val priorityKeywords = listOf(
            "settings", "настройк",
            "gallery", "photos", "галере", "фото",
            "play", "vending", "store", "маркет",
            "clock", "deskclock", "час",
            "calendar", "календар",
            "calc", "калькулят",
            "contacts", "контакт",
            "music", "youtube", "музык",
            "mail", "gmail", "почт",
            "maps", "карт",
            "files", "documents", "файл",
            "notes", "keep", "заметк"
        )
        val result = ArrayList<AppEntry>(limit)
        val used = HashSet<String>(excludeKeys)

        for (kw in priorityKeywords) {
            if (result.size >= limit) break
            val match = apps.firstOrNull { entry ->
                entry.componentKey !in used &&
                    (entry.packageName.contains(kw, true) || entry.label.contains(kw, true))
            }
            if (match != null) {
                result.add(match)
                used.add(match.componentKey)
            }
        }
        for (entry in apps) {
            if (result.size >= limit) break
            if (!entry.isBuiltinMiniApp && entry.componentKey !in used) {
                result.add(entry)
                used.add(entry.componentKey)
            }
        }
        return result
    }

    fun getMemoryUsageMb(): Int {
        val runtime = Runtime.getRuntime()
        val usedBytes = runtime.totalMemory() - runtime.freeMemory()
        return ((usedBytes / (1024L * 1024L)).toInt()).coerceAtLeast(1)
    }

    fun shutdown() {
        loaderExecutor.shutdownNow()
        iconExecutor.shutdownNow()
    }
}
