package com.example.ui.mini

import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.data.LauncherPrefs
import com.example.model.AppEntry
import com.example.model.DrawerTheme
import com.example.ui.KitCompat
import com.example.ui.KitIcon
import com.example.ui.SystemInsets
import com.example.ui.VectorIconDrawable
import java.util.Locale

enum class MiniAppType(val activityKey: String, val titleRes: Int) {
    CALC("calc", R.string.mini_calc_title),
    NOTES("notes", R.string.mini_notes_title),
    TIMER("timer", R.string.mini_timer_title),
    TORCH("torch", R.string.mini_torch_title),
    DRAW("draw", R.string.mini_draw_title),
    CALENDAR("calendar", R.string.mini_calendar_title),
    RECORDER("recorder", R.string.mini_recorder_title),
    GALLERY("gallery", R.string.mini_gallery_title),
    CAMERA("camera", R.string.mini_camera_title),
    BROWSER("browser", R.string.mini_browser_title);

    val componentKey: String
        get() = "${AppEntry.BUILTIN_MINI_APP_PKG}/$activityKey"

    companion object {
        fun fromEntry(entry: AppEntry): MiniAppType? {
            if (!entry.isBuiltinMiniApp) return null
            return values().firstOrNull { it.activityKey == entry.activityName }
        }
    }
}

interface MiniAppScreen {
    fun applyInsets(insets: SystemInsets)
    fun onBack(): Boolean = false
    fun onPauseHost() = Unit
    fun onRelease() = Unit
    fun onPermissionResult(requestCode: Int, granted: Boolean) = Unit
    fun onExternalPhotoPicked(uri: Uri) = Unit
}

data class MiniThemeColors(
    val isDark: Boolean,
    val bg: Int,
    val surface: Int,
    val fg: Int,
    val muted: Int,
    val accent: Int,
    val accentText: Int,
    val divider: Int
)

object MiniApps {

    private val KNOWN_CALC_PACKAGES = setOf(
        "com.android.calculator",
        "com.android.calculator2",
        "com.google.android.calculator",
        "com.sec.android.app.popupcalculator",
        "com.samsung.android.calculator",
        "com.miui.calculator",
        "com.asus.calculator",
        "com.htc.calculator",
        "com.lge.calculator",
        "com.huawei.calculator",
        "org.lineageos.exactcalculator",
        "com.android.bbkcalculator",
        "com.coloros.calculator",
        "com.oneplus.calculator"
    )

    private val KNOWN_TIMER_PACKAGES = setOf(
        "com.android.deskclock",
        "com.google.android.deskclock",
        "com.sec.android.app.clockpackage",
        "com.samsung.android.clock",
        "com.miui.clock",
        "com.asus.deskclock",
        "com.htc.android.worldclock",
        "com.lge.clock",
        "com.huawei.deskclock",
        "com.oneplus.deskclock",
        "com.coloros.alarmclock",
        "com.android.alarmclock"
    )

    private val KNOWN_NOTES_PACKAGES = setOf(
        "com.android.notes",
        "com.google.android.keep",
        "com.sec.android.app.memo",
        "com.samsung.android.app.notes",
        "com.sec.android.app.snote",
        "com.samsung.android.snote",
        "com.miui.notes",
        "com.huawei.notepad",
        "com.asus.memo",
        "com.lge.qmemo",
        "com.oneplus.note",
        "com.coloros.note"
    )

    private val KNOWN_TORCH_PACKAGES = setOf(
        "com.android.torch",
        "com.sec.android.app.flashlight",
        "com.samsung.android.app.flashlight",
        "com.sec.android.app.assistivelight",
        "com.miui.flashlight",
        "com.asus.flashlight",
        "com.huawei.flashlight"
    )

    private val KNOWN_DRAW_PACKAGES = setOf(
        "com.sec.android.app.sdraw",
        "com.samsung.android.app.sketch",
        "com.sonymobile.sketch",
        "com.htc.paint",
        "com.android.paint"
    )

    private val KNOWN_CALENDAR_PACKAGES = setOf(
        "com.android.calendar",
        "com.google.android.calendar",
        "com.sec.android.app.calendar",
        "com.samsung.android.calendar",
        "com.miui.calendar",
        "com.htc.calendar",
        "com.lge.calendar",
        "com.huawei.calendar",
        "com.asus.calendar",
        "com.coloros.calendar",
        "com.oneplus.calendar"
    )

    private val KNOWN_RECORDER_PACKAGES = setOf(
        "com.android.soundrecorder",
        "com.sec.android.app.voicerecorder",
        "com.sec.android.app.voicenote",
        "com.samsung.android.app.voicerecorder",
        "com.google.android.apps.recorder",
        "com.huawei.soundrecorder",
        "com.lge.voicerecorder",
        "com.asus.soundrecorder",
        "com.htc.soundrecorder",
        "com.oneplus.soundrecorder",
        "com.coloros.soundrecorder"
    )

    private val KNOWN_GALLERY_PACKAGES = setOf(
        "com.android.gallery",
        "com.android.gallery3d",
        "com.cooliris.media",
        "com.sec.android.gallery3d",
        "com.google.android.apps.photos",
        "com.miui.gallery",
        "com.huawei.gallery",
        "com.htc.album",
        "com.sonyericsson.album",
        "com.lge.gallery",
        "com.asus.gallery",
        "com.oneplus.gallery",
        "com.coloros.gallery3d"
    )

    private val KNOWN_CAMERA_PACKAGES = setOf(
        "com.android.camera",
        "com.android.camera2",
        "com.google.android.googlecamera",
        "com.sec.android.app.camera",
        "com.samsung.android.camera",
        "com.huawei.camera",
        "com.htc.camera",
        "com.sonyericsson.android.camera",
        "com.lge.camera",
        "com.asus.camera",
        "com.miui.camera",
        "com.motorola.camera",
        "org.lineageos.snap",
        "com.oneplus.camera",
        "com.oppo.camera"
    )

    private val KNOWN_BROWSER_PACKAGES = setOf(
        "com.android.browser",
        "com.sec.android.app.sbrowser",
        "com.android.chrome",
        "com.google.android.browser",
        "com.asus.browser",
        "com.htc.sense.browser",
        "com.huawei.browser",
        "com.mi.globalbrowser",
        "org.lineageos.jelly",
        "com.oppo.browser",
        "com.coloros.browser",
        "com.vivo.browser"
    )

    /**
     * Returns the built-in [MiniAppType] that should replace [entry] when
     * "Заменять системные приложения" is enabled, or null if [entry] should remain untouched.
     */
    fun findReplacedType(entry: AppEntry): MiniAppType? {
        if (entry.isBuiltinMiniApp) return null
        val pkg = entry.packageName.lowercase(Locale.ROOT)
        val lbl = entry.label.trim().lowercase(Locale.ROOT)

        // Exact/known OEM & AOSP system packages (matches even if updated from Play Store)
        if (pkg in KNOWN_CALC_PACKAGES) return MiniAppType.CALC
        if (pkg in KNOWN_TIMER_PACKAGES) return MiniAppType.TIMER
        if (pkg in KNOWN_NOTES_PACKAGES) return MiniAppType.NOTES
        if (pkg in KNOWN_TORCH_PACKAGES) return MiniAppType.TORCH
        if (pkg in KNOWN_DRAW_PACKAGES) return MiniAppType.DRAW
        if (pkg in KNOWN_CALENDAR_PACKAGES) return MiniAppType.CALENDAR
        if (pkg in KNOWN_RECORDER_PACKAGES) return MiniAppType.RECORDER
        if (pkg in KNOWN_GALLERY_PACKAGES) return MiniAppType.GALLERY
        if (pkg in KNOWN_CAMERA_PACKAGES) return MiniAppType.CAMERA
        if (pkg in KNOWN_BROWSER_PACKAGES) return MiniAppType.BROWSER

        if (!entry.isSystemApp) return null

        return when {
            pkg.contains("calc") || lbl.contains("калькулят") || lbl.contains("calculator") ->
                MiniAppType.CALC
            (pkg.contains("clock") && !pkg.contains("overclock")) ||
                pkg.contains("alarm") ||
                lbl == "часы" || lbl == "clock" ||
                lbl.contains("будильник") || lbl.contains("таймер") || lbl.contains("секундомер") ->
                MiniAppType.TIMER
            pkg.contains("memo") || pkg.contains("snote") || pkg.contains("notepad") ||
                pkg.contains(".notes") || pkg.contains(".note") || pkg.contains("keep") ||
                lbl.contains("заметк") || lbl.contains("блокнот") ||
                lbl == "memo" || lbl == "s memo" || lbl == "s note" || lbl == "notes" ->
                MiniAppType.NOTES
            pkg.contains("torch") || pkg.contains("flashlight") || pkg.contains("assistivelight") ||
                lbl.contains("фонарик") || lbl.contains("flashlight") || lbl == "torch" ->
                MiniAppType.TORCH
            pkg.contains("sketch") || pkg.contains("paint") || pkg.contains("sdraw") ||
                lbl.contains("рисовал") || lbl.contains("рисун") || lbl.contains("холст") ||
                lbl == "paint" || lbl == "sketch" ->
                MiniAppType.DRAW
            pkg.contains("calendar") || lbl.contains("календар") || lbl == "calendar" ->
                MiniAppType.CALENDAR
            pkg.contains("voicerecorder") || pkg.contains("soundrecorder") || pkg.contains("voicenote") ||
                lbl.contains("диктофон") || lbl.contains("запись голоса") || lbl == "voice recorder" ->
                MiniAppType.RECORDER
            pkg.contains("gallery") || pkg.contains("album") ||
                lbl.contains("галере") || lbl == "gallery" || lbl == "фото" || lbl == "photos" ->
                MiniAppType.GALLERY
            pkg.contains("camera") || lbl.contains("камер") || lbl == "camera" ->
                MiniAppType.CAMERA
            pkg.contains("browser") || pkg.contains("sbrowser") || pkg.contains("chrome") ||
                lbl == "браузер" || lbl == "интернет" || lbl == "browser" || lbl == "internet" ->
                MiniAppType.BROWSER
            else -> null
        }
    }

    fun buildEntries(context: Context): List<AppEntry> = listOf(
        AppEntry(AppEntry.BUILTIN_MINI_APP_PKG, MiniAppType.CALC.activityKey, context.getString(R.string.mini_calc_title), false),
        AppEntry(AppEntry.BUILTIN_MINI_APP_PKG, MiniAppType.NOTES.activityKey, context.getString(R.string.mini_notes_title), false),
        AppEntry(AppEntry.BUILTIN_MINI_APP_PKG, MiniAppType.TIMER.activityKey, context.getString(R.string.mini_timer_title), false),
        AppEntry(AppEntry.BUILTIN_MINI_APP_PKG, MiniAppType.TORCH.activityKey, context.getString(R.string.mini_torch_title), false),
        AppEntry(AppEntry.BUILTIN_MINI_APP_PKG, MiniAppType.DRAW.activityKey, context.getString(R.string.mini_draw_title), false),
        AppEntry(AppEntry.BUILTIN_MINI_APP_PKG, MiniAppType.CALENDAR.activityKey, context.getString(R.string.mini_calendar_title), false),
        AppEntry(AppEntry.BUILTIN_MINI_APP_PKG, MiniAppType.RECORDER.activityKey, context.getString(R.string.mini_recorder_title), false),
        AppEntry(AppEntry.BUILTIN_MINI_APP_PKG, MiniAppType.GALLERY.activityKey, context.getString(R.string.mini_gallery_title), false),
        AppEntry(AppEntry.BUILTIN_MINI_APP_PKG, MiniAppType.CAMERA.activityKey, context.getString(R.string.mini_camera_title), false),
        AppEntry(AppEntry.BUILTIN_MINI_APP_PKG, MiniAppType.BROWSER.activityKey, context.getString(R.string.mini_browser_title), false)
    )

    fun colors(prefs: LauncherPrefs): MiniThemeColors {
        val theme = prefs.drawerTheme
        val preset = prefs.activeTheme
        val isDark = theme != DrawerTheme.LIGHT
        val bg = when (theme) {
            DrawerTheme.AMOLED -> 0xFF000000.toInt()
            DrawerTheme.DARK -> preset.bgDeep
            DrawerTheme.LIGHT -> 0xFFF4F1FA.toInt()
        }
        val surface = when (theme) {
            DrawerTheme.AMOLED -> 0xFF101016.toInt()
            DrawerTheme.DARK -> preset.bgSurface
            DrawerTheme.LIGHT -> Color.WHITE
        }
        val fg = if (isDark) 0xFFF3E8FF.toInt() else 0xFF1A102B.toInt()
        val muted = if (isDark) 0xB3E2E8F0.toInt() else 0xFF6B5A82.toInt()
        val lum = (0.299 * Color.red(preset.color) + 0.587 * Color.green(preset.color) + 0.114 * Color.blue(preset.color)) / 255.0
        val accentText = if (lum > 0.62) 0xFF0E0718.toInt() else Color.WHITE
        val divider = if (isDark) KitCompat.withAlpha(preset.color, 0x38) else 0x1F000000
        return MiniThemeColors(isDark, bg, surface, fg, muted, preset.color, accentText, divider)
    }

    fun createHeader(
        context: Context,
        title: String,
        c: MiniThemeColors,
        onBack: () -> Unit,
        trailingAction: Pair<KitIcon, () -> Unit>? = null
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 6)
            )
            addView(FrameLayout(context).apply {
                isClickable = true
                isFocusable = true
                contentDescription = context.getString(R.string.cd_close)
                val sz = KitCompat.dp(context, 48)
                layoutParams = LinearLayout.LayoutParams(sz, sz)
                addView(ImageView(context).apply {
                    setImageDrawable(VectorIconDrawable(KitIcon.BACK, c.fg))
                    val iSz = KitCompat.dp(context, 22)
                    layoutParams = FrameLayout.LayoutParams(iSz, iSz, Gravity.CENTER)
                })
                KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 24f))
                setOnClickListener { onBack() }
            })
            addView(TextView(context).apply {
                text = title
                setTextColor(c.fg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                typeface = KitCompat.thinTypeface()
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = KitCompat.dp(context, 6)
                }
            })
            if (trailingAction != null) {
                addView(FrameLayout(context).apply {
                    isClickable = true
                    isFocusable = true
                    contentDescription = title
                    val sz = KitCompat.dp(context, 48)
                    layoutParams = LinearLayout.LayoutParams(sz, sz)
                    addView(ImageView(context).apply {
                        setImageDrawable(VectorIconDrawable(trailingAction.first, c.accent))
                        val iSz = KitCompat.dp(context, 22)
                        layoutParams = FrameLayout.LayoutParams(iSz, iSz, Gravity.CENTER)
                    })
                    KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 24f))
                    setOnClickListener { trailingAction.second() }
                })
            }
        }
    }
}
