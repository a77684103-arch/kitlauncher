package com.example.ui.mini

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.R
import com.example.data.LauncherPrefs
import com.example.ui.KitCompat
import com.example.ui.SystemInsets
import java.io.FileOutputStream

/**
 * Lightweight built-in Drawing pad mini-app with smooth touch strokes, 6 colors,
 * 3 brush sizes, undo, clear, and 1-tap "Set as wallpaper".
 */
class MiniDrawView(
    context: Context,
    private val prefs: LauncherPrefs,
    private val onClose: () -> Unit,
    private val onWallpaperSaved: () -> Unit
) : LinearLayout(context), MiniAppScreen {

    private val c = MiniApps.colors(prefs)
    private val canvasView = SketchCanvasView(context, c.bg, c.accent)
    private val paletteColors = intArrayOf(
        c.accent,
        0xFFF8FAFC.toInt(),
        0xFFF43F5E.toInt(),
        0xFFFFA726.toInt(),
        0xFF34D399.toInt(),
        0xFF33B5E5.toInt()
    )
    private var selectedColor = paletteColors[0]
    private var selectedSizeDp = 6f
    private val colorSwatches = mutableListOf<View>()
    private val brushPills = mutableListOf<Pair<Float, TextView>>()

    init {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        isFocusable = true
        setBackgroundColor(c.bg)
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )

        addView(MiniApps.createHeader(context, context.getString(R.string.mini_draw_title), c, onClose))

        // Canvas card fills middle space
        val canvasWrap = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
                setMargins(
                    KitCompat.dp(context, 12),
                    KitCompat.dp(context, 4),
                    KitCompat.dp(context, 12),
                    KitCompat.dp(context, 8)
                )
            }
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(
                    c.surface,
                    KitCompat.dpF(context, 18f),
                    KitCompat.dp(context, 1),
                    c.divider
                )
            )
            addView(canvasView.apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            })
        }
        addView(canvasWrap)

        // Color swatches row
        val colorRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(KitCompat.dp(context, 12), KitCompat.dp(context, 2), KitCompat.dp(context, 12), KitCompat.dp(context, 6))
        }
        for (col in paletteColors) {
            val wrap = FrameLayout(context).apply {
                isClickable = true
                isFocusable = true
                minimumWidth = KitCompat.dp(context, 48)
                minimumHeight = KitCompat.dp(context, 48)
                layoutParams = LayoutParams(0, KitCompat.dp(context, 48), 1f)
                setOnClickListener {
                    selectedColor = col
                    canvasView.setBrushColor(col)
                    refreshSwatches()
                }
            }
            val dot = View(context).apply {
                val sz = KitCompat.dp(context, 30)
                layoutParams = FrameLayout.LayoutParams(sz, sz, Gravity.CENTER)
                tag = col
            }
            wrap.addView(dot)
            colorSwatches.add(dot)
            colorRow.addView(wrap)
        }
        addView(colorRow)

        // Brush sizes + Undo / Clear / Save as Wallpaper
        val toolsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(KitCompat.dp(context, 12), 0, KitCompat.dp(context, 12), KitCompat.dp(context, 12))
        }
        val brushes = listOf(
            3f to "S",
            6f to "M",
            12f to "L"
        )
        for ((sz, label) in brushes) {
            val pill = TextView(context).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = KitCompat.boldTypeface()
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                minimumWidth = KitCompat.dp(context, 48)
                minimumHeight = KitCompat.dp(context, 48)
                layoutParams = LayoutParams(KitCompat.dp(context, 48), KitCompat.dp(context, 48)).apply {
                    rightMargin = KitCompat.dp(context, 4)
                }
                setOnClickListener {
                    selectedSizeDp = sz
                    canvasView.setBrushSizeDp(sz)
                    refreshBrushes()
                }
            }
            brushPills.add(sz to pill)
            toolsRow.addView(pill)
        }
        toolsRow.addView(createToolButton(R.string.mini_draw_undo, primary = false) { canvasView.undo() })
        toolsRow.addView(createToolButton(R.string.mini_draw_clear, primary = false) { canvasView.clear() })
        toolsRow.addView(createToolButton(R.string.mini_draw_save_wp, primary = true) { saveDrawingAsWallpaper() })
        addView(toolsRow)

        refreshSwatches()
        refreshBrushes()
    }

    private fun createToolButton(labelRes: Int, primary: Boolean, onClick: () -> Unit): TextView = TextView(context).apply {
        text = context.getString(labelRes)
        setTextColor(if (primary) c.accentText else c.fg)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = KitCompat.boldTypeface()
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        maxLines = 1
        minimumHeight = KitCompat.dp(context, 48)
        setPadding(KitCompat.dp(context, 6), 0, KitCompat.dp(context, 6), 0)
        val bg = KitCompat.createRoundRectDrawable(
            if (primary) c.accent else c.surface,
            KitCompat.dpF(context, 12f),
            KitCompat.dp(context, 1),
            if (primary) 0 else c.divider
        )
        KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, bg, cornerRadiusDp = 12f))
        layoutParams = LayoutParams(0, KitCompat.dp(context, 48), 1f).apply {
            leftMargin = KitCompat.dp(context, 5)
        }
        setOnClickListener { onClick() }
    }

    private fun refreshSwatches() {
        for (dot in colorSwatches) {
            val col = dot.tag as Int
            val sel = col == selectedColor
            KitCompat.setBackgroundCompat(
                dot,
                KitCompat.createCircleDrawable(
                    col,
                    KitCompat.dp(context, if (sel) 3 else 1),
                    if (sel) Color.WHITE else 0x44FFFFFF
                )
            )
        }
    }

    private fun refreshBrushes() {
        for ((sz, tv) in brushPills) {
            val sel = sz == selectedSizeDp
            tv.setTextColor(if (sel) c.accentText else c.fg)
            KitCompat.setBackgroundCompat(
                tv,
                KitCompat.createRippleOrSelector(
                    context,
                    KitCompat.createRoundRectDrawable(
                        if (sel) c.accent else c.surface,
                        KitCompat.dpF(context, 12f),
                        KitCompat.dp(context, 1),
                        if (sel) 0 else c.divider
                    ),
                    cornerRadiusDp = 12f
                )
            )
        }
    }

    private fun saveDrawingAsWallpaper() {
        val bmp = canvasView.exportBitmap()
        if (bmp == null) {
            Toast.makeText(context, R.string.mini_draw_wp_err, Toast.LENGTH_SHORT).show()
            return
        }
        val dest = prefs.getCustomWallpaperFile()
        try {
            FileOutputStream(dest).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            bmp.recycle()
            Toast.makeText(context, R.string.mini_draw_wp_ok, Toast.LENGTH_SHORT).show()
            onWallpaperSaved()
        } catch (_: Throwable) {
            try { bmp.recycle() } catch (_: Throwable) {}
            Toast.makeText(context, R.string.mini_draw_wp_err, Toast.LENGTH_SHORT).show()
        }
    }

    override fun applyInsets(insets: SystemInsets) {
        setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    private class Stroke(val path: Path, val color: Int, val widthPx: Float)

    private class SketchCanvasView(
        context: Context,
        private val bgColor: Int,
        initialColor: Int
    ) : View(context) {

        private val strokes = mutableListOf<Stroke>()
        private var currentPath: Path? = null
        private var lastX = 0f
        private var lastY = 0f
        private var brushColor = initialColor
        private var brushWidthPx = KitCompat.dpF(context, 6f)

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        fun setBrushColor(color: Int) {
            brushColor = color
        }

        fun setBrushSizeDp(dp: Float) {
            brushWidthPx = KitCompat.dpF(context, dp)
        }

        fun undo() {
            if (strokes.isNotEmpty()) {
                strokes.removeAt(strokes.lastIndex)
                invalidate()
            }
        }

        fun clear() {
            strokes.clear()
            currentPath = null
            invalidate()
        }

        fun exportBitmap(): Bitmap? {
            if (width <= 0 || height <= 0) return null
            return try {
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
                val canvas = Canvas(bmp)
                draw(canvas)
                bmp
            } catch (_: OutOfMemoryError) {
                null
            }
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(bgColor)
            for (st in strokes) {
                paint.color = st.color
                paint.strokeWidth = st.widthPx
                canvas.drawPath(st.path, paint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val x = event.x
            val y = event.y
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    val p = Path().apply {
                        moveTo(x, y)
                        lineTo(x + 0.1f, y + 0.1f)
                    }
                    currentPath = p
                    lastX = x
                    lastY = y
                    strokes.add(Stroke(p, brushColor, brushWidthPx))
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val p = currentPath ?: return true
                    val midX = (x + lastX) / 2f
                    val midY = (y + lastY) / 2f
                    p.quadTo(lastX, lastY, midX, midY)
                    lastX = x
                    lastY = y
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    currentPath = null
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
