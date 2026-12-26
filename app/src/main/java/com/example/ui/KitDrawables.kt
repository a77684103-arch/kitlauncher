package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

enum class KitIcon {
    SEARCH,
    SETTINGS,
    CLOSE,
    SORT,
    WALLPAPER,
    STAR,
    STAR_OUTLINE,
    HOME,
    EYE_OFF,
    EYE_ON,
    INFO,
    TRASH,
    REFRESH,
    CHECK,
    BACK,
    PLUS,
    BOLT,
    PIN,
    MUSIC,
    CLOUD_BOLT
}

/**
 * Pure Canvas-drawn crisp icons compatible with API 1 to API 37.
 * Zero VectorDrawable inflation overhead on Android 4.4 KitKat Dalvik VM.
 */
class VectorIconDrawable(
    private val icon: KitIcon,
    color: Int = Color.WHITE
) : Drawable() {

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    private val path = Path()
    private val rect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val s = minOf(w, h)
        val cx = b.exactCenterX()
        val cy = b.exactCenterY()
        val u = s / 24f
        strokePaint.strokeWidth = (2.0f * u).coerceAtLeast(1.5f)

        canvas.save()
        canvas.translate(cx - 12f * u, cy - 12f * u)

        when (icon) {
            KitIcon.SEARCH -> {
                canvas.drawCircle(10.5f * u, 10.5f * u, 6.2f * u, strokePaint)
                canvas.drawLine(15.2f * u, 15.2f * u, 20f * u, 20f * u, strokePaint)
            }
            KitIcon.SETTINGS -> {
                canvas.drawCircle(12f * u, 12f * u, 3.3f * u, strokePaint)
                canvas.drawCircle(12f * u, 12f * u, 6.6f * u, strokePaint)
                for (i in 0 until 8) {
                    val angle = Math.toRadians(i * 45.0)
                    val x1 = 12f * u + (Math.cos(angle) * 6.8 * u).toFloat()
                    val y1 = 12f * u + (Math.sin(angle) * 6.8 * u).toFloat()
                    val x2 = 12f * u + (Math.cos(angle) * 9.4 * u).toFloat()
                    val y2 = 12f * u + (Math.sin(angle) * 9.4 * u).toFloat()
                    canvas.drawLine(x1, y1, x2, y2, strokePaint)
                }
            }
            KitIcon.CLOSE -> {
                canvas.drawLine(6f * u, 6f * u, 18f * u, 18f * u, strokePaint)
                canvas.drawLine(18f * u, 6f * u, 6f * u, 18f * u, strokePaint)
            }
            KitIcon.BACK -> {
                path.reset()
                path.moveTo(14.5f * u, 5.5f * u)
                path.lineTo(8f * u, 12f * u)
                path.lineTo(14.5f * u, 18.5f * u)
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(8.5f * u, 12f * u, 19.5f * u, 12f * u, strokePaint)
            }
            KitIcon.SORT -> {
                canvas.drawLine(4f * u, 7f * u, 15f * u, 7f * u, strokePaint)
                canvas.drawLine(4f * u, 12f * u, 12f * u, 12f * u, strokePaint)
                canvas.drawLine(4f * u, 17f * u, 9f * u, 17f * u, strokePaint)
                canvas.drawLine(17.5f * u, 6f * u, 17.5f * u, 18f * u, strokePaint)
                path.reset()
                path.moveTo(14.5f * u, 15f * u)
                path.lineTo(17.5f * u, 18.2f * u)
                path.lineTo(20.5f * u, 15f * u)
                canvas.drawPath(path, strokePaint)
            }
            KitIcon.PLUS -> {
                canvas.drawLine(12f * u, 5f * u, 12f * u, 19f * u, strokePaint)
                canvas.drawLine(5f * u, 12f * u, 19f * u, 12f * u, strokePaint)
            }
            KitIcon.CHECK -> {
                path.reset()
                path.moveTo(5f * u, 12.5f * u)
                path.lineTo(10f * u, 17.5f * u)
                path.lineTo(19f * u, 7f * u)
                canvas.drawPath(path, strokePaint)
            }
            KitIcon.STAR, KitIcon.STAR_OUTLINE -> {
                path.reset()
                val outerR = 9f * u
                val innerR = 4.2f * u
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) outerR else innerR
                    val a = Math.toRadians(-90.0 + i * 36.0)
                    val px = 12f * u + (Math.cos(a) * r).toFloat()
                    val py = 12.2f * u + (Math.sin(a) * r).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                canvas.drawPath(path, if (icon == KitIcon.STAR) fillPaint else strokePaint)
            }
            KitIcon.HOME -> {
                path.reset()
                path.moveTo(4f * u, 11.5f * u)
                path.lineTo(12f * u, 4.5f * u)
                path.lineTo(20f * u, 11.5f * u)
                canvas.drawPath(path, strokePaint)
                path.reset()
                path.moveTo(6.5f * u, 10.5f * u)
                path.lineTo(6.5f * u, 19.5f * u)
                path.lineTo(17.5f * u, 19.5f * u)
                path.lineTo(17.5f * u, 10.5f * u)
                canvas.drawPath(path, strokePaint)
            }
            KitIcon.WALLPAPER -> {
                rect.set(3.5f * u, 5f * u, 20.5f * u, 19f * u)
                canvas.drawRoundRect(rect, 2f * u, 2f * u, strokePaint)
                canvas.drawCircle(8.5f * u, 9.5f * u, 1.4f * u, fillPaint)
                path.reset()
                path.moveTo(5.5f * u, 17f * u)
                path.lineTo(10.5f * u, 12.5f * u)
                path.lineTo(13.5f * u, 15.2f * u)
                path.lineTo(16.2f * u, 12f * u)
                path.lineTo(18.8f * u, 17f * u)
                canvas.drawPath(path, strokePaint)
            }
            KitIcon.EYE_ON, KitIcon.EYE_OFF -> {
                path.reset()
                path.moveTo(3f * u, 12f * u)
                path.quadTo(12f * u, 4.5f * u, 21f * u, 12f * u)
                path.quadTo(12f * u, 19.5f * u, 3f * u, 12f * u)
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(12f * u, 12f * u, 2.7f * u, fillPaint)
                if (icon == KitIcon.EYE_OFF) {
                    canvas.drawLine(4.5f * u, 4.5f * u, 19.5f * u, 19.5f * u, strokePaint)
                }
            }
            KitIcon.INFO -> {
                canvas.drawCircle(12f * u, 12f * u, 8.6f * u, strokePaint)
                canvas.drawCircle(12f * u, 8f * u, 1.2f * u, fillPaint)
                canvas.drawLine(12f * u, 11.2f * u, 12f * u, 16.5f * u, strokePaint)
            }
            KitIcon.TRASH -> {
                canvas.drawLine(5f * u, 7f * u, 19f * u, 7f * u, strokePaint)
                canvas.drawLine(9.5f * u, 4.5f * u, 14.5f * u, 4.5f * u, strokePaint)
                rect.set(7f * u, 7f * u, 17f * u, 19.5f * u)
                canvas.drawRoundRect(rect, 1.6f * u, 1.6f * u, strokePaint)
                canvas.drawLine(10.2f * u, 10.5f * u, 10.2f * u, 16.5f * u, strokePaint)
                canvas.drawLine(13.8f * u, 10.5f * u, 13.8f * u, 16.5f * u, strokePaint)
            }
            KitIcon.REFRESH -> {
                rect.set(5f * u, 5f * u, 19f * u, 19f * u)
                canvas.drawArc(rect, -30f, 300f, false, strokePaint)
                path.reset()
                path.moveTo(15.2f * u, 4.5f * u)
                path.lineTo(19f * u, 7.2f * u)
                path.lineTo(15.8f * u, 10.2f * u)
                canvas.drawPath(path, strokePaint)
            }
            KitIcon.BOLT -> {
                path.reset()
                path.moveTo(13.5f * u, 3f * u)
                path.lineTo(6.5f * u, 13f * u)
                path.lineTo(11.6f * u, 13f * u)
                path.lineTo(10.5f * u, 21f * u)
                path.lineTo(17.5f * u, 11f * u)
                path.lineTo(12.4f * u, 11f * u)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
            KitIcon.PIN -> {
                canvas.drawCircle(12f * u, 9f * u, 4.2f * u, strokePaint)
                canvas.drawLine(12f * u, 13.2f * u, 12f * u, 20f * u, strokePaint)
            }
            KitIcon.MUSIC -> {
                canvas.drawLine(10f * u, 16.5f * u, 10f * u, 6.2f * u, strokePaint)
                canvas.drawLine(18f * u, 14.5f * u, 18f * u, 4.5f * u, strokePaint)
                canvas.drawLine(10f * u, 6.2f * u, 18f * u, 4.5f * u, strokePaint)
                canvas.drawCircle(7.8f * u, 17.2f * u, 2.5f * u, fillPaint)
                canvas.drawCircle(15.8f * u, 15.2f * u, 2.5f * u, fillPaint)
            }
            KitIcon.CLOUD_BOLT -> {
                path.reset()
                path.moveTo(7f * u, 14.2f * u)
                path.cubicTo(4.2f * u, 14.2f * u, 3.8f * u, 10.2f * u, 6.8f * u, 9.8f * u)
                path.cubicTo(7.4f * u, 6f * u, 13.2f * u, 5.6f * u, 14.2f * u, 8.8f * u)
                path.cubicTo(17.8f * u, 8.6f * u, 18.4f * u, 14.2f * u, 15.5f * u, 14.2f * u)
                path.close()
                canvas.drawPath(path, strokePaint)
                path.reset()
                path.moveTo(12.2f * u, 13.5f * u)
                path.lineTo(9.8f * u, 17.2f * u)
                path.lineTo(12f * u, 17.2f * u)
                path.lineTo(10.8f * u, 20.8f * u)
                path.lineTo(14.2f * u, 16.4f * u)
                path.lineTo(12f * u, 16.4f * u)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {
        strokePaint.alpha = alpha
        fillPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        strokePaint.colorFilter = colorFilter
        fillPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Lightweight dark-purple geometric faceted wallpaper with subtle nebula glow.
 * Drawn ONCE into a single cached RGB_565 bitmap so old KitKat tablets spend ~0% CPU per frame.
 */
class PurpleFacetWallpaperDrawable(
    private var accentColor: Int,
    private var bgDeep: Int = 0xFF090410.toInt(),
    private var bgSurface: Int = 0xFF190C2B.toInt()
) : Drawable() {

    private var cachedBitmap: Bitmap? = null
    private var cachedW = 0
    private var cachedH = 0

    fun setTheme(accent: Int, deep: Int, surface: Int) {
        if (accentColor != accent || bgDeep != deep || bgSurface != surface) {
            accentColor = accent
            bgDeep = deep
            bgSurface = surface
            cachedBitmap?.recycle()
            cachedBitmap = null
            invalidateSelf()
        }
    }

    fun setAccent(color: Int) {
        setTheme(color, bgDeep, bgSurface)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width()
        val h = b.height()
        if (w <= 0 || h <= 0) return

        // Downscale cache bitmap slightly on huge screens to stay super RAM-friendly on tablets
        val targetW = w.coerceAtMost(720)
        val targetH = (targetW.toFloat() * h / w).toInt().coerceIn(320, 1280)

        var bmp = cachedBitmap
        if (bmp == null || bmp.isRecycled || cachedW != targetW || cachedH != targetH) {
            bmp?.recycle()
            bmp = try {
                renderStaticBitmap(targetW, targetH, accentColor, bgDeep, bgSurface)
            } catch (_: OutOfMemoryError) {
                null
            }
            cachedBitmap = bmp
            cachedW = targetW
            cachedH = targetH
        }

        if (bmp != null) {
            canvas.drawBitmap(bmp, null, b, null)
        } else {
            canvas.drawColor(bgDeep)
        }
    }

    fun release() {
        cachedBitmap?.recycle()
        cachedBitmap = null
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE

    private class Facet(val pts: FloatArray, val color: Int)

    companion object {
        private fun mix(c1: Int, c2: Int, ratio: Float): Int {
            val inv = 1f - ratio
            val r = (Color.red(c1) * inv + Color.red(c2) * ratio).toInt().coerceIn(0, 255)
            val g = (Color.green(c1) * inv + Color.green(c2) * ratio).toInt().coerceIn(0, 255)
            val b = (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt().coerceIn(0, 255)
            return Color.rgb(r, g, b)
        }

        fun renderStaticBitmap(
            w: Int,
            h: Int,
            accentColor: Int,
            bgDeep: Int = 0xFF090410.toInt(),
            bgSurface: Int = 0xFF190C2B.toInt()
        ): Bitmap {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
            val c = Canvas(bmp)
            val wf = w.toFloat()
            val hf = h.toFloat()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            val mid = mix(bgDeep, bgSurface, 0.92f)
            paint.shader = LinearGradient(
                0f, 0f, wf, hf,
                intArrayOf(bgDeep, mid, mix(bgDeep, accentColor, 0.06f)),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawRect(0f, 0f, wf, hf, paint)
            paint.shader = null

            val f1 = KitCompat.withAlpha(mix(bgSurface, accentColor, 0.14f), 0x55)
            val f2 = KitCompat.withAlpha(mix(bgSurface, accentColor, 0.20f), 0x4D)
            val f3 = KitCompat.withAlpha(mix(bgSurface, accentColor, 0.28f), 0x40)
            val f4 = KitCompat.withAlpha(mix(bgDeep, accentColor, 0.12f), 0x5A)
            val f5 = KitCompat.withAlpha(mix(bgSurface, accentColor, 0.34f), 0x44)
            val f6 = KitCompat.withAlpha(mix(bgDeep, bgSurface, 0.55f), 0x66)

            val path = Path()
            val cx = wf * 0.5f
            val facets = listOf(
                Facet(floatArrayOf(0f, 0f, cx, 0f, wf * 0.25f, hf * 0.28f), f1),
                Facet(floatArrayOf(cx, 0f, wf, 0f, wf * 0.78f, hf * 0.26f), f2),
                Facet(floatArrayOf(wf * 0.25f, hf * 0.28f, cx, 0f, wf * 0.78f, hf * 0.26f), f3),
                Facet(floatArrayOf(0f, hf * 0.34f, wf * 0.25f, hf * 0.28f, cx, hf * 0.52f), f1),
                Facet(floatArrayOf(wf, hf * 0.36f, wf * 0.78f, hf * 0.26f, cx, hf * 0.52f), f2),
                Facet(floatArrayOf(wf * 0.25f, hf * 0.28f, wf * 0.78f, hf * 0.26f, cx, hf * 0.52f), f5),
                Facet(floatArrayOf(0f, hf * 0.34f, cx, hf * 0.52f, 0f, hf * 0.78f), f4),
                Facet(floatArrayOf(wf, hf * 0.36f, cx, hf * 0.52f, wf, hf * 0.78f), f4),
                Facet(floatArrayOf(0f, hf * 0.78f, cx, hf * 0.52f, cx, hf), f2),
                Facet(floatArrayOf(wf, hf * 0.78f, cx, hf * 0.52f, cx, hf), f1),
                Facet(floatArrayOf(0f, hf * 0.78f, cx, hf, 0f, hf), f6),
                Facet(floatArrayOf(wf, hf * 0.78f, cx, hf, wf, hf), f6)
            )
            for (f in facets) {
                path.reset()
                path.moveTo(f.pts[0], f.pts[1])
                path.lineTo(f.pts[2], f.pts[3])
                path.lineTo(f.pts[4], f.pts[5])
                path.close()
                paint.color = f.color
                c.drawPath(path, paint)
            }

            // Soft static themed radial glows behind clock card and dock
            val glow = KitCompat.withAlpha(accentColor, 0x46)
            paint.shader = RadialGradient(
                cx, hf * 0.27f, wf * 0.65f,
                glow, Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            c.drawCircle(cx, hf * 0.27f, wf * 0.65f, paint)

            paint.shader = RadialGradient(
                cx, hf * 0.88f, wf * 0.55f,
                KitCompat.withAlpha(accentColor, 0x2C), Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            c.drawCircle(cx, hf * 0.88f, wf * 0.55f, paint)
            paint.shader = null

            val dustCoords = floatArrayOf(
                0.09f, 0.14f, 0.18f, 0.42f, 0.87f, 0.18f, 0.91f, 0.53f,
                0.12f, 0.68f, 0.82f, 0.71f, 0.31f, 0.81f, 0.67f, 0.44f,
                0.44f, 0.08f, 0.72f, 0.09f, 0.22f, 0.57f, 0.79f, 0.33f
            )
            paint.color = KitCompat.withAlpha(mix(Color.WHITE, accentColor, 0.25f), 0x55)
            var i = 0
            while (i + 1 < dustCoords.size) {
                c.drawCircle(wf * dustCoords[i], hf * dustCoords[i + 1], (i % 3 + 1) * 0.9f, paint)
                i += 2
            }

            paint.shader = LinearGradient(
                0f, 0f, 0f, hf * 0.14f,
                0xAA000000.toInt(), Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            c.drawRect(0f, 0f, wf, hf * 0.14f, paint)

            paint.shader = LinearGradient(
                0f, hf * 0.86f, 0f, hf,
                Color.TRANSPARENT, 0xB8000000.toInt(),
                Shader.TileMode.CLAMP
            )
            c.drawRect(0f, hf * 0.86f, wf, hf, paint)
            paint.shader = null

            return bmp
        }
    }
}

/**
 * Glass clock card frame featuring crisp violet rim and static electric lightning-arc branches
 * along the perimeter. Zero animation overhead for old KitKat tablets!
 */
class LightningCardFrameDrawable(
    private var accentColor: Int,
    private val cornerRadiusPx: Float,
    private var surfaceColor: Int = 0xFF1C122D.toInt()
) : Drawable() {

    private val rect = RectF()
    private val boltPath = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val glowBoltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val coreBoltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun setTheme(accent: Int, surface: Int) {
        accentColor = accent
        surfaceColor = surface
        invalidateSelf()
    }

    fun setAccent(color: Int) {
        setTheme(color, surfaceColor)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = (w * 0.025f).coerceIn(6f, 14f)
        rect.set(b.left + pad, b.top + pad, b.right - pad, b.bottom - pad)

        // Subtle themed glass gradient fill
        fillPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                KitCompat.withAlpha(accentColor, 0x30),
                KitCompat.withAlpha(surfaceColor, 0x66),
                KitCompat.withAlpha(accentColor, 0x22)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, fillPaint)
        fillPaint.shader = null

        // Outer soft glow ring + crisp inner lavender border
        borderPaint.strokeWidth = 5f
        borderPaint.color = KitCompat.withAlpha(accentColor, 0x33)
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, borderPaint)

        borderPaint.strokeWidth = 1.8f
        borderPaint.color = KitCompat.withAlpha(accentColor, 0xAA)
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, borderPaint)

        // Top subtle specular highlight line
        borderPaint.strokeWidth = 2.2f
        borderPaint.color = 0x55FFFFFF
        canvas.drawLine(
            rect.left + cornerRadiusPx * 1.4f,
            rect.top + 1f,
            rect.right - cornerRadiusPx * 1.4f,
            rect.top + 1f,
            borderPaint
        )

        // Lightweight static electric violet lightning arcs anchored proportionally to corners
        val arcSpan = minOf(w, h) * 0.38f
        val jitter = (pad * 0.55f).coerceIn(3f, 8f)
        glowBoltPaint.strokeWidth = 4.5f
        glowBoltPaint.color = KitCompat.withAlpha(accentColor, 0x52)
        coreBoltPaint.strokeWidth = 1.4f
        coreBoltPaint.color = 0xE6F3E8FF.toInt()

        // Top-right corner spark with tiny branch
        boltPath.reset()
        boltPath.moveTo(rect.right - arcSpan * 1.15f, rect.top)
        boltPath.lineTo(rect.right - arcSpan * 0.78f, rect.top - jitter * 0.9f)
        boltPath.lineTo(rect.right - arcSpan * 0.52f, rect.top + jitter * 0.35f)
        boltPath.lineTo(rect.right - arcSpan * 0.18f, rect.top - jitter * 0.65f)
        boltPath.lineTo(rect.right, rect.top + arcSpan * 0.24f)
        // Tiny side fork
        boltPath.moveTo(rect.right - arcSpan * 0.78f, rect.top - jitter * 0.9f)
        boltPath.lineTo(rect.right - arcSpan * 0.66f, rect.top - jitter * 1.45f)
        canvas.drawPath(boltPath, glowBoltPaint)
        canvas.drawPath(boltPath, coreBoltPaint)

        // Bottom-left corner spark with tiny branch
        boltPath.reset()
        boltPath.moveTo(rect.left, rect.bottom - arcSpan * 0.62f)
        boltPath.lineTo(rect.left - jitter * 0.85f, rect.bottom - arcSpan * 0.34f)
        boltPath.lineTo(rect.left + jitter * 0.32f, rect.bottom - arcSpan * 0.16f)
        boltPath.lineTo(rect.left - jitter * 0.55f, rect.bottom + jitter * 0.45f)
        boltPath.lineTo(rect.left + arcSpan * 0.45f, rect.bottom)
        boltPath.moveTo(rect.left - jitter * 0.85f, rect.bottom - arcSpan * 0.34f)
        boltPath.lineTo(rect.left - jitter * 1.4f, rect.bottom - arcSpan * 0.22f)
        canvas.drawPath(boltPath, glowBoltPaint)
        canvas.drawPath(boltPath, coreBoltPaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        borderPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Static crisp ECG/pulse waveform icon for the CPU/RAM monitor strip.
 */
class MiniWaveDrawable(private var color: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    fun setTintColor(newColor: Int) {
        color = newColor
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val midY = b.exactCenterY()
        val amp = h * 0.38f

        paint.color = color
        paint.strokeWidth = (h * 0.09f).coerceIn(1.8f, 3.2f)

        path.reset()
        path.moveTo(b.left.toFloat(), midY)
        path.lineTo(b.left + w * 0.18f, midY)
        path.lineTo(b.left + w * 0.27f, midY - amp * 0.55f)
        path.lineTo(b.left + w * 0.35f, midY + amp * 0.45f)
        path.lineTo(b.left + w * 0.46f, midY - amp)
        path.lineTo(b.left + w * 0.56f, midY + amp * 0.85f)
        path.lineTo(b.left + w * 0.65f, midY - amp * 0.45f)
        path.lineTo(b.left + w * 0.74f, midY)
        path.lineTo(b.left + w * 0.84f, midY - amp * 0.22f)
        path.lineTo(b.left + w * 0.90f, midY)
        path.lineTo(b.right.toFloat(), midY)
        canvas.drawPath(path, paint)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Lightweight static mini audio equalizer bars for the Music shortcut pill.
 */
class MusicBarsDrawable(private var color: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private val heights = floatArrayOf(0.28f, 0.52f, 0.36f, 0.78f, 0.48f, 0.95f, 0.62f, 0.84f, 0.42f, 0.65f, 0.30f)

    fun setTintColor(newColor: Int) {
        color = newColor
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val midY = b.exactCenterY()
        val count = heights.size
        val step = w / count
        val barW = (step * 0.54f).coerceAtLeast(2f)
        paint.color = color

        for (i in 0 until count) {
            val bh = h * heights[i]
            val cx = b.left + step * i + step / 2f
            rect.set(cx - barW / 2f, midY - bh / 2f, cx + barW / 2f, midY + bh / 2f)
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint)
        }
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Iconic All-Apps circular button styled as frosted violet glass with crisp glowing dots.
 */
class AllAppsCircleDrawable(private var accentColor: Int) : Drawable() {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rect = RectF()

    fun setAccent(color: Int) {
        accentColor = color
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val size = minOf(b.width(), b.height()).toFloat()
        if (size <= 0f) return
        val cx = b.exactCenterX()
        val cy = b.exactCenterY()
        val radius = size * 0.46f

        bgPaint.color = KitCompat.withAlpha(accentColor, 0x2E)
        canvas.drawCircle(cx, cy, radius, bgPaint)

        ringPaint.strokeWidth = (size * 0.045f).coerceAtLeast(2f)
        ringPaint.color = KitCompat.withAlpha(accentColor, 0xD8)
        canvas.drawCircle(cx, cy, radius, ringPaint)

        // Crisp 3x3 rounded squares matching the launcher app icon
        val gridSpan = size * 0.44f
        val cell = gridSpan / 3f
        val box = cell * 0.68f
        val corner = box * 0.30f
        val startX = cx - gridSpan / 2f
        val startY = cy - gridSpan / 2f

        for (r in 0..2) {
            for (c in 0..2) {
                val left = startX + c * cell + (cell - box) / 2f
                val top = startY + r * cell + (cell - box) / 2f
                rect.set(left, top, left + box, top + box)
                dotPaint.color = if (r == 1 && c == 1) accentColor else 0xF0F5EAFF.toInt()
                canvas.drawRoundRect(rect, corner, corner, dotPaint)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        bgPaint.alpha = alpha
        dotPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bgPaint.colorFilter = colorFilter
        dotPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Translucent black gradient scrim for status bar and navigation bar contrast.
 */
class ScrimGradientDrawable(
    private val fromTop: Boolean,
    private val peakAlpha: Int = 0x9E
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lastHeight = -1

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        if (lastHeight != b.height()) {
            lastHeight = b.height()
            val startColor = if (fromTop) Color.argb(peakAlpha, 0, 0, 0) else Color.TRANSPARENT
            val endColor = if (fromTop) Color.TRANSPARENT else Color.argb(peakAlpha, 0, 0, 0)
            paint.shader = LinearGradient(
                0f, b.top.toFloat(),
                0f, b.bottom.toFloat(),
                startColor, endColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(b, paint)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
