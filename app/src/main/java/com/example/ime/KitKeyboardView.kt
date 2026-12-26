package com.example.ime

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.data.LauncherPrefs
import com.example.model.DrawerTheme
import com.example.ui.KitCompat

/**
 * Tablet-adapted high-contrast KitKeyboard view (API 19 KitKat through API 37).
 * Uses an opaque lifted charcoal-slate tray, glowing top accent divider, quick toolbar strip,
 * and 3D-rimmed bordered keycaps so the keyboard never blends into the Home wallpaper.
 */
class KitKeyboardView(
    context: Context,
    private val prefs: LauncherPrefs,
    private val listener: Listener
) : LinearLayout(context) {

    interface Listener {
        fun onCommitText(text: String)
        fun onBackspace()
        fun onEnter()
        fun onFeedback()
        fun onOpenLauncherSettings()
        fun onHideKeyboard()
    }

    private enum class Mode { LETTERS, SYMBOLS_1, SYMBOLS_2, EMOJI }

    private val handler = Handler(Looper.getMainLooper())
    private var mode = Mode.LETTERS
    private var isRussian = prefs.kbLanguage != "en"
    private var shiftState = 0 // 0 = lower, 1 = single upper, 2 = caps lock
    private var lastShiftTapMs = 0L
    private var enterActionLabel = "↵"
    private var bottomInsetPx = 0

    // High-contrast tray & keycap palette (deliberately distinct from Home wallpaper)
    private var trayBg = 0xFF171923.toInt()
    private var toolbarBg = 0xFF12141D.toInt()
    private var keyFill = 0xFF282B3A.toInt()
    private var keyBevel = 0xFF0E1018.toInt()
    private var keyBorder = 0xFF42475E.toInt()
    private var keyFillPressed = 0xFF3E4460.toInt()
    private var fnKeyFill = 0xFF1E212E.toInt()
    private var fnKeyBorder = 0xFF33374B.toInt()
    private var fgColor = 0xFFF8FAFC.toInt()
    private var mutedColor = 0xFFAEB6CC.toInt()
    private var accentColor = 0xFFC084FC.toInt()
    private var accentTextColor = 0xFF0E0718.toInt()
    private var accentBevel = 0xFF6D28D9.toInt()

    private val topBorderLine: View
    private val toolbarStrip: LinearLayout
    private val altStrip: LinearLayout
    private val innerFrame: LinearLayout
    private val rowsContainer: LinearLayout

    private var repeatingBackspace = false
    private val backspaceRepeat = object : Runnable {
        override fun run() {
            if (!repeatingBackspace) return
            listener.onBackspace()
            handler.postDelayed(this, 55L)
        }
    }

    init {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL

        topBorderLine = View(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 2))
        }
        addView(topBorderLine)

        innerFrame = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }

        toolbarStrip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(KitCompat.dp(context, 8), 0, KitCompat.dp(context, 8), 0)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 52))
        }
        innerFrame.addView(toolbarStrip)

        altStrip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(
                KitCompat.dp(context, 6),
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 6),
                KitCompat.dp(context, 2)
            )
        }
        innerFrame.addView(altStrip, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        rowsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        innerFrame.addView(rowsContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        addView(innerFrame)

        refreshTheme()
        rebuildLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availW = MeasureSpec.getSize(widthMeasureSpec)
        val maxContentW = KitCompat.dp(context, 1280)
        val targetW = if (availW > maxContentW) maxContentW else availW
        val lp = innerFrame.layoutParams as LayoutParams
        if (lp.width != targetW) {
            lp.width = targetW
            lp.gravity = Gravity.CENTER_HORIZONTAL
            innerFrame.layoutParams = lp
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun setBottomInset(px: Int) {
        if (bottomInsetPx == px) return
        bottomInsetPx = px.coerceAtLeast(0)
        applyPadding()
    }

    private fun isTabletWide(): Boolean {
        val dm = context.resources.displayMetrics
        val minWidthDp = dm.widthPixels / dm.density
        return minWidthDp >= 640f
    }

    private fun isLandscape(): Boolean {
        val dm = context.resources.displayMetrics
        return dm.widthPixels > dm.heightPixels * 1.15f
    }

    private fun applyPadding() {
        val hPad = if (isTabletWide()) KitCompat.dp(context, 10) else KitCompat.dp(context, 4)
        rowsContainer.setPadding(
            hPad,
            KitCompat.dp(context, 2),
            hPad,
            KitCompat.dp(context, 8) + bottomInsetPx
        )
    }

    fun refreshTheme() {
        val theme = prefs.drawerTheme
        accentColor = prefs.activeTheme.color
        val lum = (0.299 * Color.red(accentColor) + 0.587 * Color.green(accentColor) + 0.114 * Color.blue(accentColor)) / 255.0
        accentTextColor = if (lum > 0.62) 0xFF0E0718.toInt() else Color.WHITE
        accentBevel = darkenColor(accentColor, 0.58f)

        when (theme) {
            DrawerTheme.AMOLED -> {
                trayBg = 0xFF0F1016.toInt()
                toolbarBg = 0xFF0A0B0F.toInt()
                keyFill = 0xFF20222E.toInt()
                keyBevel = 0xFF07080B.toInt()
                keyBorder = 0xFF393D52.toInt()
                keyFillPressed = 0xFF33384D.toInt()
                fnKeyFill = 0xFF151720.toInt()
                fnKeyBorder = 0xFF2A2E40.toInt()
                fgColor = 0xFFF8FAFC.toInt()
                mutedColor = 0xFFA7B0C6.toInt()
            }
            DrawerTheme.DARK -> {
                // Deliberately cool neutral slate tray so it clearly stands out over purple/colored desktops
                trayBg = 0xFF181A24.toInt()
                toolbarBg = 0xFF12141D.toInt()
                keyFill = 0xFF2A2E3E.toInt()
                keyBevel = 0xFF0D0F16.toInt()
                keyBorder = 0xFF454B63.toInt()
                keyFillPressed = KitCompat.withAlpha(accentColor, 0x77)
                fnKeyFill = 0xFF1E212E.toInt()
                fnKeyBorder = 0xFF353A4F.toInt()
                fgColor = 0xFFFFFFFF.toInt()
                mutedColor = 0xFFB0B8CE.toInt()
            }
            DrawerTheme.LIGHT -> {
                trayBg = 0xFFD9DDE8.toInt()
                toolbarBg = 0xFFCCD1E0.toInt()
                keyFill = 0xFFFFFFFF.toInt()
                keyBevel = 0xFF9EA5B8.toInt()
                keyBorder = 0xFFB7BDCE.toInt()
                keyFillPressed = KitCompat.withAlpha(accentColor, 0x55)
                fnKeyFill = 0xFFC1C7D8.toInt()
                fnKeyBorder = 0xFFA3ABC0.toInt()
                fgColor = 0xFF111827.toInt()
                mutedColor = 0xFF4B5563.toInt()
            }
        }
        setBackgroundColor(trayBg)
        topBorderLine.setBackgroundColor(accentColor)
        toolbarStrip.setBackgroundColor(toolbarBg)
        applyPadding()
    }

    fun prepareForInput(info: EditorInfo?, suggestCaps: Boolean) {
        refreshTheme()
        isRussian = prefs.kbLanguage != "en"
        mode = Mode.LETTERS
        shiftState = if (suggestCaps) 1 else 0
        altStrip.visibility = View.GONE

        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        enterActionLabel = when (action) {
            EditorInfo.IME_ACTION_SEARCH -> context.getString(R.string.kb_search)
            EditorInfo.IME_ACTION_GO -> "→"
            EditorInfo.IME_ACTION_NEXT -> context.getString(R.string.kb_next)
            EditorInfo.IME_ACTION_SEND -> context.getString(R.string.kb_send)
            EditorInfo.IME_ACTION_DONE -> context.getString(R.string.kb_done)
            else -> "↵"
        }
        rebuildLayout()
    }

    fun setAutoShift(shouldCap: Boolean) {
        if (mode != Mode.LETTERS || shiftState == 2) return
        val next = if (shouldCap) 1 else 0
        if (next != shiftState) {
            shiftState = next
            rebuildLayout()
        }
    }

    fun stopRepeating() {
        repeatingBackspace = false
        handler.removeCallbacks(backspaceRepeat)
    }

    private fun keyHeightPx(): Int {
        val wide = isTabletWide()
        val land = isLandscape()
        val baseDp = when (prefs.kbHeightPreset) {
            0 -> when {
                wide && land -> 52
                wide -> 56
                land -> 40
                else -> 44
            }
            2 -> when {
                wide && land -> 68
                wide -> 72
                land -> 54
                else -> 58
            }
            else -> when {
                wide && land -> 60
                wide -> 64
                land -> 46
                else -> 50
            }
        }
        return KitCompat.dp(context, baseDp)
    }

    private fun keyGapPx(): Int = KitCompat.dp(context, if (isTabletWide()) 5 else 2)

    private fun rebuildToolbar() {
        toolbarStrip.removeAllViews()
        val items: List<Triple<String, Boolean, () -> Unit>> = listOf(
            Triple(if (isRussian) "RU" else "EN", mode == Mode.LETTERS) {
                listener.onFeedback()
                isRussian = !isRussian
                prefs.kbLanguage = if (isRussian) "ru" else "en"
                mode = Mode.LETTERS
                rebuildLayout()
            },
            Triple(context.getString(R.string.kb_toolbar_symbols), mode == Mode.SYMBOLS_1 || mode == Mode.SYMBOLS_2) {
                listener.onFeedback()
                mode = if (mode == Mode.SYMBOLS_1 || mode == Mode.SYMBOLS_2) Mode.LETTERS else Mode.SYMBOLS_1
                rebuildLayout()
            },
            Triple(context.getString(R.string.kb_toolbar_emoji), mode == Mode.EMOJI) {
                listener.onFeedback()
                mode = if (mode == Mode.EMOJI) Mode.LETTERS else Mode.EMOJI
                rebuildLayout()
            }
        )

        for ((label, active, onClick) in items) {
            val pillWrap = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                minimumWidth = KitCompat.dp(context, 48)
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, KitCompat.dp(context, 48)).apply {
                    rightMargin = KitCompat.dp(context, 4)
                }
                setOnClickListener { onClick() }
            }
            val pill = TextView(context).apply {
                text = label
                setTextColor(if (active) accentTextColor else fgColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isTabletWide()) 14f else 12.5f)
                typeface = if (active) KitCompat.boldTypeface() else KitCompat.regularTypeface()
                gravity = Gravity.CENTER
                setPadding(
                    KitCompat.dp(context, if (isTabletWide()) 16 else 12),
                    KitCompat.dp(context, 6),
                    KitCompat.dp(context, if (isTabletWide()) 16 else 12),
                    KitCompat.dp(context, 6)
                )
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundRectDrawable(
                        if (active) accentColor else fnKeyFill,
                        KitCompat.dpF(context, 10f),
                        KitCompat.dp(context, 1),
                        if (active) accentColor else fnKeyBorder
                    )
                )
            }
            pillWrap.addView(pill)
            toolbarStrip.addView(pillWrap)
        }

        // Spacer pushing settings & hide buttons to the right edge
        toolbarStrip.addView(View(context).apply {
            layoutParams = LayoutParams(0, 1, 1f)
        })

        // Gear button -> KitLauncher settings
        toolbarStrip.addView(createToolbarIconButton("⚙", context.getString(R.string.menu_settings)) {
            listener.onFeedback()
            listener.onOpenLauncherSettings()
        })

        // Hide keyboard button
        toolbarStrip.addView(createToolbarIconButton("⌄", context.getString(R.string.kb_hide)) {
            listener.onFeedback()
            listener.onHideKeyboard()
        })
    }

    private fun createToolbarIconButton(symbol: String, desc: String, onClick: () -> Unit): View {
        return TextView(context).apply {
            text = symbol
            contentDescription = desc
            setTextColor(mutedColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            val sz = KitCompat.dp(context, 48)
            layoutParams = LayoutParams(sz, sz)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 12f)
            )
            setOnClickListener { onClick() }
        }
    }

    private fun rebuildLayout() {
        rebuildToolbar()
        rowsContainer.removeAllViews()
        altStrip.visibility = View.GONE

        val rowH = keyHeightPx()
        val tabletInsetDp = if (isTabletWide()) 22 else 14
        when (mode) {
            Mode.LETTERS -> {
                if (prefs.kbShowNumberRow) {
                    addCharRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), (rowH * 0.80f).toInt(), smallFont = true)
                }
                if (isRussian) {
                    addCharRow("йцукенгшщзхъ".map { it.toString() }, rowH)
                    addCharRow("фывапролджэ".map { it.toString() }, rowH)
                    addShiftCharBackspaceRow("ячсмитьбю".map { it.toString() }, rowH)
                } else {
                    addCharRow("qwertyuiop".map { it.toString() }, rowH)
                    addCharRow("asdfghjkl".map { it.toString() }, rowH, sideMarginDp = tabletInsetDp)
                    addShiftCharBackspaceRow("zxcvbnm".map { it.toString() }, rowH)
                }
                addBottomRow(rowH, symbolsLabel = "?123", nextSymbolsMode = Mode.SYMBOLS_1)
            }
            Mode.SYMBOLS_1 -> {
                addCharRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), rowH)
                addCharRow(listOf("@", "#", "₽", "_", "&", "-", "+", "(", ")", "/"), rowH)
                addShiftCharBackspaceRow(
                    listOf("*", "\"", "'", ":", ";", "!", "?"),
                    rowH,
                    shiftOverride = "=\\<" to {
                        listener.onFeedback()
                        mode = Mode.SYMBOLS_2
                        rebuildLayout()
                    }
                )
                addBottomRow(rowH, symbolsLabel = "ABC", nextSymbolsMode = Mode.LETTERS)
            }
            Mode.SYMBOLS_2 -> {
                addCharRow(listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "∆"), rowH)
                addCharRow(listOf("€", "$", "£", "^", "°", "=", "{", "}", "\\", "%"), rowH)
                addShiftCharBackspaceRow(
                    listOf("[", "]", "<", ">", "«", "»", "№"),
                    rowH,
                    shiftOverride = "?123" to {
                        listener.onFeedback()
                        mode = Mode.SYMBOLS_1
                        rebuildLayout()
                    }
                )
                addBottomRow(rowH, symbolsLabel = "ABC", nextSymbolsMode = Mode.LETTERS)
            }
            Mode.EMOJI -> {
                val emojiRows = listOf(
                    listOf("😀", "😂", "🥰", "😍", "😎", "🤩", "🤔", "😢"),
                    listOf("🔥", "❤️", "👍", "👎", "🙏", "🎉", "✨", "💯"),
                    listOf("⭐", "🌙", "☀️", "⚡", "🎵", "📷", "🚀", "💎"),
                    listOf("😊", "😘", "👏", "🤝", "👌", "🙌", "💪", "🎈")
                )
                for (r in emojiRows) {
                    addCharRow(r, (rowH * 0.96f).toInt(), smallFont = false, isEmoji = true)
                }
                addBottomRow(rowH, symbolsLabel = "ABC", nextSymbolsMode = Mode.LETTERS)
            }
        }
    }

    private fun addCharRow(
        chars: List<String>,
        heightPx: Int,
        sideMarginDp: Int = 0,
        smallFont: Boolean = false,
        isEmoji: Boolean = false
    ) {
        val row = createRowLayout(heightPx, sideMarginDp)
        val g = keyGapPx()
        for (ch in chars) {
            val display = if (mode == Mode.LETTERS && !isEmoji && shiftState > 0) ch.uppercase() else ch
            val key = createCharKey(display, smallFont = smallFont, isEmoji = isEmoji)
            row.addView(key, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                setMargins(g, 0, g, 0)
            })
        }
        rowsContainer.addView(row)
    }

    private fun addShiftCharBackspaceRow(
        chars: List<String>,
        heightPx: Int,
        shiftOverride: Pair<String, () -> Unit>? = null
    ) {
        val row = createRowLayout(heightPx, 0)
        val g = keyGapPx()

        val leftKey = if (shiftOverride != null) {
            createFnKey(shiftOverride.first, active = false, textSp = 12.5f) { shiftOverride.second() }
        } else {
            val symbol = if (shiftState == 2) "⇪" else "⇧"
            createFnKey(symbol, active = shiftState > 0, textSp = 21f) {
                listener.onFeedback()
                val now = SystemClock.uptimeMillis()
                shiftState = when {
                    shiftState == 2 -> 0
                    now - lastShiftTapMs < 360L -> 2
                    shiftState == 1 -> 0
                    else -> 1
                }
                lastShiftTapMs = now
                rebuildLayout()
            }
        }
        row.addView(leftKey, LayoutParams(0, LayoutParams.MATCH_PARENT, 1.4f).apply {
            setMargins(g, 0, g, 0)
        })

        for (ch in chars) {
            val display = if (mode == Mode.LETTERS && shiftState > 0) ch.uppercase() else ch
            val key = createCharKey(display, smallFont = false, isEmoji = false)
            row.addView(key, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                setMargins(g, 0, g, 0)
            })
        }

        val bsKey = createBackspaceKey()
        row.addView(bsKey, LayoutParams(0, LayoutParams.MATCH_PARENT, 1.4f).apply {
            setMargins(g, 0, g, 0)
        })

        rowsContainer.addView(row)
    }

    private fun addBottomRow(heightPx: Int, symbolsLabel: String, nextSymbolsMode: Mode) {
        val row = createRowLayout(heightPx, 0)
        val g = keyGapPx()

        // ?123 / ABC
        row.addView(createFnKey(symbolsLabel, active = false, textSp = 13.5f) {
            listener.onFeedback()
            mode = nextSymbolsMode
            rebuildLayout()
        }, LayoutParams(0, LayoutParams.MATCH_PARENT, 1.4f).apply { setMargins(g, 0, g, 0) })

        // Language switch RU/EN
        val langLabel = if (isRussian) "EN" else "RU"
        row.addView(createFnKey(langLabel, active = false, textSp = 13f) {
            listener.onFeedback()
            isRussian = !isRussian
            prefs.kbLanguage = if (isRussian) "ru" else "en"
            mode = Mode.LETTERS
            rebuildLayout()
        }, LayoutParams(0, LayoutParams.MATCH_PARENT, 1.05f).apply { setMargins(g, 0, g, 0) })

        // Comma / Emoji toggle
        val emojiKey = createFnKey(if (mode == Mode.EMOJI) "," else "☺", active = mode == Mode.EMOJI, textSp = 18f) {
            listener.onFeedback()
            if (mode == Mode.EMOJI) {
                listener.onCommitText(",")
            } else {
                mode = Mode.EMOJI
                rebuildLayout()
            }
        }
        row.addView(emojiKey, LayoutParams(0, LayoutParams.MATCH_PARENT, 0.95f).apply { setMargins(g, 0, g, 0) })

        // Wide spacebar with subtle border
        val spaceLabel = context.getString(if (isRussian) R.string.kb_space_ru else R.string.kb_space_en)
        val spaceKey = createStyledKey(spaceLabel, keyFill, keyBorder, keyBevel, mutedColor, 13.5f, bold = false)
        spaceKey.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    setKeycapBg(v, keyFillPressed, accentColor, keyBevel, pressed = true)
                    listener.onFeedback()
                    true
                }
                MotionEvent.ACTION_UP -> {
                    setKeycapBg(v, keyFill, keyBorder, keyBevel, pressed = false)
                    listener.onCommitText(" ")
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    setKeycapBg(v, keyFill, keyBorder, keyBevel, pressed = false)
                    true
                }
                else -> false
            }
        }
        row.addView(spaceKey, LayoutParams(0, LayoutParams.MATCH_PARENT, 3.6f).apply { setMargins(g, 0, g, 0) })

        // Period key (long press for punctuation strip)
        val dotKey = createCharKey(".", smallFont = false, isEmoji = false)
        row.addView(dotKey, LayoutParams(0, LayoutParams.MATCH_PARENT, 0.95f).apply { setMargins(g, 0, g, 0) })

        // Enter / Search / Done action key
        val enterFontSp = if (enterActionLabel.length > 2) 12.5f else 20f
        val enterKey = createStyledKey(enterActionLabel, accentColor, accentColor, accentBevel, accentTextColor, enterFontSp, bold = true)
        enterKey.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    setKeycapBg(v, accentBevel, accentColor, accentBevel, pressed = true)
                    listener.onFeedback()
                    true
                }
                MotionEvent.ACTION_UP -> {
                    setKeycapBg(v, accentColor, accentColor, accentBevel, pressed = false)
                    listener.onEnter()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    setKeycapBg(v, accentColor, accentColor, accentBevel, pressed = false)
                    true
                }
                else -> false
            }
        }
        row.addView(enterKey, LayoutParams(0, LayoutParams.MATCH_PARENT, 1.55f).apply { setMargins(g, 0, g, 0) })

        rowsContainer.addView(row)
    }

    private fun createRowLayout(heightPx: Int, sideMarginDp: Int): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val side = KitCompat.dp(context, sideMarginDp)
        val vGap = if (isTabletWide()) KitCompat.dp(context, 7) else KitCompat.dp(context, 4)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, heightPx).apply {
            topMargin = vGap
            leftMargin = side
            rightMargin = side
        }
    }

    private fun createCharKey(text: String, smallFont: Boolean, isEmoji: Boolean): TextView {
        val wide = isTabletWide()
        val textSp = when {
            isEmoji -> if (wide) 25f else 20f
            smallFont -> if (wide) 19f else 15.5f
            else -> if (wide) 23f else 18.5f
        }
        val tv = createStyledKey(text, keyFill, keyBorder, keyBevel, fgColor, textSp, bold = false)
        val alts = alternatesFor(text)
        var longTriggered = false
        val longPressRunnable = Runnable {
            if (!alts.isNullOrEmpty()) {
                longTriggered = true
                showAlternatesStrip(alts)
            }
        }

        tv.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    longTriggered = false
                    setKeycapBg(v, keyFillPressed, accentColor, keyBevel, pressed = true)
                    listener.onFeedback()
                    if (!alts.isNullOrEmpty()) {
                        handler.postDelayed(longPressRunnable, 340L)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    setKeycapBg(v, keyFill, keyBorder, keyBevel, pressed = false)
                    if (!longTriggered) {
                        listener.onCommitText(text)
                        if (mode == Mode.LETTERS && shiftState == 1) {
                            shiftState = 0
                            rebuildLayout()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    setKeycapBg(v, keyFill, keyBorder, keyBevel, pressed = false)
                    true
                }
                else -> false
            }
        }
        return tv
    }

    private fun createFnKey(label: String, active: Boolean, textSp: Float, onTap: () -> Unit): TextView {
        val bg = if (active) accentColor else fnKeyFill
        val border = if (active) accentColor else fnKeyBorder
        val bevel = if (active) accentBevel else keyBevel
        val fg = if (active) accentTextColor else fgColor
        val tv = createStyledKey(label, bg, border, bevel, fg, textSp, bold = active)
        tv.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    setKeycapBg(v, keyFillPressed, accentColor, bevel, pressed = true)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    setKeycapBg(v, bg, border, bevel, pressed = false)
                    onTap()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    setKeycapBg(v, bg, border, bevel, pressed = false)
                    true
                }
                else -> false
            }
        }
        return tv
    }

    private fun createBackspaceKey(): TextView {
        val tv = createStyledKey("⌫", fnKeyFill, fnKeyBorder, keyBevel, fgColor, 19f, bold = false)
        tv.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    setKeycapBg(v, keyFillPressed, accentColor, keyBevel, pressed = true)
                    listener.onFeedback()
                    listener.onBackspace()
                    repeatingBackspace = true
                    handler.removeCallbacks(backspaceRepeat)
                    handler.postDelayed(backspaceRepeat, 380L)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    setKeycapBg(v, fnKeyFill, fnKeyBorder, keyBevel, pressed = false)
                    stopRepeating()
                    true
                }
                else -> false
            }
        }
        return tv
    }

    private fun createStyledKey(
        label: String,
        fill: Int,
        border: Int,
        bevel: Int,
        textColor: Int,
        textSp: Float,
        bold: Boolean
    ): TextView = TextView(context).apply {
        text = label
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
        typeface = if (bold) KitCompat.boldTypeface() else KitCompat.regularTypeface()
        gravity = Gravity.CENTER
        includeFontPadding = false
        maxLines = 1
        setKeycapBg(this, fill, border, bevel, pressed = false)
    }

    /**
     * Draws a crisp tactile 3D keycap: subtle bottom shadow bevel + bordered rounded key face.
     * Compatible with API 1+ (zero elevation/shadow bugs on Android 4.4 KitKat).
     */
    private fun setKeycapBg(view: View, fill: Int, strokeColor: Int, bevelColor: Int, pressed: Boolean) {
        val radius = KitCompat.dpF(context, if (isTabletWide()) 10f else 8f)
        val strokePx = KitCompat.dp(context, 1)
        val bevelPx = KitCompat.dp(context, if (pressed) 1 else 2)

        val bevelDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(bevelColor)
        }
        val faceDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(fill)
            setStroke(strokePx, strokeColor)
        }
        val layer = LayerDrawable(arrayOf(bevelDrawable, faceDrawable)).apply {
            setLayerInset(1, 0, if (pressed) bevelPx else 0, 0, if (pressed) 0 else bevelPx)
        }
        KitCompat.setBackgroundCompat(view, layer)
    }

    private fun showAlternatesStrip(options: List<String>) {
        altStrip.removeAllViews()
        altStrip.visibility = View.VISIBLE
        val h = KitCompat.dp(context, 44)
        val g = keyGapPx()
        for (opt in options) {
            val btn = createStyledKey(opt, accentColor, accentColor, accentBevel, accentTextColor, 18f, bold = true).apply {
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    listener.onFeedback()
                    listener.onCommitText(opt)
                    altStrip.visibility = View.GONE
                    if (mode == Mode.LETTERS && shiftState == 1) {
                        shiftState = 0
                        rebuildLayout()
                    }
                }
            }
            altStrip.addView(btn, LayoutParams(0, h, 1f).apply {
                setMargins(g, 0, g, 0)
            })
        }
    }

    private fun alternatesFor(key: String): List<String>? = when (key) {
        "е" -> listOf("ё", "е")
        "Е" -> listOf("Ё", "Е")
        "ь" -> listOf("ъ", "ь")
        "Ь" -> listOf("Ъ", "Ь")
        "." -> listOf("?", "!", ",", ":", ";", "-", "\"", "₽")
        "№" -> listOf("#", "№")
        "0" -> listOf("+", "°", "0")
        else -> null
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }
}
