package com.example.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Shader
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.R
import com.example.model.AccentTheme

/**
 * Pure Android SDK interactive HSV + HEX color picker dialog for customizing KitLauncher's theme.
 * 100% compatible with API 19 (KitKat) through API 37.
 */
object ColorPickerDialog {

    private val QUICK_COLORS = intArrayOf(
        0xFF818CF8.toInt(), // Indigo
        0xFF38BDF8.toInt(), // Sky
        0xFF2DD4BF.toInt(), // Mint Teal
        0xFFFACC15.toInt(), // Gold
        0xFFFB7185.toInt(), // Coral
        0xFFD946EF.toInt(), // Fuchsia
        0xFF4ADE80.toInt(), // Bright Green
        0xFFCBD5E1.toInt()  // Slate Silver
    )

    fun show(
        context: Context,
        initialColor: Int,
        onColorApplied: (Int) -> Unit
    ) {
        val hsv = FloatArray(3)
        Color.colorToHSV(initialColor or 0xFF000000.toInt(), hsv)
        var currentColor = Color.HSVToColor(hsv)
        var updatingHexFromPicker = false

        val scroll = ScrollView(context).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
        }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 14)
            )
        }
        scroll.addView(root)

        val dialog = AlertDialog.Builder(context, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setView(scroll)
            .create()

        // Title row
        root.addView(TextView(context).apply {
            text = context.getString(R.string.custom_color_title)
            setTextColor(0xFFF8FAFC.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = KitCompat.boldTypeface()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = KitCompat.dp(context, 12)
            }
        })

        // Live theme preview card
        val previewCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 12)
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = KitCompat.dp(context, 14)
            }
        }
        val previewTile = FrameLayout(context).apply {
            val sz = KitCompat.dp(context, 46)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                rightMargin = KitCompat.dp(context, 12)
            }
            addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.HOME, Color.WHITE))
                contentDescription = context.getString(R.string.custom_color_title)
                val iSz = KitCompat.dp(context, 22)
                layoutParams = FrameLayout.LayoutParams(iSz, iSz, Gravity.CENTER)
            })
        }
        val previewTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = KitCompat.dp(context, 10)
            }
        }
        val hexBadge = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = KitCompat.boldTypeface()
        }
        val rgbText = TextView(context).apply {
            setTextColor(0xB3E2E8F0.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = KitCompat.dp(context, 2)
            }
        }
        previewTextCol.addView(hexBadge)
        previewTextCol.addView(rgbText)

        val previewPill = TextView(context).apply {
            text = context.getString(R.string.custom_color_preview)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 8)
            )
        }
        previewCard.addView(previewTile)
        previewCard.addView(previewTextCol)
        previewCard.addView(previewPill)
        root.addView(previewCard)

        // Saturation/Value gradient pad
        root.addView(TextView(context).apply {
            text = context.getString(R.string.custom_color_saturation)
            setTextColor(0xB3E2E8F0.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = KitCompat.dp(context, 6)
            }
        })

        val svView = SatValPickerView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                KitCompat.dp(context, 168)
            ).apply {
                bottomMargin = KitCompat.dp(context, 12)
            }
        }
        root.addView(svView)

        val hueBar = HueBarView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                KitCompat.dp(context, 48)
            ).apply {
                bottomMargin = KitCompat.dp(context, 12)
            }
        }
        root.addView(hueBar)

        // HEX input row
        val hexRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = KitCompat.dp(context, 12)
            }
        }
        val hexSwatch = View(context).apply {
            val sz = KitCompat.dp(context, 40)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                rightMargin = KitCompat.dp(context, 10)
            }
        }
        val hexInput = EditText(context).apply {
            hint = context.getString(R.string.custom_color_hex_hint)
            setTextColor(0xFFF8FAFC.toInt())
            setHintTextColor(0x66E2E8F0)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = KitCompat.boldTypeface()
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters = arrayOf(InputFilter.LengthFilter(7))
            minimumHeight = KitCompat.dp(context, 48)
            setPadding(
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 10)
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        hexRow.addView(hexSwatch)
        hexRow.addView(hexInput)
        root.addView(hexRow)

        // Quick colors
        root.addView(TextView(context).apply {
            text = context.getString(R.string.custom_color_quick)
            setTextColor(0xB3E2E8F0.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = KitCompat.dp(context, 6)
            }
        })
        val quickRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = KitCompat.dp(context, 16)
            }
        }

        // Action buttons
        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val cancelBtn = TextView(context).apply {
            text = context.getString(R.string.option_cancel)
            setTextColor(0xD8E2E8F0.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = KitCompat.regularTypeface()
            gravity = Gravity.CENTER
            minimumHeight = KitCompat.dp(context, 48)
            isClickable = true
            isFocusable = true
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(
                    context,
                    KitCompat.createRoundRectDrawable(0x22FFFFFF, KitCompat.dpF(context, 14f)),
                    cornerRadiusDp = 14f
                )
            )
            layoutParams = LinearLayout.LayoutParams(0, KitCompat.dp(context, 48), 1f).apply {
                rightMargin = KitCompat.dp(context, 8)
            }
            setOnClickListener { dialog.dismiss() }
        }
        val applyBtn = TextView(context).apply {
            text = context.getString(R.string.custom_color_apply)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            minimumHeight = KitCompat.dp(context, 48)
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, KitCompat.dp(context, 48), 1.3f)
        }

        fun updateUi(syncHex: Boolean) {
            val theme = AccentTheme.fromCustomColor(currentColor)
            val lum = luminance(currentColor)
            val onAccent = if (lum > 0.62) 0xFF0E0718.toInt() else Color.WHITE
            val hex = AccentTheme.formatHex(currentColor)

            KitCompat.setBackgroundCompat(
                root,
                KitCompat.createRoundRectDrawable(
                    theme.bgDeep,
                    KitCompat.dpF(context, 18f),
                    KitCompat.dp(context, 1),
                    KitCompat.withAlpha(currentColor, 0x66)
                )
            )
            KitCompat.setBackgroundCompat(
                previewCard,
                KitCompat.createRoundRectDrawable(
                    theme.bgSurface,
                    KitCompat.dpF(context, 14f),
                    KitCompat.dp(context, 1),
                    KitCompat.withAlpha(currentColor, 0x55)
                )
            )
            KitCompat.setBackgroundCompat(
                previewTile,
                KitCompat.createRoundedIconTile(
                    context,
                    currentColor,
                    cornerRadiusDp = 13f,
                    opacityPercent = 65,
                    darkGlass = true,
                    darkSurfaceColor = theme.bgSurface
                )
            )
            hexBadge.text = hex
            hexBadge.setTextColor(currentColor)
            rgbText.text = "R ${Color.red(currentColor)} • G ${Color.green(currentColor)} • B ${Color.blue(currentColor)}"

            KitCompat.setBackgroundCompat(
                previewPill,
                KitCompat.createRoundRectDrawable(currentColor, KitCompat.dpF(context, 12f))
            )
            previewPill.setTextColor(onAccent)

            KitCompat.setBackgroundCompat(
                hexSwatch,
                KitCompat.createCircleDrawable(currentColor, KitCompat.dp(context, 2), Color.WHITE)
            )
            KitCompat.setBackgroundCompat(
                hexInput,
                KitCompat.createRoundRectDrawable(
                    theme.bgSurface,
                    KitCompat.dpF(context, 12f),
                    KitCompat.dp(context, 1),
                    KitCompat.withAlpha(currentColor, 0x88)
                )
            )
            applyBtn.setTextColor(onAccent)
            KitCompat.setBackgroundCompat(
                applyBtn,
                KitCompat.createRippleOrSelector(
                    context,
                    KitCompat.createRoundRectDrawable(currentColor, KitCompat.dpF(context, 14f)),
                    cornerRadiusDp = 14f
                )
            )

            if (syncHex) {
                updatingHexFromPicker = true
                hexInput.setText(hex)
                hexInput.setSelection(hex.length)
                updatingHexFromPicker = false
            }
        }

        for (qColor in QUICK_COLORS) {
            val dotWrap = FrameLayout(context).apply {
                isClickable = true
                isFocusable = true
                minimumWidth = KitCompat.dp(context, 48)
                minimumHeight = KitCompat.dp(context, 44)
                contentDescription = AccentTheme.formatHex(qColor)
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 12f)
                )
                layoutParams = LinearLayout.LayoutParams(0, KitCompat.dp(context, 44), 1f)
                addView(View(context).apply {
                    val sz = KitCompat.dp(context, 28)
                    layoutParams = FrameLayout.LayoutParams(sz, sz, Gravity.CENTER)
                    KitCompat.setBackgroundCompat(
                        this,
                        KitCompat.createCircleDrawable(qColor, KitCompat.dp(context, 1), 0x55FFFFFF)
                    )
                })
                setOnClickListener {
                    Color.colorToHSV(qColor, hsv)
                    currentColor = qColor
                    hueBar.setHue(hsv[0])
                    svView.setHueSatVal(hsv[0], hsv[1], hsv[2])
                    updateUi(syncHex = true)
                }
            }
            quickRow.addView(dotWrap)
        }
        root.addView(quickRow)

        svView.setHueSatVal(hsv[0], hsv[1], hsv[2])
        hueBar.setHue(hsv[0])

        svView.onChange = { s, v ->
            hsv[1] = s
            hsv[2] = v
            currentColor = Color.HSVToColor(hsv)
            updateUi(syncHex = true)
        }
        hueBar.onChange = { h ->
            hsv[0] = h
            svView.setHue(h)
            currentColor = Color.HSVToColor(hsv)
            updateUi(syncHex = true)
        }

        hexInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (updatingHexFromPicker) return
                val parsed = parseHexColor(s?.toString()) ?: return
                Color.colorToHSV(parsed, hsv)
                currentColor = parsed
                hueBar.setHue(hsv[0])
                svView.setHueSatVal(hsv[0], hsv[1], hsv[2])
                updateUi(syncHex = false)
            }
        })

        applyBtn.setOnClickListener {
            val raw = hexInput.text?.toString()?.trim().orEmpty()
            if (raw.isNotEmpty() && raw != "#") {
                val parsed = parseHexColor(raw)
                if (parsed == null) {
                    Toast.makeText(context, R.string.custom_color_invalid_hex, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                currentColor = parsed
            }
            onColorApplied(currentColor or 0xFF000000.toInt())
            dialog.dismiss()
        }

        actionsRow.addView(cancelBtn)
        actionsRow.addView(applyBtn)
        root.addView(actionsRow)

        updateUi(syncHex = true)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    private fun parseHexColor(input: String?): Int? {
        if (input.isNullOrBlank()) return null
        val clean = input.trim().removePrefix("#")
        if (clean.length != 6) return null
        return try {
            Color.parseColor("#$clean") or 0xFF000000.toInt()
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun luminance(color: Int): Double =
        (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0

    /** Interactive 2D Saturation / Value gradient square. */
    private class SatValPickerView(context: Context) : View(context) {
        var onChange: ((Float, Float) -> Unit)? = null

        private var hue = 270f
        private var sat = 0.48f
        private var value = 0.99f
        private val rect = RectF()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = KitCompat.dpF(context, 1.5f)
            color = 0x55FFFFFF
        }
        private val thumbOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = KitCompat.dpF(context, 2.5f)
            color = Color.WHITE
        }
        private val thumbInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = KitCompat.dpF(context, 1.5f)
            color = 0xCC000000.toInt()
        }
        private val corner = KitCompat.dpF(context, 14f)
        private var cachedW = 0
        private var cachedH = 0
        private var cachedHue = -1f
        private var composedShader: Shader? = null

        init {
            // ComposeShader with two LinearGradients renders crisply on API 19 hardware/software canvas
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }

        fun setHue(h: Float) {
            hue = h.coerceIn(0f, 360f)
            cachedHue = -1f
            invalidate()
        }

        fun setHueSatVal(h: Float, s: Float, v: Float) {
            hue = h.coerceIn(0f, 360f)
            sat = s.coerceIn(0f, 1f)
            value = v.coerceIn(0f, 1f)
            cachedHue = -1f
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            rect.set(0f, 0f, w, h)

            if (composedShader == null || cachedW != width || cachedH != height || cachedHue != hue) {
                val hueColor = Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
                val valShader = LinearGradient(0f, 0f, 0f, h, Color.WHITE, Color.BLACK, Shader.TileMode.CLAMP)
                val satShader = LinearGradient(0f, 0f, w, 0f, Color.WHITE, hueColor, Shader.TileMode.CLAMP)
                composedShader = ComposeShader(valShader, satShader, PorterDuff.Mode.MULTIPLY)
                cachedW = width
                cachedH = height
                cachedHue = hue
            }
            paint.shader = composedShader
            canvas.drawRoundRect(rect, corner, corner, paint)
            canvas.drawRoundRect(rect, corner, corner, borderPaint)

            val tx = (sat * w).coerceIn(KitCompat.dpF(context, 6f), w - KitCompat.dpF(context, 6f))
            val ty = ((1f - value) * h).coerceIn(KitCompat.dpF(context, 6f), h - KitCompat.dpF(context, 6f))
            val r = KitCompat.dpF(context, 10f)
            canvas.drawCircle(tx, ty, r + KitCompat.dpF(context, 1f), thumbInnerPaint)
            canvas.drawCircle(tx, ty, r, thumbOuterPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    sat = (event.x / width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    value = (1f - event.y / height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    invalidate()
                    onChange?.invoke(sat, value)
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    /** Interactive rainbow Hue slider bar with 48dp touch height. */
    private class HueBarView(context: Context) : View(context) {
        var onChange: ((Float) -> Unit)? = null

        private var hue = 270f
        private val barRect = RectF()
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = KitCompat.dpF(context, 1f)
            color = 0x55FFFFFF
        }
        private val thumbFill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val thumbStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = KitCompat.dpF(context, 2.5f)
            color = Color.WHITE
        }
        private val spectrum = intArrayOf(
            0xFFFF0000.toInt(),
            0xFFFFFF00.toInt(),
            0xFF00FF00.toInt(),
            0xFF00FFFF.toInt(),
            0xFF0000FF.toInt(),
            0xFFFF00FF.toInt(),
            0xFFFF0000.toInt()
        )
        private var cachedW = 0

        fun setHue(h: Float) {
            hue = h.coerceIn(0f, 360f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val padX = KitCompat.dpF(context, 12f)
            val barH = KitCompat.dpF(context, 22f)
            val top = (h - barH) * 0.5f
            barRect.set(padX, top, w - padX, top + barH)

            if (cachedW != width) {
                barPaint.shader = LinearGradient(
                    barRect.left, 0f, barRect.right, 0f,
                    spectrum, null, Shader.TileMode.CLAMP
                )
                cachedW = width
            }
            val r = barH * 0.5f
            canvas.drawRoundRect(barRect, r, r, barPaint)
            canvas.drawRoundRect(barRect, r, r, borderPaint)

            val ratio = (hue / 360f).coerceIn(0f, 1f)
            val cx = barRect.left + ratio * barRect.width()
            val cy = h * 0.5f
            val tr = KitCompat.dpF(context, 13f)
            thumbFill.color = Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
            canvas.drawCircle(cx, cy, tr, thumbFill)
            canvas.drawCircle(cx, cy, tr, thumbStroke)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    val padX = KitCompat.dpF(context, 12f)
                    val span = (width - padX * 2).coerceAtLeast(1f)
                    val ratio = ((event.x - padX) / span).coerceIn(0f, 1f)
                    hue = ratio * 360f
                    invalidate()
                    onChange?.invoke(hue)
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
