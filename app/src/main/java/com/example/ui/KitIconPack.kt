package com.example.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.widget.ImageView
import com.example.data.AppRepository
import com.example.model.AppEntry
import com.example.model.IconStyle
import java.util.Locale

enum class PackGlyph {
    PHONE,
    MESSAGES,
    BROWSER,
    CAMERA,
    GALLERY,
    MUSIC,
    VIDEO,
    SETTINGS,
    FILES,
    CALENDAR,
    CLOCK,
    CALCULATOR,
    CONTACTS,
    MAPS,
    STORE,
    MAIL,
    NOTES,
    TERMINAL,
    GAME,
    WEATHER,
    RADIO,
    FLASHLIGHT,
    BRUSH,
    MIC,
    MONOGRAM
}

/**
 * Built-in custom vector icon pack ("KitNeon") for KitLauncher.
 * 100% Canvas-drawn (zero extra APK assets, zero bitmap allocations, infinitely sharp
 * on both low-DPI Android 4.4 KitKat tablets and high-DPI modern phones).
 * Automatically adapts to the user's chosen accent color!
 */
object KitIconPack {

    fun resolveGlyph(entry: AppEntry): PackGlyph {
        val pkg = entry.packageName.lowercase(Locale.ROOT)
        val lbl = entry.label.lowercase(Locale.ROOT)

        fun matches(vararg keys: String): Boolean = keys.any { pkg.contains(it) || lbl.contains(it) }

        return when {
            matches("dialer", "telecom", "incallui", "phone", "телефон", "звонил", "вызов") -> PackGlyph.PHONE
            matches("mms", "messaging", "messages", "sms", "whatsapp", "telegram", "viber", "discord", "сообщени", "чат", "смс") -> PackGlyph.MESSAGES
            matches("chrome", "browser", "firefox", "opera", "yandex", "edge", "brave", "vivaldi", "браузер", "интернет", "safari") -> PackGlyph.BROWSER
            matches("camera", "cam", "opencamera", "gcam", "камер") -> PackGlyph.CAMERA
            matches("gallery", "photos", "quickpic", "album", "image", "галере", "фото", "альбом") -> PackGlyph.GALLERY
            matches("music", "audio", "player", "spotify", "aimp", "poweramp", "sound", "музык", "плеер", "звук", "яндекс.муз") -> PackGlyph.MUSIC
            matches("youtube", "video", "tiktok", "musically", "mxtech", "vlc", "cinema", "kinopoisk", "movie", "twitch", "видео", "ютуб", "тикток", "кино") -> PackGlyph.VIDEO
            matches("settings", "preferences", "setting", "настройк", "параметр") -> PackGlyph.SETTINGS
            matches("file", "explorer", "commander", "documents", "download", "myfiles", "rar", "archive", "файл", "проводник", "загрузк", "диспетчер") -> PackGlyph.FILES
            matches("calendar", "agenda", "planner", "календар", "расписан") -> PackGlyph.CALENDAR
            matches("deskclock", "clock", "alarm", "timer", "stopwatch", "час", "будильник", "таймер") -> PackGlyph.CLOCK
            matches("calc", "calculator", "калькулят") -> PackGlyph.CALCULATOR
            matches("contacts", "people", "addressbook", "контакт", "люди") -> PackGlyph.CONTACTS
            matches("maps", "geo", "navigator", "2gis", "waze", "osmand", "карт", "навигатор") -> PackGlyph.MAPS
            matches("vending", "finsky", "market", "store", "fdroid", "rustore", "apkmirror", "маркет", "магазин", "play") -> PackGlyph.STORE
            matches("gmail", "mail", "email", "outlook", "k9", "почт", "письм") -> PackGlyph.MAIL
            matches("note", "keep", "memo", "notebook", "tasks", "todo", "заметк", "блокнот", "список") -> PackGlyph.NOTES
            matches("term", "shell", "console", "ssh", "adb", "busybox", "терминал", "консол") -> PackGlyph.TERMINAL
            matches("game", "minecraft", "roblox", "steam", "emulator", "ppsspp", "retroarch", "игр") -> PackGlyph.GAME
            matches("weather", "meteo", "forecast", "погод") -> PackGlyph.WEATHER
            matches("radio", "fm", "tuner", "радио") -> PackGlyph.RADIO
            matches("torch", "flashlight", "lamp", "фонар") -> PackGlyph.FLASHLIGHT
            matches("draw", "paint", "sketch", "brush", "canvas", "рисовал", "кисть", "рисун") -> PackGlyph.BRUSH
            matches("recorder", "voicenote", "soundrecorder", "voicerecorder", "диктофон", "микрофон") -> PackGlyph.MIC
            else -> PackGlyph.MONOGRAM
        }
    }

    fun hasCustomGlyph(entry: AppEntry): Boolean = resolveGlyph(entry) != PackGlyph.MONOGRAM

    fun createDrawable(entry: AppEntry, accentColor: Int): Drawable {
        val glyph = resolveGlyph(entry)
        val letter = entry.label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        return PackIconDrawable(glyph, accentColor, letter)
    }

    fun createPreviewDrawable(glyph: PackGlyph, accentColor: Int): Drawable =
        PackIconDrawable(glyph, accentColor, "K")

    /**
     * Binds an app icon honoring [iconStyle]:
     * - KIT_NEON_PACK: uses the custom vector glyph when matched, otherwise cleanly falls back
     *   to the real installed app icon (never a plain letter monogram).
     * - VIOLET_GLASS: real app icon with soft lavender tint filter.
     * - ORIGINAL_ROUNDED: real app icon with original colors.
     */
    fun bindAppIcon(
        entry: AppEntry,
        imageView: ImageView,
        targetPx: Int,
        iconStyle: IconStyle,
        accentColor: Int,
        repo: AppRepository
    ) {
        if (entry.isBuiltinMiniApp || iconStyle == IconStyle.KIT_NEON_PACK) {
            val glyph = resolveGlyph(entry)
            if (glyph != PackGlyph.MONOGRAM) {
                imageView.tag = null
                KitCompat.applyIconTint(imageView, false)
                imageView.setImageDrawable(PackIconDrawable(glyph, accentColor, ""))
                return
            }
        }
        KitCompat.applyIconTint(imageView, iconStyle == IconStyle.VIOLET_GLASS)
        val key = entry.componentKey
        imageView.tag = key
        val cached = repo.getCachedIcon(key)
        if (cached != null) {
            imageView.setImageDrawable(cached)
        } else {
            imageView.setImageDrawable(null)
            repo.loadIconAsync(entry, targetPx) { drawable ->
                if (imageView.tag == key && drawable != null) {
                    imageView.setImageDrawable(drawable)
                }
            }
        }
    }
}

private class PackIconDrawable(
    private val glyph: PackGlyph,
    private val accentColor: Int,
    private val monogram: String
) : Drawable() {

    private val primaryColor = 0xFFF5EBFF.toInt()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = KitCompat.boldTypeface()
        textAlign = Paint.Align.CENTER
    }
    private val path = Path()
    private val rect = RectF()

    private fun accentSoft(alpha: Int): Int = KitCompat.withAlpha(accentColor, alpha)

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val s = minOf(w, h)
        val u = s / 24f

        canvas.save()
        canvas.translate(b.exactCenterX() - 12f * u, b.exactCenterY() - 12f * u)

        strokePaint.color = primaryColor
        strokePaint.strokeWidth = (1.9f * u).coerceAtLeast(1.4f)
        fillPaint.color = primaryColor

        when (glyph) {
            PackGlyph.PHONE -> {
                fillPaint.color = accentSoft(0x40)
                canvas.drawCircle(12f * u, 12f * u, 8.8f * u, fillPaint)
                path.reset()
                path.moveTo(6.8f * u, 5.2f * u)
                path.lineTo(9.8f * u, 5.2f * u)
                path.lineTo(10.8f * u, 8.8f * u)
                path.lineTo(8.9f * u, 10.6f * u)
                path.quadTo(10.2f * u, 13.8f * u, 13.4f * u, 15.1f * u)
                path.lineTo(15.2f * u, 13.2f * u)
                path.lineTo(18.8f * u, 14.2f * u)
                path.lineTo(18.8f * u, 17.2f * u)
                path.cubicTo(18.8f * u, 18.6f * u, 17.6f * u, 19.3f * u, 16.2f * u, 19.0f * u)
                path.cubicTo(9.8f * u, 17.8f * u, 6.2f * u, 14.2f * u, 5.0f * u, 7.8f * u)
                path.cubicTo(4.7f * u, 6.4f * u, 5.4f * u, 5.2f * u, 6.8f * u, 5.2f * u)
                path.close()
                fillPaint.color = primaryColor
                canvas.drawPath(path, fillPaint)
            }
            PackGlyph.MESSAGES -> {
                rect.set(3.8f * u, 5.2f * u, 20.2f * u, 16.6f * u)
                fillPaint.color = primaryColor
                canvas.drawRoundRect(rect, 3.2f * u, 3.2f * u, fillPaint)
                path.reset()
                path.moveTo(7.4f * u, 16.2f * u)
                path.lineTo(6.0f * u, 20.0f * u)
                path.lineTo(11.6f * u, 16.2f * u)
                path.close()
                canvas.drawPath(path, fillPaint)
                strokePaint.color = accentColor
                strokePaint.strokeWidth = (1.7f * u).coerceAtLeast(1.3f)
                canvas.drawLine(7.6f * u, 9.6f * u, 16.4f * u, 9.6f * u, strokePaint)
                canvas.drawLine(7.6f * u, 12.8f * u, 13.4f * u, 12.8f * u, strokePaint)
            }
            PackGlyph.BROWSER -> {
                fillPaint.color = accentSoft(0x45)
                canvas.drawCircle(12f * u, 12f * u, 8.2f * u, fillPaint)
                canvas.drawCircle(12f * u, 12f * u, 8.2f * u, strokePaint)
                rect.set(8.2f * u, 3.8f * u, 15.8f * u, 20.2f * u)
                strokePaint.color = accentColor
                canvas.drawOval(rect, strokePaint)
                strokePaint.color = primaryColor
                canvas.drawLine(4.1f * u, 12f * u, 19.9f * u, 12f * u, strokePaint)
                canvas.drawLine(5.4f * u, 7.6f * u, 18.6f * u, 7.6f * u, strokePaint)
                canvas.drawLine(5.4f * u, 16.4f * u, 18.6f * u, 16.4f * u, strokePaint)
            }
            PackGlyph.CAMERA -> {
                rect.set(3.4f * u, 7.2f * u, 20.6f * u, 18.8f * u)
                fillPaint.color = primaryColor
                canvas.drawRoundRect(rect, 3f * u, 3f * u, fillPaint)
                path.reset()
                path.moveTo(8.2f * u, 7.2f * u)
                path.lineTo(9.6f * u, 4.8f * u)
                path.lineTo(14.4f * u, 4.8f * u)
                path.lineTo(15.8f * u, 7.2f * u)
                path.close()
                canvas.drawPath(path, fillPaint)
                fillPaint.color = 0xFF1A102B.toInt()
                canvas.drawCircle(12f * u, 13.0f * u, 4.1f * u, fillPaint)
                strokePaint.color = accentColor
                strokePaint.strokeWidth = (1.5f * u).coerceAtLeast(1.2f)
                canvas.drawCircle(12f * u, 13.0f * u, 2.7f * u, strokePaint)
                fillPaint.color = accentColor
                canvas.drawCircle(17.6f * u, 10.0f * u, 0.9f * u, fillPaint)
            }
            PackGlyph.GALLERY -> {
                rect.set(3.8f * u, 5.2f * u, 20.2f * u, 18.8f * u)
                fillPaint.color = accentSoft(0x45)
                canvas.drawRoundRect(rect, 2.8f * u, 2.8f * u, fillPaint)
                canvas.drawRoundRect(rect, 2.8f * u, 2.8f * u, strokePaint)
                fillPaint.color = accentColor
                canvas.drawCircle(8.4f * u, 9.6f * u, 1.8f * u, fillPaint)
                path.reset()
                path.moveTo(5.6f * u, 17.2f * u)
                path.lineTo(10.0f * u, 12.2f * u)
                path.lineTo(13.0f * u, 15.2f * u)
                path.lineTo(15.6f * u, 11.4f * u)
                path.lineTo(18.6f * u, 17.2f * u)
                path.close()
                fillPaint.color = primaryColor
                canvas.drawPath(path, fillPaint)
            }
            PackGlyph.MUSIC -> {
                fillPaint.color = accentSoft(0x40)
                canvas.drawCircle(12f * u, 12f * u, 8.8f * u, fillPaint)
                strokePaint.color = primaryColor
                strokePaint.strokeWidth = (2.1f * u).coerceAtLeast(1.5f)
                canvas.drawLine(9.8f * u, 16.4f * u, 9.8f * u, 6.6f * u, strokePaint)
                canvas.drawLine(17.6f * u, 14.6f * u, 17.6f * u, 4.8f * u, strokePaint)
                canvas.drawLine(9.8f * u, 6.6f * u, 17.6f * u, 4.8f * u, strokePaint)
                fillPaint.color = accentColor
                canvas.drawCircle(7.6f * u, 16.8f * u, 2.7f * u, fillPaint)
                canvas.drawCircle(15.4f * u, 15.0f * u, 2.7f * u, fillPaint)
            }
            PackGlyph.VIDEO -> {
                rect.set(3.4f * u, 5.8f * u, 20.6f * u, 18.2f * u)
                fillPaint.color = accentSoft(0x48)
                canvas.drawRoundRect(rect, 3.6f * u, 3.6f * u, fillPaint)
                canvas.drawRoundRect(rect, 3.6f * u, 3.6f * u, strokePaint)
                path.reset()
                path.moveTo(9.8f * u, 8.6f * u)
                path.lineTo(16.2f * u, 12.0f * u)
                path.lineTo(9.8f * u, 15.4f * u)
                path.close()
                fillPaint.color = accentColor
                canvas.drawPath(path, fillPaint)
            }
            PackGlyph.SETTINGS -> {
                // Bold gear teeth silhouette + crisp accent center ring
                for (i in 0 until 8) {
                    canvas.save()
                    canvas.rotate(i * 45f, 12f * u, 12f * u)
                    rect.set(10.2f * u, 3.4f * u, 13.8f * u, 6.8f * u)
                    fillPaint.color = primaryColor
                    canvas.drawRoundRect(rect, 0.9f * u, 0.9f * u, fillPaint)
                    canvas.restore()
                }
                fillPaint.color = primaryColor
                canvas.drawCircle(12f * u, 12f * u, 6.8f * u, fillPaint)
                fillPaint.color = 0xFF1A102B.toInt()
                canvas.drawCircle(12f * u, 12f * u, 3.2f * u, fillPaint)
                strokePaint.color = accentColor
                strokePaint.strokeWidth = (1.5f * u).coerceAtLeast(1.2f)
                canvas.drawCircle(12f * u, 12f * u, 3.2f * u, strokePaint)
            }
            PackGlyph.FILES -> {
                path.reset()
                path.moveTo(3.6f * u, 7.6f * u)
                path.cubicTo(3.6f * u, 6.2f * u, 4.4f * u, 5.4f * u, 5.8f * u, 5.4f * u)
                path.lineTo(9.6f * u, 5.4f * u)
                path.lineTo(11.6f * u, 7.6f * u)
                path.lineTo(18.6f * u, 7.6f * u)
                path.cubicTo(19.8f * u, 7.6f * u, 20.6f * u, 8.4f * u, 20.6f * u, 9.6f * u)
                path.lineTo(20.6f * u, 16.8f * u)
                path.cubicTo(20.6f * u, 18.2f * u, 19.6f * u, 19.0f * u, 18.2f * u, 19.0f * u)
                path.lineTo(5.8f * u, 19.0f * u)
                path.cubicTo(4.4f * u, 19.0f * u, 3.6f * u, 18.2f * u, 3.6f * u, 16.8f * u)
                path.close()
                fillPaint.color = primaryColor
                canvas.drawPath(path, fillPaint)
                rect.set(3.6f * u, 10.0f * u, 20.6f * u, 19.0f * u)
                fillPaint.color = accentSoft(0x70)
                canvas.drawRoundRect(rect, 2.2f * u, 2.2f * u, fillPaint)
            }
            PackGlyph.CALENDAR -> {
                rect.set(4.0f * u, 6.0f * u, 20.0f * u, 19.4f * u)
                fillPaint.color = accentSoft(0x38)
                canvas.drawRoundRect(rect, 2.6f * u, 2.6f * u, fillPaint)
                canvas.drawRoundRect(rect, 2.6f * u, 2.6f * u, strokePaint)
                rect.set(4.0f * u, 6.0f * u, 20.0f * u, 10.2f * u)
                fillPaint.color = accentColor
                canvas.drawRoundRect(rect, 2.0f * u, 2.0f * u, fillPaint)
                canvas.drawLine(8.2f * u, 4.0f * u, 8.2f * u, 7.6f * u, strokePaint)
                canvas.drawLine(15.8f * u, 4.0f * u, 15.8f * u, 7.6f * u, strokePaint)
                fillPaint.color = primaryColor
                for (r in 0..1) {
                    for (c in 0..2) {
                        canvas.drawCircle((8.2f + c * 3.8f) * u, (13.2f + r * 3.2f) * u, 0.95f * u, fillPaint)
                    }
                }
            }
            PackGlyph.CLOCK -> {
                fillPaint.color = accentSoft(0x40)
                canvas.drawCircle(12f * u, 12f * u, 8.4f * u, fillPaint)
                canvas.drawCircle(12f * u, 12f * u, 8.4f * u, strokePaint)
                canvas.drawLine(12f * u, 12f * u, 12f * u, 7.0f * u, strokePaint)
                strokePaint.color = accentColor
                canvas.drawLine(12f * u, 12f * u, 16.0f * u, 13.8f * u, strokePaint)
                fillPaint.color = primaryColor
                canvas.drawCircle(12f * u, 12f * u, 1.3f * u, fillPaint)
            }
            PackGlyph.CALCULATOR -> {
                rect.set(5.2f * u, 3.8f * u, 18.8f * u, 20.2f * u)
                fillPaint.color = accentSoft(0x38)
                canvas.drawRoundRect(rect, 2.6f * u, 2.6f * u, fillPaint)
                canvas.drawRoundRect(rect, 2.6f * u, 2.6f * u, strokePaint)
                rect.set(7.4f * u, 6.0f * u, 16.6f * u, 9.6f * u)
                fillPaint.color = accentColor
                canvas.drawRoundRect(rect, 1.2f * u, 1.2f * u, fillPaint)
                fillPaint.color = primaryColor
                for (r in 0..1) {
                    for (c in 0..2) {
                        canvas.drawCircle((8.6f + c * 3.4f) * u, (12.8f + r * 3.6f) * u, 1.1f * u, fillPaint)
                    }
                }
            }
            PackGlyph.CONTACTS -> {
                fillPaint.color = accentSoft(0x3E)
                canvas.drawCircle(12f * u, 12f * u, 8.8f * u, fillPaint)
                fillPaint.color = primaryColor
                canvas.drawCircle(12f * u, 9.2f * u, 3.5f * u, fillPaint)
                path.reset()
                path.moveTo(5.8f * u, 18.6f * u)
                path.cubicTo(6.4f * u, 14.2f * u, 17.6f * u, 14.2f * u, 18.2f * u, 18.6f * u)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
            PackGlyph.MAPS -> {
                path.reset()
                path.moveTo(12f * u, 20.2f * u)
                path.cubicTo(6.4f * u, 14.6f * u, 5.4f * u, 11.4f * u, 5.4f * u, 9.4f * u)
                path.cubicTo(5.4f * u, 5.8f * u, 8.3f * u, 3.6f * u, 12f * u, 3.6f * u)
                path.cubicTo(15.7f * u, 3.6f * u, 18.6f * u, 5.8f * u, 18.6f * u, 9.4f * u)
                path.cubicTo(18.6f * u, 11.4f * u, 17.6f * u, 14.6f * u, 12f * u, 20.2f * u)
                path.close()
                fillPaint.color = primaryColor
                canvas.drawPath(path, fillPaint)
                fillPaint.color = accentColor
                canvas.drawCircle(12f * u, 9.4f * u, 3.0f * u, fillPaint)
            }
            PackGlyph.STORE -> {
                rect.set(4.4f * u, 7.6f * u, 19.6f * u, 19.4f * u)
                fillPaint.color = primaryColor
                canvas.drawRoundRect(rect, 2.4f * u, 2.4f * u, fillPaint)
                rect.set(8.6f * u, 3.8f * u, 15.4f * u, 10.2f * u)
                strokePaint.color = primaryColor
                canvas.drawArc(rect, 180f, 180f, false, strokePaint)
                path.reset()
                path.moveTo(10.0f * u, 10.8f * u)
                path.lineTo(15.4f * u, 13.6f * u)
                path.lineTo(10.0f * u, 16.4f * u)
                path.close()
                fillPaint.color = accentColor
                canvas.drawPath(path, fillPaint)
            }
            PackGlyph.MAIL -> {
                rect.set(3.6f * u, 6.2f * u, 20.4f * u, 17.8f * u)
                fillPaint.color = accentSoft(0x40)
                canvas.drawRoundRect(rect, 2.4f * u, 2.4f * u, fillPaint)
                canvas.drawRoundRect(rect, 2.4f * u, 2.4f * u, strokePaint)
                path.reset()
                path.moveTo(4.4f * u, 7.4f * u)
                path.lineTo(12f * u, 13.0f * u)
                path.lineTo(19.6f * u, 7.4f * u)
                strokePaint.color = accentColor
                canvas.drawPath(path, strokePaint)
            }
            PackGlyph.NOTES -> {
                rect.set(5.4f * u, 4.0f * u, 18.6f * u, 20.0f * u)
                fillPaint.color = accentSoft(0x38)
                canvas.drawRoundRect(rect, 2.4f * u, 2.4f * u, fillPaint)
                canvas.drawRoundRect(rect, 2.4f * u, 2.4f * u, strokePaint)
                strokePaint.color = accentColor
                canvas.drawLine(8.4f * u, 8.8f * u, 15.6f * u, 8.8f * u, strokePaint)
                strokePaint.color = primaryColor
                canvas.drawLine(8.4f * u, 12.2f * u, 15.6f * u, 12.2f * u, strokePaint)
                canvas.drawLine(8.4f * u, 15.6f * u, 13.0f * u, 15.6f * u, strokePaint)
            }
            PackGlyph.TERMINAL -> {
                rect.set(3.6f * u, 5.2f * u, 20.4f * u, 18.8f * u)
                fillPaint.color = accentSoft(0x36)
                canvas.drawRoundRect(rect, 2.6f * u, 2.6f * u, fillPaint)
                canvas.drawRoundRect(rect, 2.6f * u, 2.6f * u, strokePaint)
                path.reset()
                path.moveTo(7.4f * u, 9.2f * u)
                path.lineTo(10.8f * u, 12.0f * u)
                path.lineTo(7.4f * u, 14.8f * u)
                strokePaint.color = accentColor
                canvas.drawPath(path, strokePaint)
                strokePaint.color = primaryColor
                canvas.drawLine(12.2f * u, 15.0f * u, 16.6f * u, 15.0f * u, strokePaint)
            }
            PackGlyph.GAME -> {
                rect.set(3.4f * u, 7.6f * u, 20.6f * u, 17.6f * u)
                fillPaint.color = accentSoft(0x42)
                canvas.drawRoundRect(rect, 4.6f * u, 4.6f * u, fillPaint)
                canvas.drawRoundRect(rect, 4.6f * u, 4.6f * u, strokePaint)
                canvas.drawLine(8.0f * u, 10.6f * u, 8.0f * u, 14.6f * u, strokePaint)
                canvas.drawLine(6.0f * u, 12.6f * u, 10.0f * u, 12.6f * u, strokePaint)
                fillPaint.color = accentColor
                canvas.drawCircle(15.2f * u, 11.4f * u, 1.1f * u, fillPaint)
                canvas.drawCircle(17.4f * u, 13.6f * u, 1.1f * u, fillPaint)
            }
            PackGlyph.WEATHER -> {
                path.reset()
                path.moveTo(6.8f * u, 15.2f * u)
                path.cubicTo(4.0f * u, 15.2f * u, 3.6f * u, 10.8f * u, 6.8f * u, 10.2f * u)
                path.cubicTo(7.6f * u, 5.8f * u, 13.8f * u, 5.4f * u, 14.8f * u, 9.2f * u)
                path.cubicTo(18.6f * u, 9.0f * u, 19.2f * u, 15.2f * u, 16.0f * u, 15.2f * u)
                path.close()
                fillPaint.color = primaryColor
                canvas.drawPath(path, fillPaint)
                path.reset()
                path.moveTo(12.8f * u, 13.2f * u)
                path.lineTo(10.0f * u, 17.6f * u)
                path.lineTo(12.4f * u, 17.6f * u)
                path.lineTo(11.0f * u, 21.0f * u)
                path.lineTo(15.0f * u, 16.6f * u)
                path.lineTo(12.6f * u, 16.6f * u)
                path.close()
                fillPaint.color = accentColor
                canvas.drawPath(path, fillPaint)
            }
            PackGlyph.RADIO -> {
                rect.set(3.8f * u, 8.2f * u, 20.2f * u, 18.6f * u)
                fillPaint.color = accentSoft(0x40)
                canvas.drawRoundRect(rect, 2.6f * u, 2.6f * u, fillPaint)
                canvas.drawRoundRect(rect, 2.6f * u, 2.6f * u, strokePaint)
                canvas.drawLine(7.0f * u, 8.2f * u, 16.2f * u, 4.6f * u, strokePaint)
                fillPaint.color = accentColor
                canvas.drawCircle(9.0f * u, 13.4f * u, 2.6f * u, fillPaint)
                canvas.drawLine(13.8f * u, 12.0f * u, 17.4f * u, 12.0f * u, strokePaint)
                canvas.drawLine(13.8f * u, 15.0f * u, 17.4f * u, 15.0f * u, strokePaint)
            }
            PackGlyph.FLASHLIGHT -> {
                path.reset()
                path.moveTo(8.2f * u, 4.2f * u)
                path.lineTo(15.8f * u, 4.2f * u)
                path.lineTo(14.2f * u, 9.6f * u)
                path.lineTo(14.2f * u, 19.4f * u)
                path.lineTo(9.8f * u, 19.4f * u)
                path.lineTo(9.8f * u, 9.6f * u)
                path.close()
                fillPaint.color = primaryColor
                canvas.drawPath(path, fillPaint)
                fillPaint.color = accentColor
                canvas.drawCircle(12f * u, 13.2f * u, 1.3f * u, fillPaint)
            }
            PackGlyph.BRUSH -> {
                // Sleek angled paintbrush handle + neon tip
                strokePaint.color = primaryColor
                strokePaint.strokeWidth = (2.6f * u).coerceAtLeast(1.8f)
                canvas.drawLine(18.6f * u, 5.4f * u, 10.6f * u, 13.4f * u, strokePaint)
                path.reset()
                path.moveTo(10.8f * u, 13.2f * u)
                path.cubicTo(7.8f * u, 12.6f * u, 5.6f * u, 14.8f * u, 5.0f * u, 19.0f * u)
                path.cubicTo(9.2f * u, 18.4f * u, 11.4f * u, 16.2f * u, 10.8f * u, 13.2f * u)
                path.close()
                fillPaint.color = accentColor
                canvas.drawPath(path, fillPaint)
                fillPaint.color = primaryColor
                canvas.drawCircle(18.6f * u, 5.4f * u, 1.1f * u, fillPaint)
            }
            PackGlyph.MIC -> {
                // Crisp studio microphone capsule + glowing cradle + stand
                fillPaint.color = accentSoft(0x45)
                rect.set(8.6f * u, 3.6f * u, 15.4f * u, 13.4f * u)
                canvas.drawRoundRect(rect, 3.4f * u, 3.4f * u, fillPaint)
                fillPaint.color = primaryColor
                canvas.drawRoundRect(rect, 3.2f * u, 3.2f * u, fillPaint)
                strokePaint.color = accentColor
                strokePaint.strokeWidth = (1.6f * u).coerceAtLeast(1.2f)
                rect.set(6.2f * u, 7.6f * u, 17.8f * u, 16.0f * u)
                canvas.drawArc(rect, 0f, 180f, false, strokePaint)
                strokePaint.color = primaryColor
                strokePaint.strokeWidth = (1.8f * u).coerceAtLeast(1.3f)
                canvas.drawLine(12f * u, 16.0f * u, 12f * u, 19.6f * u, strokePaint)
                canvas.drawLine(8.6f * u, 19.6f * u, 15.4f * u, 19.6f * u, strokePaint)
                // Grille line
                strokePaint.color = accentColor
                strokePaint.strokeWidth = (1.2f * u).coerceAtLeast(1.0f)
                canvas.drawLine(9.8f * u, 8.2f * u, 14.2f * u, 8.2f * u, strokePaint)
            }
            PackGlyph.MONOGRAM -> {
                fillPaint.color = accentSoft(0x42)
                canvas.drawCircle(12f * u, 12f * u, 8.4f * u, fillPaint)
                strokePaint.color = accentSoft(0xCC)
                strokePaint.strokeWidth = (1.5f * u).coerceAtLeast(1.2f)
                canvas.drawCircle(12f * u, 12f * u, 8.4f * u, strokePaint)
                textPaint.color = primaryColor
                textPaint.textSize = 11.5f * u
                val fm = textPaint.fontMetrics
                val baseline = 12f * u - (fm.ascent + fm.descent) / 2f
                canvas.drawText(monogram, 12f * u, baseline, textPaint)
            }
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
        textPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
        textPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
