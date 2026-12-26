package com.example.ui.mini

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.R
import com.example.data.LauncherPrefs
import com.example.ui.KitCompat
import com.example.ui.KitIcon
import com.example.ui.SystemInsets
import com.example.ui.VectorIconDrawable
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * Redesigned responsive Calendar mini-app (API 19 KitKat through API 37, zero permissions).
 * Fixes Russian genitive date grammar ("26 декабря 2026"), removes duplicate '+' buttons,
 * aligns month navigation cleanly, boosts AMOLED/dark contrast, and adapts to phones & landscape tablets.
 */
class MiniCalendarView(
    context: Context,
    private val prefs: LauncherPrefs,
    private val onClose: () -> Unit
) : LinearLayout(context), MiniAppScreen {

    private val c = MiniApps.colors(prefs)
    private val cardBg = if (c.isDark) 0xFF14111F.toInt() else Color.WHITE
    private val cardBorder = if (c.isDark) KitCompat.withAlpha(c.accent, 0x38) else 0x1F000000

    private val monthNamesNom = arrayOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
    )
    private val monthNamesGen = arrayOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    )
    private val dayNamesShort = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    private val dayNamesFull = arrayOf(
        "Воскресенье", "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота"
    )

    private val todayCal = Calendar.getInstance()
    private var displayYear = todayCal.get(Calendar.YEAR)
    private var displayMonth = todayCal.get(Calendar.MONTH)
    private var selectedYear = displayYear
    private var selectedMonth = displayMonth
    private var selectedDay = todayCal.get(Calendar.DAY_OF_MONTH)

    private var useTwoColumns = false
    private var isTabletPortrait = false
    private var rebuildPending = false

    private val eventsByDate = HashMap<String, MutableList<String>>()
    private val contentHost = FrameLayout(context)

    private var monthTitle: TextView? = null
    private var calendarGrid: LinearLayout? = null
    private var eventsHeader: TextView? = null
    private var eventsDow: TextView? = null
    private var eventsContainer: LinearLayout? = null

    init {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        isFocusable = true
        setBackgroundColor(c.bg)
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )

        loadEvents()

        // Clean top header with single "Сегодня" pill (no duplicate '+' button!)
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(KitCompat.dp(context, 4), KitCompat.dp(context, 8), KitCompat.dp(context, 14), KitCompat.dp(context, 6))
        }
        header.addView(FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(R.string.cd_close)
            val sz = KitCompat.dp(context, 48)
            layoutParams = LayoutParams(sz, sz)
            addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.BACK, c.fg))
                val iSz = KitCompat.dp(context, 22)
                layoutParams = FrameLayout.LayoutParams(iSz, iSz, Gravity.CENTER)
            })
            KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 24f))
            setOnClickListener { onClose() }
        })
        header.addView(TextView(context).apply {
            text = context.getString(R.string.mini_calendar_title)
            setTextColor(c.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = KitCompat.thinTypeface()
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = KitCompat.dp(context, 6)
            }
        })
        header.addView(TextView(context).apply {
            text = context.getString(R.string.mini_cal_today)
            setTextColor(c.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 48)
            setPadding(KitCompat.dp(context, 14), 0, KitCompat.dp(context, 14), 0)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(
                    context,
                    KitCompat.createRoundRectDrawable(
                        KitCompat.withAlpha(c.accent, 0x1F),
                        KitCompat.dpF(context, 14f),
                        KitCompat.dp(context, 1),
                        KitCompat.withAlpha(c.accent, 0x55)
                    ),
                    cornerRadiusDp = 14f
                )
            )
            setOnClickListener { jumpToToday() }
        })
        addView(header)

        contentHost.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        addView(contentHost)

        buildLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val wideNow = w >= KitCompat.dp(context, 640) && w > h
        val tabPortNow = w >= KitCompat.dp(context, 560) && !wideNow
        if (wideNow != useTwoColumns || tabPortNow != isTabletPortrait) {
            useTwoColumns = wideNow
            isTabletPortrait = tabPortNow
            if (!rebuildPending) {
                rebuildPending = true
                post {
                    rebuildPending = false
                    buildLayout()
                }
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun buildLayout() {
        contentHost.removeAllViews()
        val monthCard = buildMonthCard()
        val agendaPanel = buildAgendaPanel()

        if (useTwoColumns) {
            // Landscape tablet: month grid left, day agenda right
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(KitCompat.dp(context, 20), KitCompat.dp(context, 6), KitCompat.dp(context, 20), KitCompat.dp(context, 20))
                layoutParams = FrameLayout.LayoutParams(
                    KitCompat.dp(context, 1000).coerceAtMost(resources.displayMetrics.widthPixels),
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
            }
            val leftWrap = FrameLayout(context).apply {
                layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1.15f).apply {
                    rightMargin = KitCompat.dp(context, 16)
                }
            }
            leftWrap.addView(monthCard, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP))

            agendaPanel.layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 0.95f)
            row.addView(leftWrap)
            row.addView(agendaPanel)
            contentHost.addView(row)
        } else {
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(KitCompat.dp(context, 16), KitCompat.dp(context, 4), KitCompat.dp(context, 16), KitCompat.dp(context, 16))
                layoutParams = FrameLayout.LayoutParams(
                    if (isTabletPortrait) KitCompat.dp(context, 560) else FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER_HORIZONTAL
                )
            }
            monthCard.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(context, 16)
            }
            agendaPanel.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            col.addView(monthCard)
            col.addView(agendaPanel)
            contentHost.addView(col)
        }

        renderCalendar()
        renderEvents()
    }

    private fun buildMonthCard(): LinearLayout {
        val monthCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(KitCompat.dp(context, 14), KitCompat.dp(context, 12), KitCompat.dp(context, 14), KitCompat.dp(context, 14))
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(cardBg, KitCompat.dpF(context, 22f), KitCompat.dp(context, 1), cardBorder)
            )
        }

        // Clean symmetric month bar: "Декабрь 2026" on left, "‹  ›" on right
        val navRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(context, 10)
            }
        }
        val title = TextView(context).apply {
            setTextColor(c.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = KitCompat.boldTypeface()
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = KitCompat.dp(context, 6)
            }
        }
        monthTitle = title
        navRow.addView(title)
        navRow.addView(createNavButton("‹") { shiftMonth(-1) })
        navRow.addView(View(context).apply { layoutParams = LayoutParams(KitCompat.dp(context, 4), 1) })
        navRow.addView(createNavButton("›") { shiftMonth(1) })
        monthCard.addView(navRow)

        // Day-of-week header
        val dowRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(context, 6)
            }
        }
        for (i in dayNamesShort.indices) {
            dowRow.addView(TextView(context).apply {
                text = dayNamesShort[i]
                setTextColor(if (i >= 5) c.accent else c.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = KitCompat.boldTypeface()
                gravity = Gravity.CENTER
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        monthCard.addView(dowRow)
        monthCard.addView(View(context).apply {
            setBackgroundColor(cardBorder)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 1)).apply {
                bottomMargin = KitCompat.dp(context, 6)
            }
        })

        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        calendarGrid = grid
        monthCard.addView(grid)
        return monthCard
    }

    private fun buildAgendaPanel(): LinearLayout {
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val evHeaderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(KitCompat.dp(context, 2), 0, KitCompat.dp(context, 2), KitCompat.dp(context, 10))
        }
        val dateCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val header = TextView(context).apply {
            setTextColor(c.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = KitCompat.boldTypeface()
        }
        val dow = TextView(context).apply {
            setTextColor(c.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = KitCompat.dp(context, 1)
            }
        }
        eventsHeader = header
        eventsDow = dow
        dateCol.addView(header)
        dateCol.addView(dow)

        val addEventPill = TextView(context).apply {
            text = "+ ${context.getString(R.string.mini_cal_add)}"
            setTextColor(c.accentText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 48)
            setPadding(KitCompat.dp(context, 16), 0, KitCompat.dp(context, 16), 0)
            val bg = KitCompat.createRoundRectDrawable(c.accent, KitCompat.dpF(context, 16f))
            KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, bg, cornerRadiusDp = 16f))
            setOnClickListener { showAddEventDialog() }
        }
        evHeaderRow.addView(dateCol)
        evHeaderRow.addView(addEventPill)
        panel.addView(evHeaderRow)

        val scroll = ScrollView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            isVerticalScrollBarEnabled = false
        }
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, KitCompat.dp(context, 16))
        }
        eventsContainer = container
        scroll.addView(container)
        panel.addView(scroll)
        return panel
    }

    private fun createNavButton(symbol: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = symbol
        setTextColor(c.fg)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        val sz = KitCompat.dp(context, 48)
        layoutParams = LayoutParams(sz, sz)
        KitCompat.setBackgroundCompat(
            this,
            KitCompat.createRippleOrSelector(
                context,
                KitCompat.createCircleDrawable(KitCompat.withAlpha(c.accent, 0x18), KitCompat.dp(context, 1), cardBorder),
                cornerRadiusDp = 24f
            )
        )
        setOnClickListener { onClick() }
    }

    private fun shiftMonth(delta: Int) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, delta)
        }
        displayYear = cal.get(Calendar.YEAR)
        displayMonth = cal.get(Calendar.MONTH)
        renderCalendar()
    }

    private fun jumpToToday() {
        val now = Calendar.getInstance()
        displayYear = now.get(Calendar.YEAR)
        displayMonth = now.get(Calendar.MONTH)
        selectedYear = displayYear
        selectedMonth = displayMonth
        selectedDay = now.get(Calendar.DAY_OF_MONTH)
        renderCalendar()
        renderEvents()
    }

    private fun dateKey(y: Int, m: Int, d: Int): String =
        String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)

    private fun renderCalendar() {
        monthTitle?.text = "${monthNamesNom[displayMonth]} $displayYear"
        val grid = calendarGrid ?: return
        grid.removeAllViews()

        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstDow = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val totalCells = ((firstDow + daysInMonth + 6) / 7) * 7
        val rowCount = totalCells / 7
        val todayY = todayCal.get(Calendar.YEAR)
        val todayM = todayCal.get(Calendar.MONTH)
        val todayD = todayCal.get(Calendar.DAY_OF_MONTH)
        val cellH = KitCompat.dp(context, if (useTwoColumns) 48 else 50)

        for (r in 0 until rowCount) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            }
            for (col in 0 until 7) {
                val dayNum = (r * 7 + col) - firstDow + 1
                val cellLp = LayoutParams(0, cellH, 1f)
                if (dayNum in 1..daysInMonth) {
                    val isToday = displayYear == todayY && displayMonth == todayM && dayNum == todayD
                    val isSelected = displayYear == selectedYear && displayMonth == selectedMonth && dayNum == selectedDay
                    val eventCount = eventsByDate[dateKey(displayYear, displayMonth, dayNum)]?.size ?: 0

                    val cell = FrameLayout(context).apply {
                        isClickable = true
                        isFocusable = true
                        contentDescription = "$dayNum ${monthNamesGen[displayMonth]}"
                        layoutParams = cellLp
                        setOnClickListener {
                            selectedYear = displayYear
                            selectedMonth = displayMonth
                            selectedDay = dayNum
                            renderCalendar()
                            renderEvents()
                        }
                    }

                    val pillBg = when {
                        isSelected -> KitCompat.createCircleDrawable(c.accent, 0, Color.TRANSPARENT)
                        isToday -> KitCompat.createCircleDrawable(
                            KitCompat.withAlpha(c.accent, 0x22),
                            KitCompat.dp(context, 1.5f).coerceAtLeast(1),
                            c.accent
                        )
                        else -> null
                    }
                    val circleWrap = FrameLayout(context).apply {
                        val sz = KitCompat.dp(context, 40)
                        layoutParams = FrameLayout.LayoutParams(sz, sz, Gravity.CENTER)
                        if (pillBg != null) {
                            KitCompat.setBackgroundCompat(this, pillBg)
                        }
                        addView(TextView(context).apply {
                            text = dayNum.toString()
                            setTextColor(
                                when {
                                    isSelected -> c.accentText
                                    isToday -> c.accent
                                    col >= 5 -> if (c.isDark) 0xFFD8B4FE.toInt() else c.accent
                                    else -> c.fg
                                }
                            )
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                            typeface = if (isSelected || isToday) KitCompat.boldTypeface() else KitCompat.regularTypeface()
                            gravity = Gravity.CENTER
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                                Gravity.CENTER
                            )
                        })
                    }
                    cell.addView(circleWrap)

                    if (eventCount > 0) {
                        val dots = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                            ).apply {
                                bottomMargin = KitCompat.dp(context, 4)
                            }
                        }
                        val shown = eventCount.coerceAtMost(3)
                        for (d in 0 until shown) {
                            val dotSz = KitCompat.dp(context, 4.5f.toInt().coerceAtLeast(4))
                            dots.addView(View(context).apply {
                                layoutParams = LayoutParams(dotSz, dotSz).apply {
                                    if (d > 0) leftMargin = KitCompat.dp(context, 2)
                                }
                                KitCompat.setBackgroundCompat(
                                    this,
                                    KitCompat.createCircleDrawable(if (isSelected) c.accentText else c.accent, 0, Color.TRANSPARENT)
                                )
                            })
                        }
                        cell.addView(dots)
                    }
                    row.addView(cell)
                } else {
                    row.addView(View(context).apply { layoutParams = cellLp })
                }
            }
            grid.addView(row)
        }
    }

    private fun renderEvents() {
        val key = dateKey(selectedYear, selectedMonth, selectedDay)
        eventsHeader?.text = "$selectedDay ${monthNamesGen[selectedMonth]} $selectedYear"
        val selCal = Calendar.getInstance().apply {
            set(selectedYear, selectedMonth, selectedDay)
        }
        eventsDow?.text = dayNamesFull[(selCal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]

        val container = eventsContainer ?: return
        container.removeAllViews()

        val list = eventsByDate[key]
        if (list.isNullOrEmpty()) {
            val emptyCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(KitCompat.dp(context, 20), KitCompat.dp(context, 30), KitCompat.dp(context, 20), KitCompat.dp(context, 30))
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundRectDrawable(cardBg, KitCompat.dpF(context, 18f), KitCompat.dp(context, 1), cardBorder)
                )
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            }
            emptyCard.addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.CHECK, KitCompat.withAlpha(c.accent, 0xAA)))
                val sz = KitCompat.dp(context, 30)
                layoutParams = LayoutParams(sz, sz).apply {
                    bottomMargin = KitCompat.dp(context, 8)
                }
            })
            emptyCard.addView(TextView(context).apply {
                text = context.getString(R.string.mini_cal_no_events)
                setTextColor(c.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
            })
            container.addView(emptyCard)
            return
        }

        list.forEachIndexed { idx, eventTitle ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(KitCompat.dp(context, 10), KitCompat.dp(context, 10), KitCompat.dp(context, 4), KitCompat.dp(context, 10))
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundRectDrawable(cardBg, KitCompat.dpF(context, 16f), KitCompat.dp(context, 1), cardBorder)
                )
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = KitCompat.dp(context, 8)
                }
            }
            row.addView(View(context).apply {
                layoutParams = LayoutParams(KitCompat.dp(context, 4), KitCompat.dp(context, 28)).apply {
                    rightMargin = KitCompat.dp(context, 12)
                }
                KitCompat.setBackgroundCompat(this, KitCompat.createRoundRectDrawable(c.accent, KitCompat.dpF(context, 2f)))
            })
            row.addView(TextView(context).apply {
                text = eventTitle
                setTextColor(c.fg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = KitCompat.regularTypeface()
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(FrameLayout(context).apply {
                isClickable = true
                isFocusable = true
                contentDescription = context.getString(R.string.mini_notes_delete)
                val sz = KitCompat.dp(context, 48)
                layoutParams = LayoutParams(sz, sz)
                addView(ImageView(context).apply {
                    setImageDrawable(VectorIconDrawable(KitIcon.TRASH, 0xFFEF5350.toInt()))
                    val iSz = KitCompat.dp(context, 18)
                    layoutParams = FrameLayout.LayoutParams(iSz, iSz, Gravity.CENTER)
                })
                KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 24f))
                setOnClickListener { confirmDeleteEvent(key, idx) }
            })
            container.addView(row)
        }
    }

    private fun showAddEventDialog() {
        val input = EditText(context).apply {
            hint = context.getString(R.string.mini_cal_event_hint)
            isSingleLine = true
            setPadding(KitCompat.dp(context, 16), KitCompat.dp(context, 12), KitCompat.dp(context, 16), KitCompat.dp(context, 12))
        }
        val themeRes = if (c.isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        AlertDialog.Builder(context, themeRes)
            .setTitle("${context.getString(R.string.mini_cal_add_event)} ($selectedDay ${monthNamesGen[selectedMonth]})")
            .setView(input)
            .setPositiveButton(R.string.mini_cal_add) { _, _ ->
                val text = input.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    val key = dateKey(selectedYear, selectedMonth, selectedDay)
                    eventsByDate.getOrPut(key) { ArrayList() }.add(text)
                    saveEvents()
                    renderCalendar()
                    renderEvents()
                }
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun confirmDeleteEvent(key: String, idx: Int) {
        val themeRes = if (c.isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        AlertDialog.Builder(context, themeRes)
            .setMessage(R.string.mini_cal_delete_confirm)
            .setPositiveButton(R.string.mini_notes_delete) { _, _ ->
                val list = eventsByDate[key] ?: return@setPositiveButton
                if (idx in list.indices) {
                    list.removeAt(idx)
                    if (list.isEmpty()) eventsByDate.remove(key)
                    saveEvents()
                    renderCalendar()
                    renderEvents()
                }
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun loadEvents() {
        eventsByDate.clear()
        try {
            val root = JSONObject(prefs.getCalendarJson())
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = root.optJSONArray(k) ?: continue
                val list = ArrayList<String>(arr.length())
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "")
                    if (v.isNotEmpty()) list.add(v)
                }
                if (list.isNotEmpty()) eventsByDate[k] = list
            }
        } catch (_: Exception) {
        }
    }

    private fun saveEvents() {
        val root = JSONObject()
        for ((k, list) in eventsByDate) {
            if (list.isEmpty()) continue
            val arr = JSONArray()
            for (item in list) arr.put(item)
            root.put(k, arr)
        }
        prefs.saveCalendarJson(root.toString())
    }

    override fun applyInsets(insets: SystemInsets) {
        setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }
}
