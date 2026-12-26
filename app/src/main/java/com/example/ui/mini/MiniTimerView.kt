package com.example.ui.mini

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.R
import com.example.data.LauncherPrefs
import com.example.ui.KitCompat
import com.example.ui.SystemInsets
import java.util.Locale

/**
 * Polished responsive Timer & Stopwatch mini-app (API 19 KitKat through API 37).
 * Fixes the wrapped time clipping bug ("05:0"), replaces the thick ring with a precision
 * thin watch dial + glowing indicator tip, and adapts cleanly to phones & landscape tablets.
 */
class MiniTimerView(
    context: Context,
    prefs: LauncherPrefs,
    private val onClose: () -> Unit
) : LinearLayout(context), MiniAppScreen {

    private val c = MiniApps.colors(prefs)
    private val cardBg = if (c.isDark) 0xFF14111F.toInt() else Color.WHITE
    private val cardBorder = if (c.isDark) KitCompat.withAlpha(c.accent, 0x38) else 0x1F000000
    private val chipBg = if (c.isDark) 0xFF1E192E.toInt() else 0xFFECE8F4.toInt()

    private val handler = Handler(Looper.getMainLooper())
    private var isStopwatchTab = false
    private var useTwoColumns = false
    private var isTabletPortrait = false
    private var rebuildPending = false

    // Timer state
    private var timerDurationMs = 5 * 60 * 1000L
    private var timerRemainingMs = timerDurationMs
    private var timerEndElapsed = 0L
    private var timerRunning = false
    private var timerFinished = false

    // Stopwatch state
    private var swAccumulatedMs = 0L
    private var swStartElapsed = 0L
    private var swRunning = false
    private val laps = mutableListOf<Long>()

    private val tabTimer: TextView
    private val tabSw: TextView
    private val contentHost = FrameLayout(context)
    private var dialView: TimerDialView? = null
    private var readoutView: TextView? = null
    private var statusView: TextView? = null
    private var primaryBtn: TextView? = null
    private var lapContainer: LinearLayout? = null
    private var lapEmptyView: TextView? = null

    private val ticker = object : Runnable {
        override fun run() {
            var keepGoing = false
            if (timerRunning) {
                val left = timerEndElapsed - SystemClock.elapsedRealtime()
                if (left <= 0L) {
                    timerRemainingMs = 0L
                    timerRunning = false
                    timerFinished = true
                    onTimerFinished()
                } else {
                    timerRemainingMs = left
                    keepGoing = true
                }
            }
            if (swRunning) {
                keepGoing = true
            }
            updateReadout()
            if (keepGoing) {
                handler.postDelayed(this, 60L)
            }
        }
    }

    init {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        isFocusable = true
        setBackgroundColor(c.bg)
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )

        addView(MiniApps.createHeader(context, context.getString(R.string.mini_timer_title), c, onClose))

        // Segmented pill switcher
        val tabWrap = FrameLayout(context).apply {
            setPadding(
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 8)
            )
        }
        val tabRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(KitCompat.dp(context, 4), KitCompat.dp(context, 4), KitCompat.dp(context, 4), KitCompat.dp(context, 4))
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(cardBg, KitCompat.dpF(context, 16f), KitCompat.dp(context, 1), cardBorder)
            )
            layoutParams = FrameLayout.LayoutParams(
                KitCompat.dp(context, 340),
                LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        tabTimer = createTab(R.string.mini_tab_timer) {
            if (isStopwatchTab) {
                isStopwatchTab = false
                styleTabs()
                renderBody()
            }
        }
        tabSw = createTab(R.string.mini_tab_stopwatch) {
            if (!isStopwatchTab) {
                isStopwatchTab = true
                styleTabs()
                renderBody()
            }
        }
        tabRow.addView(tabTimer)
        tabRow.addView(tabSw)
        tabWrap.addView(tabRow)
        addView(tabWrap)

        contentHost.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        addView(contentHost)

        styleTabs()
        renderBody()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val wideNow = w >= KitCompat.dp(context, 620) && w > h
        val tabPortNow = w >= KitCompat.dp(context, 560) && !wideNow
        if (wideNow != useTwoColumns || tabPortNow != isTabletPortrait) {
            useTwoColumns = wideNow
            isTabletPortrait = tabPortNow
            if (!rebuildPending) {
                rebuildPending = true
                post {
                    rebuildPending = false
                    renderBody()
                }
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun createTab(labelRes: Int, onClick: () -> Unit): TextView = TextView(context).apply {
        text = context.getString(labelRes)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = KitCompat.boldTypeface()
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        minimumHeight = KitCompat.dp(context, 48)
        layoutParams = LayoutParams(0, KitCompat.dp(context, 48), 1f)
        setOnClickListener { onClick() }
    }

    private fun styleTabs() {
        val pairs = listOf(tabTimer to !isStopwatchTab, tabSw to isStopwatchTab)
        for ((tv, active) in pairs) {
            tv.setTextColor(if (active) c.accentText else c.muted)
            val bg = if (active) KitCompat.createRoundRectDrawable(c.accent, KitCompat.dpF(context, 12f)) else null
            KitCompat.setBackgroundCompat(tv, KitCompat.createRippleOrSelector(context, bg, cornerRadiusDp = 12f))
        }
    }

    override fun applyInsets(insets: SystemInsets) {
        setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    override fun onPauseHost() {
        handler.removeCallbacks(ticker)
    }

    override fun onRelease() {
        handler.removeCallbacks(ticker)
    }

    private fun renderBody() {
        contentHost.removeAllViews()
        lapContainer = null
        lapEmptyView = null

        val dialSizeDp = when {
            useTwoColumns -> 276
            isTabletPortrait -> 300
            else -> 252
        }
        val dialSizePx = KitCompat.dp(context, dialSizeDp)
        val dialBlock = buildDialBlock(dialSizePx)
        val controlsCard = buildMiddlePanel()
        val actionBar = buildBottomActions()

        if (useTwoColumns) {
            // Landscape tablet: clean balanced 2-column studio layout
            val outer = FrameLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(KitCompat.dp(context, 28), KitCompat.dp(context, 8), KitCompat.dp(context, 28), KitCompat.dp(context, 20))
                layoutParams = FrameLayout.LayoutParams(
                    KitCompat.dp(context, 920).coerceAtMost(resources.displayMetrics.widthPixels),
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
            }
            val leftWrap = FrameLayout(context).apply {
                layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            }
            leftWrap.addView(dialBlock, FrameLayout.LayoutParams(dialSizePx, dialSizePx, Gravity.CENTER))

            val rightCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.05f).apply {
                    leftMargin = KitCompat.dp(context, 28)
                }
            }
            rightCol.addView(controlsCard)
            rightCol.addView(actionBar)

            row.addView(leftWrap)
            row.addView(rightCol)
            outer.addView(row)
            contentHost.addView(outer)
        } else {
            // Phone & portrait tablet: balanced full-height layout (no awkward empty bottom void!)
            val outer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(KitCompat.dp(context, 18), KitCompat.dp(context, 8), KitCompat.dp(context, 18), KitCompat.dp(context, 20))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            val innerCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                val maxW = if (isTabletPortrait) KitCompat.dp(context, 520) else LayoutParams.MATCH_PARENT
                layoutParams = LayoutParams(maxW, LayoutParams.MATCH_PARENT)
            }

            // Dial centered inside flexible upper space
            val dialArea = FrameLayout(context).apply {
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1.15f)
            }
            dialArea.addView(dialBlock, FrameLayout.LayoutParams(dialSizePx, dialSizePx, Gravity.CENTER))
            innerCol.addView(dialArea)

            // Controls nicely grouped in the lower half with bottom-anchored primary buttons
            val middleWrap = FrameLayout(context).apply {
                layoutParams = if (isStopwatchTab) {
                    LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.9f).apply {
                        bottomMargin = KitCompat.dp(context, 14)
                    }
                } else {
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = KitCompat.dp(context, 16)
                    }
                }
            }
            middleWrap.addView(controlsCard)
            innerCol.addView(middleWrap)
            innerCol.addView(actionBar)

            outer.addView(innerCol)
            contentHost.addView(outer)
        }

        updatePrimaryButton()
        updateReadout()
    }

    private fun buildDialBlock(sizePx: Int): FrameLayout {
        val frame = FrameLayout(context).apply {
            layoutParams = LayoutParams(sizePx, sizePx)
        }
        val dial = TimerDialView(context, cardBg, cardBorder, c.accent, c.muted)
        dialView = dial
        frame.addView(dial, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // Full-width centered container prevents ANY clipping ("05:0" bug fixed!)
        val centerText = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(KitCompat.dp(context, 24), 0, KitCompat.dp(context, 24), 0)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        }
        val tv = TextView(context).apply {
            text = if (isStopwatchTab) "00:00.0" else "05:00"
            setTextColor(c.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, when {
                isStopwatchTab && useTwoColumns -> 40f
                isStopwatchTab -> 36f
                useTwoColumns || isTabletPortrait -> 52f
                else -> 46f
            })
            typeface = KitCompat.thinTypeface()
            gravity = Gravity.CENTER
            maxLines = 1
            includeFontPadding = false
            if (Build.VERSION.SDK_INT >= 21) {
                fontFeatureSettings = "tnum"
            }
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val st = TextView(context).apply {
            text = context.getString(R.string.mini_timer_ready)
            setTextColor(c.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(KitCompat.dp(context, 12), KitCompat.dp(context, 4), KitCompat.dp(context, 12), KitCompat.dp(context, 4))
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(KitCompat.withAlpha(c.accent, 0x1F), KitCompat.dpF(context, 10f))
            )
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = KitCompat.dp(context, 10)
            }
        }
        readoutView = tv
        statusView = st
        centerText.addView(tv)
        centerText.addView(st)
        frame.addView(centerText)
        return frame
    }

    private fun buildMiddlePanel(): View {
        if (!isStopwatchTab) {
            val presetCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(KitCompat.dp(context, 14), KitCompat.dp(context, 14), KitCompat.dp(context, 14), KitCompat.dp(context, 14))
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundRectDrawable(cardBg, KitCompat.dpF(context, 20f), KitCompat.dp(context, 1), cardBorder)
                )
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    if (useTwoColumns) bottomMargin = KitCompat.dp(context, 14)
                }
            }

            // Duration presets
            val presetsRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = KitCompat.dp(context, 10)
                }
            }
            for (min in listOf(1, 3, 5, 10, 15)) {
                val active = !timerRunning && timerDurationMs == min * 60_000L
                val chip = TextView(context).apply {
                    text = "${min}м"
                    setTextColor(if (active) c.accentText else c.fg)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    typeface = KitCompat.boldTypeface()
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    minimumHeight = KitCompat.dp(context, 48)
                    val bg = if (active) {
                        KitCompat.createRoundRectDrawable(c.accent, KitCompat.dpF(context, 13f))
                    } else {
                        KitCompat.createRoundRectDrawable(chipBg, KitCompat.dpF(context, 13f), KitCompat.dp(context, 1), cardBorder)
                    }
                    KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, bg, cornerRadiusDp = 13f))
                    layoutParams = LayoutParams(0, KitCompat.dp(context, 48), 1f).apply {
                        setMargins(KitCompat.dp(context, 3), 0, KitCompat.dp(context, 3), 0)
                    }
                    setOnClickListener {
                        timerRunning = false
                        timerFinished = false
                        timerDurationMs = min * 60_000L
                        timerRemainingMs = timerDurationMs
                        renderBody()
                    }
                }
                presetsRow.addView(chip)
            }
            presetCard.addView(presetsRow)

            // Fine steppers
            val stepRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            val steps = listOf("−1м" to -60_000L, "−10с" to -10_000L, "+10с" to 10_000L, "+1м" to 60_000L)
            steps.forEachIndexed { idx, (label, delta) ->
                val btn = TextView(context).apply {
                    text = label
                    setTextColor(c.fg)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = KitCompat.boldTypeface()
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    minimumHeight = KitCompat.dp(context, 48)
                    val bg = KitCompat.createRoundRectDrawable(chipBg, KitCompat.dpF(context, 13f), KitCompat.dp(context, 1), cardBorder)
                    KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, bg, cornerRadiusDp = 13f))
                    layoutParams = LayoutParams(0, KitCompat.dp(context, 48), 1f).apply {
                        if (idx > 0) leftMargin = KitCompat.dp(context, 6)
                    }
                    setOnClickListener {
                        if (!timerRunning) {
                            timerFinished = false
                            timerRemainingMs = (timerRemainingMs + delta).coerceIn(10_000L, 99 * 60_000L)
                            timerDurationMs = timerRemainingMs
                            updateReadout()
                        }
                    }
                }
                stepRow.addView(btn)
            }
            presetCard.addView(stepRow)
            return presetCard
        } else {
            val lapsCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(KitCompat.dp(context, 16), KitCompat.dp(context, 12), KitCompat.dp(context, 16), KitCompat.dp(context, 12))
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundRectDrawable(cardBg, KitCompat.dpF(context, 20f), KitCompat.dp(context, 1), cardBorder)
                )
                layoutParams = if (useTwoColumns) {
                    LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 220)).apply {
                        bottomMargin = KitCompat.dp(context, 14)
                    }
                } else {
                    FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
                }
            }
            lapsCard.addView(TextView(context).apply {
                text = context.getString(R.string.mini_timer_laps_title).uppercase()
                setTextColor(c.accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = KitCompat.boldTypeface()
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = KitCompat.dp(context, 6)
                }
            })
            val emptyTv = TextView(context).apply {
                text = context.getString(R.string.mini_timer_no_laps)
                setTextColor(c.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                gravity = Gravity.CENTER
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            }
            lapEmptyView = emptyTv
            lapsCard.addView(emptyTv)

            val scroll = ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            }
            val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            lapContainer = list
            scroll.addView(list)
            lapsCard.addView(scroll)
            refreshLaps()
            return lapsCard
        }
    }

    private fun buildBottomActions(): LinearLayout {
        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val mainBtn = createActionButton(context.getString(R.string.mini_start), primary = true) {
            if (!isStopwatchTab) {
                if (timerRunning) {
                    timerRemainingMs = (timerEndElapsed - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                    timerRunning = false
                } else {
                    if (timerRemainingMs <= 0L) timerRemainingMs = timerDurationMs
                    timerFinished = false
                    timerEndElapsed = SystemClock.elapsedRealtime() + timerRemainingMs
                    timerRunning = true
                    startTicker()
                }
            } else {
                if (swRunning) {
                    swAccumulatedMs += SystemClock.elapsedRealtime() - swStartElapsed
                    swRunning = false
                } else {
                    swStartElapsed = SystemClock.elapsedRealtime()
                    swRunning = true
                    startTicker()
                }
            }
            updatePrimaryButton()
            updateReadout()
        }
        primaryBtn = mainBtn
        controls.addView(mainBtn)
        controls.addView(View(context).apply { layoutParams = LayoutParams(KitCompat.dp(context, 10), 1) })

        if (isStopwatchTab) {
            controls.addView(createActionButton(context.getString(R.string.mini_lap), primary = false) {
                if (swRunning) {
                    val elapsed = swAccumulatedMs + (SystemClock.elapsedRealtime() - swStartElapsed)
                    if (laps.size >= 30) laps.removeAt(laps.lastIndex)
                    laps.add(0, elapsed)
                    refreshLaps()
                }
            })
            controls.addView(View(context).apply { layoutParams = LayoutParams(KitCompat.dp(context, 10), 1) })
        }

        controls.addView(createActionButton(context.getString(R.string.mini_reset), primary = false) {
            if (!isStopwatchTab) {
                timerRunning = false
                timerFinished = false
                timerRemainingMs = timerDurationMs
            } else {
                swRunning = false
                swAccumulatedMs = 0L
                laps.clear()
                refreshLaps()
            }
            updatePrimaryButton()
            updateReadout()
        })
        return controls
    }

    private fun createActionButton(label: String, primary: Boolean, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label
        setTextColor(if (primary) c.accentText else c.fg)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
        typeface = KitCompat.boldTypeface()
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        minimumHeight = KitCompat.dp(context, 54)
        val bg = KitCompat.createRoundRectDrawable(
            if (primary) c.accent else cardBg,
            KitCompat.dpF(context, 18f),
            KitCompat.dp(context, 1),
            if (primary) 0 else cardBorder
        )
        KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, bg, cornerRadiusDp = 18f))
        layoutParams = LayoutParams(0, KitCompat.dp(context, 54), 1f)
        setOnClickListener { onClick() }
    }

    private fun startTicker() {
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    private fun updatePrimaryButton() {
        val active = if (isStopwatchTab) swRunning else timerRunning
        primaryBtn?.text = context.getString(if (active) R.string.mini_pause else R.string.mini_start)
    }

    private fun updateReadout() {
        val tv = readoutView ?: return
        val st = statusView
        if (!isStopwatchTab) {
            val totalSec = ((timerRemainingMs + 999L) / 1000L).coerceAtLeast(0L)
            val m = totalSec / 60L
            val s = totalSec % 60L
            tv.text = String.format(Locale.US, "%02d:%02d", m, s)
            st?.text = when {
                timerFinished -> context.getString(R.string.mini_timer_done)
                timerRunning -> context.getString(R.string.mini_timer_running)
                timerRemainingMs < timerDurationMs -> context.getString(R.string.mini_timer_paused)
                else -> context.getString(R.string.mini_timer_ready)
            }
            val frac = if (timerDurationMs > 0L) (timerRemainingMs.toFloat() / timerDurationMs.toFloat()).coerceIn(0f, 1f) else 0f
            dialView?.setProgress(frac, active = timerRunning)
        } else {
            val elapsed = if (swRunning) {
                swAccumulatedMs + (SystemClock.elapsedRealtime() - swStartElapsed)
            } else {
                swAccumulatedMs
            }
            tv.text = formatStopwatch(elapsed)
            st?.text = when {
                swRunning -> context.getString(R.string.mini_timer_sw_running)
                elapsed > 0L -> context.getString(R.string.mini_timer_paused)
                else -> context.getString(R.string.mini_timer_ready)
            }
            val secFrac = ((elapsed % 60_000L).toFloat() / 60_000f).coerceIn(0f, 1f)
            dialView?.setProgress(secFrac, active = swRunning)
        }
    }

    private fun formatStopwatch(ms: Long): String {
        val totalTenths = (ms / 100L).coerceAtLeast(0L)
        val tenths = totalTenths % 10L
        val totalSec = totalTenths / 10L
        val sec = totalSec % 60L
        val min = totalSec / 60L
        return String.format(Locale.US, "%02d:%02d.%d", min, sec, tenths)
    }

    private fun refreshLaps() {
        val list = lapContainer ?: return
        list.removeAllViews()
        lapEmptyView?.visibility = if (laps.isEmpty()) View.VISIBLE else View.GONE
        laps.forEachIndexed { idx, ms ->
            val num = laps.size - idx
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(KitCompat.dp(context, 8), KitCompat.dp(context, 8), KitCompat.dp(context, 8), KitCompat.dp(context, 8))
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            }
            row.addView(TextView(context).apply {
                text = context.getString(R.string.mini_lap_fmt, num)
                setTextColor(c.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(context).apply {
                text = formatStopwatch(ms)
                setTextColor(c.fg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                typeface = KitCompat.boldTypeface()
            })
            list.addView(row)
            if (idx < laps.lastIndex) {
                list.addView(View(context).apply {
                    setBackgroundColor(cardBorder)
                    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 1))
                })
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun onTimerFinished() {
        updatePrimaryButton()
        updateReadout()
        Toast.makeText(context, R.string.mini_timer_done, Toast.LENGTH_LONG).show()
        try {
            val tg = ToneGenerator(AudioManager.STREAM_ALARM, 80)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 600)
            handler.postDelayed({ try { tg.release() } catch (_: Throwable) {} }, 800L)
        } catch (_: Throwable) {
        }
        try {
            val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= 26) {
                vib?.vibrate(VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                vib?.vibrate(450L)
            }
        } catch (_: Throwable) {
        }
    }

    /** Sleek precision watch dial with subtle tick marks, thin progress arc, and glowing tip dot. */
    private class TimerDialView(
        context: Context,
        private val surfaceColor: Int,
        private val borderColor: Int,
        private val accentColor: Int,
        private val tickColor: Int
    ) : View(context) {

        private var progress = 1f
        private var isActive = false
        private val rect = RectF()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = surfaceColor
        }
        private val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = borderColor
            strokeWidth = KitCompat.dpF(context, 1f)
        }
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = KitCompat.withAlpha(accentColor, 0x26)
            strokeCap = Paint.Cap.ROUND
        }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accentColor
            strokeCap = Paint.Cap.ROUND
        }
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = KitCompat.withAlpha(tickColor, 0x44)
            strokeCap = Paint.Cap.ROUND
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        private val dotGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = KitCompat.withAlpha(accentColor, 0x66)
        }

        fun setProgress(value: Float, active: Boolean) {
            val clamped = value.coerceIn(0f, 1f)
            if (Math.abs(clamped - progress) > 0.002f || active != isActive) {
                progress = clamped
                isActive = active
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val size = minOf(w, h)
            val cx = w / 2f
            val cy = h / 2f
            val stroke = KitCompat.dpF(context, 6f)
            val arcRadius = (size / 2f) - KitCompat.dpF(context, 14f)
            val innerRadius = arcRadius - KitCompat.dpF(context, 20f)

            // Soft inner face with crisp hairline ring
            canvas.drawCircle(cx, cy, innerRadius, fillPaint)
            canvas.drawCircle(cx, cy, innerRadius, innerBorderPaint)

            // Subtle watch ticks around perimeter between arc and inner face
            val tickOuter = arcRadius - KitCompat.dpF(context, 9f)
            for (i in 0 until 60) {
                val major = i % 5 == 0
                val tickInner = tickOuter - KitCompat.dpF(context, if (major) 7f else 3.5f)
                val angle = Math.toRadians(i * 6.0 - 90.0)
                val cos = Math.cos(angle).toFloat()
                val sin = Math.sin(angle).toFloat()
                tickPaint.strokeWidth = KitCompat.dpF(context, if (major) 1.6f else 1f)
                canvas.drawLine(
                    cx + cos * tickInner,
                    cy + sin * tickInner,
                    cx + cos * tickOuter,
                    cy + sin * tickOuter,
                    tickPaint
                )
            }

            // Thin background track & active arc
            rect.set(cx - arcRadius, cy - arcRadius, cx + arcRadius, cy + arcRadius)
            trackPaint.strokeWidth = stroke
            arcPaint.strokeWidth = stroke
            canvas.drawArc(rect, 0f, 360f, false, trackPaint)
            if (progress > 0f) {
                val sweep = progress * 360f
                canvas.drawArc(rect, -90f, sweep, false, arcPaint)
                // Crisp tip dot
                val tipAngle = Math.toRadians(-90.0 + sweep.toDouble())
                val tx = cx + (Math.cos(tipAngle) * arcRadius).toFloat()
                val ty = cy + (Math.sin(tipAngle) * arcRadius).toFloat()
                if (isActive) {
                    canvas.drawCircle(tx, ty, KitCompat.dpF(context, 10f), dotGlowPaint)
                }
                canvas.drawCircle(tx, ty, KitCompat.dpF(context, 5.5f), dotPaint)
            }
        }
    }
}
