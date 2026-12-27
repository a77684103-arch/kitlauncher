package com.example.ui

import android.app.Activity
import android.app.ActivityManager
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.ImageView
import com.example.model.AccentTheme
import com.example.model.WallpaperMode
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BatterySnapshot(val percent: Int, val isCharging: Boolean, val tempCelsius: Int?)

data class SystemStats(val cpuMhz: Int?, val cpuCores: Int, val ramUsedPercent: Int)

data class SystemInsets(val top: Int, val bottom: Int, val left: Int, val right: Int)

/**
 * API 19 (KitKat) through API 37 compatibility utilities.
 * Keeps every API > 19 call strictly behind Build.VERSION.SDK_INT guards.
 */
object KitCompat {

    // Balanced soft-lavender tint filter: preserves full icon detail & contrast without clipping to white
    private val violetTintFilter: ColorMatrixColorFilter by lazy {
        val sat = ColorMatrix().apply { setSaturation(0.55f) }
        val tint = ColorMatrix(
            floatArrayOf(
                0.92f, 0f, 0.05f, 0f, 0f,
                0f, 0.84f, 0.04f, 0f, -2f,
                0.08f, 0.04f, 1.00f, 0f, 8f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        sat.postConcat(tint)
        ColorMatrixColorFilter(sat)
    }

    fun applyIconTint(imageView: ImageView, enableVioletTint: Boolean) {
        imageView.colorFilter = if (enableVioletTint) violetTintFilter else null
    }

    fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        ).toInt()

    fun dpF(context: Context, value: Float): Float =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        )

    fun dp(context: Context, value: Int): Int = dp(context, value.toFloat())

    @Suppress("DEPRECATION")
    fun applyTranslucentSystemBars(activity: Activity) {
        val window = activity.window
        when {
            Build.VERSION.SDK_INT >= 30 -> {
                window.statusBarColor = Color.TRANSPARENT
                window.navigationBarColor = Color.TRANSPARENT
                window.setDecorFitsSystemWindows(false)
                window.isNavigationBarContrastEnforced = false
                window.isStatusBarContrastEnforced = false
            }
            Build.VERSION.SDK_INT >= 21 -> {
                window.clearFlags(
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                        WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
                )
                window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                window.statusBarColor = Color.TRANSPARENT
                window.navigationBarColor = Color.TRANSPARENT
                window.decorView.systemUiVisibility =
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                if (Build.VERSION.SDK_INT >= 29) {
                    window.isNavigationBarContrastEnforced = false
                }
            }
            Build.VERSION.SDK_INT >= 19 -> {
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                        WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
                )
            }
        }
    }

    fun observeSystemInsets(root: View, context: Context, onInsets: (SystemInsets) -> Unit) {
        if (Build.VERSION.SDK_INT >= 20) {
            root.setOnApplyWindowInsetsListener { _, insets ->
                val result = if (Build.VERSION.SDK_INT >= 30) {
                    val sys = insets.getInsets(WindowInsets.Type.systemBars())
                    SystemInsets(sys.top, sys.bottom, sys.left, sys.right)
                } else {
                    @Suppress("DEPRECATION")
                    SystemInsets(
                        insets.systemWindowInsetTop,
                        insets.systemWindowInsetBottom,
                        insets.systemWindowInsetLeft,
                        insets.systemWindowInsetRight
                    )
                }
                onInsets(result)
                insets
            }
            root.requestApplyInsets()
        } else {
            onInsets(
                SystemInsets(
                    top = getDimenPx(context, "status_bar_height", dp(context, 25)),
                    bottom = getNavBarHeightApi19(context),
                    left = 0,
                    right = 0
                )
            )
        }
    }

    private fun getNavBarHeightApi19(context: Context): Int {
        val id = context.resources.getIdentifier("config_showNavigationBar", "bool", "android")
        val hasNavBar = id > 0 && context.resources.getBoolean(id)
        return if (hasNavBar) {
            getDimenPx(context, "navigation_bar_height", 0)
        } else {
            0
        }
    }

    private fun getDimenPx(context: Context, name: String, fallback: Int): Int {
        val resId = context.resources.getIdentifier(name, "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else fallback
    }

    @Suppress("DEPRECATION")
    fun setBackgroundCompat(view: View, drawable: Drawable?) {
        if (Build.VERSION.SDK_INT >= 16) {
            view.background = drawable
        } else {
            view.setBackgroundDrawable(drawable)
        }
    }

    fun setElevationCompat(view: View, elevationPx: Float) {
        if (Build.VERSION.SDK_INT >= 21) {
            view.elevation = elevationPx
        }
    }

    fun createRippleOrSelector(
        context: Context,
        normalBackground: Drawable?,
        cornerRadiusDp: Float = 14f,
        highlightColor: Int = 0x38D8B4FE
    ): Drawable {
        val radiusPx = dpF(context, cornerRadiusDp)
        return if (Build.VERSION.SDK_INT >= 21) {
            val mask = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(Color.WHITE)
            }
            RippleDrawable(ColorStateList.valueOf(highlightColor), normalBackground, mask)
        } else {
            val pressed = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(highlightColor)
            }
            StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), pressed)
                addState(intArrayOf(android.R.attr.state_focused), pressed)
                addState(intArrayOf(), normalBackground ?: ColorDrawable(Color.TRANSPARENT))
            }
        }
    }

    fun createRoundRectDrawable(
        fillColor: Int,
        cornerRadiusPx: Float,
        strokeWidthPx: Int = 0,
        strokeColor: Int = Color.TRANSPARENT
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = cornerRadiusPx
        setColor(fillColor)
        if (strokeWidthPx > 0) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }

    /**
     * Reusable rounded-square glass tile backing respecting user corner radius & opacity sliders.
     */
    fun createRoundedIconTile(
        context: Context,
        accentColor: Int,
        cornerRadiusDp: Float = 14f,
        opacityPercent: Int = 60,
        darkGlass: Boolean = true,
        darkSurfaceColor: Int = 0xFF1A102B.toInt()
    ): GradientDrawable {
        val ratio = opacityPercent.coerceIn(0, 100) / 100f
        val topAlpha = (ratio * 0x5E).toInt().coerceIn(0, 255)
        val bottomAlpha = (ratio * 0xB8).toInt().coerceIn(0, 255)
        val strokeAlpha = ((0.25f + ratio * 0.75f) * 0xAA).toInt().coerceIn(0, 255)

        val top = if (darkGlass) withAlpha(accentColor, topAlpha) else withAlpha(Color.WHITE, (ratio * 0x80).toInt())
        val bottom = if (darkGlass) withAlpha(darkSurfaceColor, bottomAlpha) else withAlpha(darkSurfaceColor, (ratio * 0x26).toInt())
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(context, cornerRadiusDp)
            setStroke(dp(context, 1.2f).coerceAtLeast(1), withAlpha(accentColor, strokeAlpha))
        }
    }

    @Suppress("DEPRECATION")
    fun startDragCompat(view: View, dragKey: String) {
        val data = ClipData.newPlainText("kitlauncher_item", dragKey)
        val shadow = View.DragShadowBuilder(view)
        if (Build.VERSION.SDK_INT >= 24) {
            view.startDragAndDrop(data, shadow, dragKey, 0)
        } else {
            view.startDrag(data, shadow, dragKey, 0)
        }
    }

    /**
     * Copies and downscales a user-selected gallery photo ONCE into internal storage
     * (max 1280px, JPEG 86) so old KitKat tablets never OOM and never lose permission.
     */
    fun saveCustomWallpaperFromUri(context: Context, uri: Uri, destFile: File): Boolean {
        return try {
            val cr = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return false

            var sample = 1
            val maxDim = 1280
            while (boundsOpts.outWidth / sample > maxDim || boundsOpts.outHeight / sample > maxDim) {
                sample *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bitmap = cr.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return false

            FileOutputStream(destFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            bitmap.recycle()
            true
        } catch (_: OutOfMemoryError) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun loadCustomWallpaperFile(context: Context, file: File): Drawable? {
        if (!file.exists()) return null
        return try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
                inSampleSize = 1
            }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            BitmapDrawable(context.resources, bmp)
        } catch (_: OutOfMemoryError) {
            try {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                    inSampleSize = 2
                }
                val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
                BitmapDrawable(context.resources, bmp)
            } catch (_: Throwable) {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Applies the chosen launcher wallpaper directly to the Android system via WallpaperManager.
     * Supports Android 7+ (API 24+) Home / Lock / Both flags via [targetFlags], safe sampling,
     * and setStream fallback for older KitKat OEM builds. Must be called on a background thread.
     */
    fun applyWallpaperToSystem(
        context: Context,
        mode: WallpaperMode,
        accentPreset: AccentTheme,
        customFile: File,
        builtinResId: Int,
        targetFlags: Int = 0
    ): Boolean {
        if (mode == WallpaperMode.SYSTEM) return true
        var bmp: Bitmap? = null
        return try {
            val dm = context.resources.displayMetrics
            val maxDim = if (Build.VERSION.SDK_INT >= 24) 1920 else 1280
            val largestScreen = maxOf(dm.widthPixels, dm.heightPixels).coerceAtLeast(1)
            val scale = minOf(1f, maxDim.toFloat() / largestScreen)
            val targetW = (dm.widthPixels * scale).toInt().coerceIn(480, maxDim)
            val targetH = (dm.heightPixels * scale).toInt().coerceIn(480, maxDim)
            val preferredCfg = if (Build.VERSION.SDK_INT >= 23) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565

            bmp = when (mode) {
                WallpaperMode.BUILTIN_KITKAT -> {
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = preferredCfg
                    }
                    BitmapFactory.decodeResource(context.resources, builtinResId, opts)
                }
                WallpaperMode.CUSTOM_GALLERY -> {
                    if (customFile.exists()) {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(customFile.absolutePath, bounds)
                        var sample = 1
                        val maxSrc = maxOf(bounds.outWidth, bounds.outHeight)
                        while (maxSrc / sample > maxDim) sample *= 2
                        val opts = BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inPreferredConfig = preferredCfg
                        }
                        BitmapFactory.decodeFile(customFile.absolutePath, opts)
                    } else {
                        PurpleFacetWallpaperDrawable.renderStaticBitmap(
                            targetW, targetH, accentPreset.color, accentPreset.bgDeep, accentPreset.bgSurface
                        )
                    }
                }
                WallpaperMode.VIOLET_LIGHTNING -> {
                    PurpleFacetWallpaperDrawable.renderStaticBitmap(
                        targetW, targetH, accentPreset.color, accentPreset.bgDeep, accentPreset.bgSurface
                    )
                }
                WallpaperMode.SYSTEM -> null
            } ?: return false

            val wm = WallpaperManager.getInstance(context.applicationContext)
            var applied = false
            try {
                if (Build.VERSION.SDK_INT >= 24 && targetFlags != 0) {
                    wm.setBitmap(bmp, null, true, targetFlags)
                } else {
                    wm.setBitmap(bmp)
                }
                applied = true
            } catch (_: Throwable) {
                applied = false
            }

            // Fallback via JPEG stream for OEM Android 4.4 / vendor builds where setBitmap fails
            if (!applied) {
                val out = java.io.ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                val stream = java.io.ByteArrayInputStream(out.toByteArray())
                if (Build.VERSION.SDK_INT >= 24 && targetFlags != 0) {
                    wm.setStream(stream, null, true, targetFlags)
                } else {
                    wm.setStream(stream)
                }
                applied = true
            }
            applied
        } catch (_: OutOfMemoryError) {
            false
        } catch (_: Throwable) {
            false
        } finally {
            try {
                if (bmp != null && !bmp.isRecycled) bmp.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    /** Creates a small lightweight preview bitmap of the active launcher wallpaper for Settings. */
    fun createWallpaperPreview(
        context: Context,
        mode: WallpaperMode,
        accentPreset: AccentTheme,
        customFile: File,
        builtinResId: Int,
        w: Int,
        h: Int
    ): Bitmap? {
        return try {
            when (mode) {
                WallpaperMode.VIOLET_LIGHTNING -> PurpleFacetWallpaperDrawable.renderStaticBitmap(
                    w, h, accentPreset.color, accentPreset.bgDeep, accentPreset.bgSurface
                )
                WallpaperMode.BUILTIN_KITKAT -> {
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = 4
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    BitmapFactory.decodeResource(context.resources, builtinResId, opts)
                }
                WallpaperMode.CUSTOM_GALLERY -> {
                    if (customFile.exists()) {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(customFile.absolutePath, bounds)
                        var sample = 1
                        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxOf(w, h) * 2) sample *= 2
                        val opts = BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inPreferredConfig = Bitmap.Config.RGB_565
                        }
                        BitmapFactory.decodeFile(customFile.absolutePath, opts)
                    } else {
                        PurpleFacetWallpaperDrawable.renderStaticBitmap(
                            w, h, accentPreset.color, accentPreset.bgDeep, accentPreset.bgSurface
                        )
                    }
                }
                WallpaperMode.SYSTEM -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Fast Material You dominant accent color extractor using a tiny 16x16 bitmap sample.
     * Takes < 1ms on Android 4.4 KitKat and gently boosts vibrancy for crisp UI accents.
     */
    fun extractWallpaperAccentColor(
        context: Context,
        mode: WallpaperMode,
        customFile: File,
        builtinResId: Int
    ): Int? {
        return try {
            val rawBmp: Bitmap = when (mode) {
                WallpaperMode.BUILTIN_KITKAT -> {
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = 16
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    BitmapFactory.decodeResource(context.resources, builtinResId, opts)
                }
                WallpaperMode.CUSTOM_GALLERY -> {
                    if (!customFile.exists()) return null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(customFile.absolutePath, bounds)
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 64) sample *= 2
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    BitmapFactory.decodeFile(customFile.absolutePath, opts)
                }
                WallpaperMode.SYSTEM -> {
                    val d = WallpaperManager.getInstance(context.applicationContext).drawable
                    (d as? BitmapDrawable)?.bitmap
                }
                WallpaperMode.VIOLET_LIGHTNING -> null
            } ?: return null

            val tiny = Bitmap.createScaledBitmap(rawBmp, 16, 16, true)
            val hsv = FloatArray(3)
            var sumSin = 0.0
            var sumCos = 0.0
            var sumSat = 0.0
            var weightSum = 0.0
            for (y in 0 until 16) {
                for (x in 0 until 16) {
                    val px = tiny.getPixel(x, y)
                    Color.colorToHSV(px, hsv)
                    // Favor colorful mid-bright pixels over pure black/white shadows
                    val w = hsv[1] * hsv[2] * (1f - kotlin.math.abs(hsv[2] - 0.55f))
                    if (w > 0.04f) {
                        val rad = Math.toRadians(hsv[0].toDouble())
                        sumSin += kotlin.math.sin(rad) * w
                        sumCos += kotlin.math.cos(rad) * w
                        sumSat += hsv[1] * w
                        weightSum += w
                    }
                }
            }
            if (tiny !== rawBmp) tiny.recycle()
            if (mode != WallpaperMode.SYSTEM && rawBmp.isRecycled.not()) rawBmp.recycle()
            if (weightSum <= 0.001) return null

            var avgHue = Math.toDegrees(kotlin.math.atan2(sumSin, sumCos)).toFloat()
            if (avgHue < 0f) avgHue += 360f
            val avgSat = (sumSat / weightSum).toFloat().coerceIn(0.38f, 0.78f)
            Color.HSVToColor(floatArrayOf(avgHue, avgSat, 0.94f))
        } catch (_: Throwable) {
            null
        }
    }

    fun formatBackupTimestamp(millis: Long): String {
        val locale = Locale("ru", "RU")
        return SimpleDateFormat("d MMM, HH:mm", locale).format(Date(millis))
    }

    fun createCircleDrawable(
        fillColor: Int,
        strokeWidthPx: Int = 0,
        strokeColor: Int = Color.TRANSPARENT
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fillColor)
        if (strokeWidthPx > 0) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }

    fun decodeWallpaperSafe(context: Context, resId: Int): Drawable? {
        return try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
                inSampleSize = 1
            }
            val bitmap = BitmapFactory.decodeResource(context.resources, resId, opts)
                ?: return null
            BitmapDrawable(context.resources, bitmap)
        } catch (_: OutOfMemoryError) {
            try {
                val fallbackOpts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                    inSampleSize = 2
                }
                val bitmap = BitmapFactory.decodeResource(context.resources, resId, fallbackOpts)
                    ?: return null
                BitmapDrawable(context.resources, bitmap)
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun registerReceiverCompat(
        context: Context,
        receiver: BroadcastReceiver,
        filter: IntentFilter,
        exported: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(
                receiver,
                filter,
                if (exported) Context.RECEIVER_EXPORTED else Context.RECEIVER_NOT_EXPORTED
            )
        } else {
            context.registerReceiver(receiver, filter)
        }
    }

    fun thinTypeface(): Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)

    fun regularTypeface(): Typeface = Typeface.create("sans-serif", Typeface.NORMAL)

    fun boldTypeface(): Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    fun formatRussianDateUpper(now: Date = Date()): String {
        val locale = Locale("ru", "RU")
        return SimpleDateFormat("EEEE, d MMMM", locale).format(now).uppercase(locale)
    }

    fun formatClockParts(now: Date = Date(), use24h: Boolean): Pair<String, String> {
        val hourFmt = if (use24h) "HH" else "h"
        val hour = SimpleDateFormat(hourFmt, Locale.getDefault()).format(now)
        val min = SimpleDateFormat("mm", Locale.getDefault()).format(now)
        return hour to min
    }

    fun readBattery(context: Context): BatterySnapshot {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else 100
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempC = if (tempTenths != Int.MIN_VALUE && tempTenths > -100 && tempTenths < 900) {
            tempTenths / 10
        } else {
            null
        }
        return BatterySnapshot(pct, charging, tempC)
    }

    /**
     * Reads REAL system RAM usage and CPU frequency (falls back cleanly to CPU core count
     * when modern Android SELinux blocks /sys cpufreq access).
     */
    fun readSystemStats(context: Context): SystemStats {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val ramPct = if (am != null) {
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            val total = info.totalMem
            if (total > 0L) {
                val used = (total - info.availMem).coerceAtLeast(0L)
                ((used * 100L) / total).toInt().coerceIn(0, 100)
            } else {
                0
            }
        } else {
            0
        }
        val cpuMhz = readCurrentCpuMhz()
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        return SystemStats(cpuMhz, cores, ramPct)
    }

    private fun readCurrentCpuMhz(): Int? {
        return try {
            val file = File("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq")
            if (!file.canRead()) return null
            val raw = file.readText().trim().toLongOrNull() ?: return null
            if (raw <= 0L) null else (raw / 1000L).toInt()
        } catch (_: Throwable) {
            null
        }
    }

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
