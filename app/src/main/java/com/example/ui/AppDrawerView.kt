package com.example.ui

import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.data.AppRepository
import com.example.data.LauncherPrefs
import com.example.model.AppEntry
import com.example.model.DrawerTab
import com.example.model.DrawerTheme
import com.example.model.IconStyle
import java.text.Collator
import java.util.Locale

/**
 * High-performance translucent App Drawer built with GridView + ViewHolder.
 * Supports instant offline search, A-Z/Z-A sorting, Favorites & Hidden tabs,
 * and dark/light KitKat styling. Runs smoothly even on 512 MB RAM Android 4.4 phones.
 */
class AppDrawerView(
    context: Context,
    private val prefs: LauncherPrefs,
    private val repo: AppRepository
) : LinearLayout(context) {

    var onCloseClick: (() -> Unit)? = null
    var onSettingsClick: (() -> Unit)? = null
    var onRefreshClick: (() -> Unit)? = null
    var onAppClick: ((AppEntry) -> Unit)? = null
    var onAppLongClick: ((AppEntry) -> Unit)? = null
    var onDragProgress: ((Float) -> Unit)? = null

    private var pullDownStartY = -1f
    private var isPullingToClose = false
    private var pullSpringHandle: KitSpring.Handle? = null

    private val titleText: TextView
    private val countPill: TextView
    private val sortIcon: ImageView
    private val sortBtn: FrameLayout
    private val refreshBtn: FrameLayout
    private val refreshIcon: ImageView
    private val settingsBtn: FrameLayout
    private val settingsIcon: ImageView
    private val closeBtn: FrameLayout
    private val closeIcon: ImageView

    private val searchContainer: LinearLayout
    private val searchIcon: ImageView
    private val searchInput: EditText
    private val clearSearchBtn: FrameLayout
    private val clearSearchIcon: ImageView

    private val tabsRow: LinearLayout
    private val tabAll: TextView
    private val tabFav: TextView
    private val tabHidden: TextView

    private val gridContainer: FrameLayout
    private val gridView: GridView
    private val emptyState: LinearLayout
    private val emptyIcon: ImageView
    private val emptyText: TextView

    private val adapter = DrawerAdapter()
    private var allApps: List<AppEntry> = emptyList()
    private var filteredApps: List<AppEntry> = emptyList()
    private var activeTab: DrawerTab = DrawerTab.ALL
    private var query: String = ""
    private var isDark = true
    private var accentColor = 0xFF33B5E5.toInt()
    private var currentInsets = SystemInsets(0, 0, 0, 0)

    init {
        orientation = LinearLayout.VERTICAL
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        isClickable = true
        isFocusable = true

        // 1. Header bar
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 4)
            )
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        titleText = TextView(context).apply {
            text = context.getString(R.string.drawer_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = KitCompat.thinTypeface()
        }
        countPill = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = KitCompat.boldTypeface()
            setPadding(
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 2)
            )
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                leftMargin = KitCompat.dp(context, 8)
            }
        }
        titleCol.addView(titleText)
        titleCol.addView(countPill)

        sortIcon = ImageView(context)
        sortBtn = createHeaderIconButton(sortIcon, R.string.cd_sort) {
            prefs.sortAscending = !prefs.sortAscending
            applyFilter()
        }
        refreshIcon = ImageView(context)
        refreshBtn = createHeaderIconButton(refreshIcon, R.string.menu_refresh) {
            onRefreshClick?.invoke()
        }
        settingsIcon = ImageView(context)
        settingsBtn = createHeaderIconButton(settingsIcon, R.string.cd_settings) {
            hideKeyboard()
            onSettingsClick?.invoke()
        }
        closeIcon = ImageView(context)
        closeBtn = createHeaderIconButton(closeIcon, R.string.cd_close) {
            hideKeyboard()
            onCloseClick?.invoke()
        }

        header.addView(titleCol)
        header.addView(sortBtn)
        header.addView(refreshBtn)
        header.addView(settingsBtn)
        header.addView(closeBtn)
        addView(header)

        // 2. Live search input bar
        searchContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = KitCompat.dp(context, 48)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 48)).apply {
                setMargins(
                    KitCompat.dp(context, 16),
                    KitCompat.dp(context, 6),
                    KitCompat.dp(context, 16),
                    KitCompat.dp(context, 8)
                )
            }
            setPadding(KitCompat.dp(context, 14), 0, KitCompat.dp(context, 4), 0)
        }
        searchIcon = ImageView(context).apply {
            val sz = KitCompat.dp(context, 20)
            layoutParams = LayoutParams(sz, sz).apply {
                rightMargin = KitCompat.dp(context, 10)
            }
        }
        searchInput = EditText(context).apply {
            hint = context.getString(R.string.search_hint)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = KitCompat.regularTypeface()
            isSingleLine = true
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, KitCompat.dp(context, 6), 0, KitCompat.dp(context, 6))
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    query = s?.toString()?.trim().orEmpty()
                    clearSearchBtn.visibility = if (query.isNotEmpty()) View.VISIBLE else View.GONE
                    applyFilter()
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        clearSearchIcon = ImageView(context).apply {
            val sz = KitCompat.dp(context, 18)
            layoutParams = FrameLayout.LayoutParams(sz, sz, Gravity.CENTER)
        }
        clearSearchBtn = FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(R.string.cd_close)
            visibility = View.GONE
            val sz = KitCompat.dp(context, 48)
            layoutParams = LayoutParams(sz, sz)
            addView(clearSearchIcon)
            setOnClickListener { searchInput.setText("") }
        }
        searchContainer.addView(searchIcon)
        searchContainer.addView(searchInput)
        searchContainer.addView(clearSearchBtn)
        addView(searchContainer)

        // 3. Filter Tabs row
        tabsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                KitCompat.dp(context, 16),
                0,
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 10)
            )
        }
        tabAll = createTabPill(R.string.tab_all, DrawerTab.ALL)
        tabFav = createTabPill(R.string.tab_favorites, DrawerTab.FAVORITES)
        tabHidden = createTabPill(R.string.tab_hidden, DrawerTab.HIDDEN)
        tabsRow.addView(tabAll)
        tabsRow.addView(tabFav)
        tabsRow.addView(tabHidden)
        addView(tabsRow)

        // 4. Grid + Empty state container
        gridContainer = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        gridView = GridView(context).apply {
            numColumns = prefs.gridPreset.cols
            verticalSpacing = KitCompat.dp(context, 12)
            horizontalSpacing = KitCompat.dp(context, 4)
            clipToPadding = false
            setPadding(
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 6),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 24)
            )
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            isVerticalScrollBarEnabled = false
            selector = KitCompat.createRoundRectDrawable(Color.TRANSPARENT, 0f)
            adapter = this@AppDrawerView.adapter
            setOnItemClickListener { _, _, position, _ ->
                if (position in filteredApps.indices) {
                    hideKeyboard()
                    onAppClick?.invoke(filteredApps[position])
                }
            }
            setOnItemLongClickListener { _, _, position, _ ->
                if (position in filteredApps.indices) {
                    hideKeyboard()
                    onAppLongClick?.invoke(filteredApps[position])
                    true
                } else {
                    false
                }
            }
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(view: AbsListView?, scrollState: Int) {
                    if (scrollState == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) {
                        hideKeyboard()
                    }
                }
                override fun onScroll(
                    view: AbsListView?,
                    firstVisibleItem: Int,
                    visibleItemCount: Int,
                    totalItemCount: Int
                ) = Unit
            })
            setOnTouchListener { v, ev ->
                val atTop = gridView.childCount == 0 ||
                    (gridView.firstVisiblePosition == 0 && gridView.getChildAt(0).top >= gridView.paddingTop - 2)
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        pullDownStartY = ev.rawY
                        isPullingToClose = false
                        pullSpringHandle?.cancel()
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (pullDownStartY >= 0f && atTop) {
                            val dy = ev.rawY - pullDownStartY
                            if (dy > KitCompat.dpF(context, 10f)) {
                                isPullingToClose = true
                                val rubber = KitSpring.rubberBand(dy, height.toFloat().coerceAtLeast(400f), 0.65f)
                                this@AppDrawerView.translationY = rubber
                                val progress = (1f - (dy / KitCompat.dpF(context, 300f))).coerceIn(0f, 1f)
                                onDragProgress?.invoke(progress)
                                return@setOnTouchListener true
                            }
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (isPullingToClose) {
                            val dy = ev.rawY - pullDownStartY
                            val dismissThreshold = KitCompat.dpF(context, 120f)
                            pullDownStartY = -1f
                            isPullingToClose = false
                            if (dy > dismissThreshold) {
                                hideKeyboard()
                                onCloseClick?.invoke()
                            } else {
                                pullSpringHandle?.cancel()
                                pullSpringHandle = KitSpring.animate(
                                    from = this@AppDrawerView.translationY,
                                    to = 0f,
                                    config = prefs.springStiffness,
                                    onUpdate = { y ->
                                        this@AppDrawerView.translationY = y
                                        val prog = (1f - (y / KitCompat.dpF(context, 280f))).coerceIn(0f, 1f)
                                        onDragProgress?.invoke(prog)
                                    },
                                    onEnd = {
                                        this@AppDrawerView.translationY = 0f
                                        onDragProgress?.invoke(1f)
                                    }
                                )
                            }
                            return@setOnTouchListener true
                        }
                        pullDownStartY = -1f
                    }
                }
                v.onTouchEvent(ev)
                false
            }
        }

        emptyState = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(KitCompat.dp(context, 36), KitCompat.dp(context, 24), KitCompat.dp(context, 36), KitCompat.dp(context, 24))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        emptyIcon = ImageView(context).apply {
            val sz = KitCompat.dp(context, 42)
            layoutParams = LayoutParams(sz, sz).apply {
                bottomMargin = KitCompat.dp(context, 14)
            }
        }
        emptyText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = KitCompat.regularTypeface()
            gravity = Gravity.CENTER
        }
        emptyState.addView(emptyIcon)
        emptyState.addView(emptyText)

        gridContainer.addView(gridView)
        gridContainer.addView(emptyState)
        addView(gridContainer)

        applyAppearance()
    }

    private fun createHeaderIconButton(
        iconView: ImageView,
        contentDescRes: Int,
        onClick: () -> Unit
    ): FrameLayout {
        val innerSz = KitCompat.dp(context, 22)
        iconView.layoutParams = FrameLayout.LayoutParams(innerSz, innerSz, Gravity.CENTER)
        return FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(contentDescRes)
            val sz = KitCompat.dp(context, 48)
            layoutParams = LayoutParams(sz, sz)
            addView(iconView)
            setOnClickListener { onClick() }
        }
    }

    private fun createTabPill(textRes: Int, tab: DrawerTab): TextView {
        return TextView(context).apply {
            text = context.getString(textRes)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumHeight = KitCompat.dp(context, 48)
            setPadding(KitCompat.dp(context, 16), 0, KitCompat.dp(context, 16), 0)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, KitCompat.dp(context, 48)).apply {
                rightMargin = KitCompat.dp(context, 8)
            }
            setOnClickListener {
                activeTab = tab
                styleTabs()
                applyFilter()
            }
        }
    }

    fun applyInsets(insets: SystemInsets) {
        currentInsets = insets
        setPadding(insets.left, insets.top, insets.right, 0)
        gridView.setPadding(
            KitCompat.dp(context, 10),
            KitCompat.dp(context, 6),
            KitCompat.dp(context, 10),
            insets.bottom + KitCompat.dp(context, 24)
        )
    }

    private var lastLandscape: Boolean? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val landscape = w > h * 1.15f
        if (lastLandscape != landscape) {
            lastLandscape = landscape
            post {
                val baseCols = prefs.gridPreset.cols
                gridView.numColumns = if (landscape) (baseCols + 2).coerceAtMost(7) else baseCols
            }
        }
    }

    fun applyAppearance() {
        val theme = prefs.drawerTheme
        val preset = prefs.activeTheme
        isDark = theme != DrawerTheme.LIGHT
        accentColor = preset.color
        val baseCols = prefs.gridPreset.cols
        gridView.numColumns = if (lastLandscape == true) (baseCols + 2).coerceAtMost(7) else baseCols

        val style = prefs.launcherStyle
        val isGlass = style == com.example.model.LauncherStyle.N1X_GLASS
        val bgColor = when {
            theme == DrawerTheme.AMOLED -> 0xE8000000.toInt()
            isGlass -> KitCompat.withAlpha(preset.bgDeep, 0xDF)
            isDark -> 0xE614131A.toInt()
            else -> 0xEBF6F3FA.toInt()
        }
        val fgColor = if (isDark) 0xFFF3E8FF.toInt() else 0xFF1D1B20.toInt()
        val mutedColor = if (isDark) 0xB8E6E1E5.toInt() else 0xFF5F5B66.toInt()
        val cardColor = when {
            isGlass -> KitCompat.withAlpha(accentColor, 0x24)
            isDark -> 0xFF25232E.toInt()
            else -> 0xFFFFFFFF.toInt()
        }
        val borderColor = when {
            isGlass -> KitCompat.withAlpha(accentColor, 0x66)
            isDark -> 0x1EFFFFFF
            else -> 0x18000000
        }
        val rippleColor = if (isDark) KitCompat.withAlpha(accentColor, 0x33) else 0x20000000

        setBackgroundColor(bgColor)
        titleText.setTextColor(fgColor)
        countPill.setTextColor(if (isDark) 0xFFE6F4FA.toInt() else 0xFF1D1B20.toInt())
        KitCompat.setBackgroundCompat(
            countPill,
            KitCompat.createRoundRectDrawable(cardColor, KitCompat.dpF(context, 14f), KitCompat.dp(context, 1), borderColor)
        )

        sortIcon.setImageDrawable(VectorIconDrawable(KitIcon.SORT, fgColor))
        refreshIcon.setImageDrawable(VectorIconDrawable(KitIcon.REFRESH, fgColor))
        settingsIcon.setImageDrawable(VectorIconDrawable(KitIcon.SETTINGS, fgColor))
        closeIcon.setImageDrawable(VectorIconDrawable(KitIcon.CLOSE, fgColor))
        searchIcon.setImageDrawable(VectorIconDrawable(KitIcon.SEARCH, mutedColor))
        clearSearchIcon.setImageDrawable(VectorIconDrawable(KitIcon.CLOSE, mutedColor))
        emptyIcon.setImageDrawable(VectorIconDrawable(KitIcon.SEARCH, mutedColor))

        for (btn in listOf(sortBtn, refreshBtn, settingsBtn, closeBtn, clearSearchBtn)) {
            KitCompat.setBackgroundCompat(
                btn,
                KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 24f, highlightColor = rippleColor)
            )
        }

        KitCompat.setBackgroundCompat(
            searchContainer,
            KitCompat.createRoundRectDrawable(cardColor, KitCompat.dpF(context, 28f), KitCompat.dp(context, 1), borderColor)
        )
        searchInput.setTextColor(fgColor)
        searchInput.setHintTextColor(mutedColor)
        emptyText.setTextColor(mutedColor)

        styleTabs()
        adapter.notifyDataSetChanged()
    }

    private fun styleTabs() {
        val activeBg = if (accentColor == Color.WHITE) {
            if (isDark) 0xE6FFFFFF.toInt() else 0xFF1A2332.toInt()
        } else {
            accentColor
        }
        val activeText = if (isColorLight(activeBg)) 0xFF0E1722.toInt() else Color.WHITE
        val inactiveBg = if (isDark) 0x1EFFFFFF else 0xFFE3E8EF.toInt()
        val inactiveText = if (isDark) 0xD8FFFFFF.toInt() else 0xFF334155.toInt()

        val pairs = listOf(
            tabAll to DrawerTab.ALL,
            tabFav to DrawerTab.FAVORITES,
            tabHidden to DrawerTab.HIDDEN
        )
        for ((view, tab) in pairs) {
            val selected = tab == activeTab
            val bg = KitCompat.createRoundRectDrawable(
                if (selected) activeBg else inactiveBg,
                KitCompat.dpF(context, 20f)
            )
            KitCompat.setBackgroundCompat(
                view,
                KitCompat.createRippleOrSelector(context, bg, cornerRadiusDp = 20f)
            )
            view.setTextColor(if (selected) activeText else inactiveText)
        }
    }

    private fun isColorLight(color: Int): Boolean {
        val luminance = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
        return luminance > 0.62
    }

    fun bindApps(apps: List<AppEntry>) {
        allApps = apps
        applyFilter()
    }

    fun openTab(tab: DrawerTab) {
        activeTab = tab
        styleTabs()
        applyFilter()
    }

    fun focusSearch() {
        searchInput.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
    }

    fun clearSearch() {
        if (searchInput.text.isNotEmpty()) {
            searchInput.setText("")
        }
    }

    fun hideKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(windowToken, 0)
        searchInput.clearFocus()
    }

    private fun applyFilter() {
        val hidden = prefs.getHiddenApps()
        val favorites = prefs.getFavorites()
        val q = query.lowercase(Locale.getDefault())

        val filtered = allApps.filter { entry ->
            val tabMatch = when (activeTab) {
                DrawerTab.ALL -> entry.componentKey !in hidden
                DrawerTab.FAVORITES -> entry.componentKey in favorites && entry.componentKey !in hidden
                DrawerTab.HIDDEN -> entry.componentKey in hidden
            }
            val queryMatch = q.isEmpty() ||
                entry.label.lowercase(Locale.getDefault()).contains(q) ||
                entry.packageName.lowercase(Locale.getDefault()).contains(q)
            tabMatch && queryMatch
        }

        val collator = Collator.getInstance(Locale.getDefault()).apply {
            strength = Collator.PRIMARY
        }
        val sorted = if (prefs.sortAscending) {
            filtered.sortedWith { a, b -> collator.compare(a.label, b.label) }
        } else {
            filtered.sortedWith { a, b -> collator.compare(b.label, a.label) }
        }

        filteredApps = sorted
        countPill.text = context.getString(R.string.apps_count_fmt, sorted.size)
        adapter.notifyDataSetChanged()

        if (sorted.isEmpty()) {
            emptyState.visibility = View.VISIBLE
            gridView.visibility = View.GONE
            val emptyIconType = when {
                q.isNotEmpty() -> KitIcon.SEARCH
                activeTab == DrawerTab.FAVORITES -> KitIcon.STAR_OUTLINE
                activeTab == DrawerTab.HIDDEN -> KitIcon.EYE_OFF
                else -> KitIcon.SEARCH
            }
            val mutedColor = if (isDark) 0x99FFFFFF.toInt() else 0xFF708090.toInt()
            emptyIcon.setImageDrawable(VectorIconDrawable(emptyIconType, mutedColor))
            emptyText.text = when {
                q.isNotEmpty() -> context.getString(R.string.empty_search)
                activeTab == DrawerTab.FAVORITES -> context.getString(R.string.empty_favorites)
                activeTab == DrawerTab.HIDDEN -> context.getString(R.string.empty_hidden)
                else -> context.getString(R.string.empty_search)
            }
        } else {
            emptyState.visibility = View.GONE
            gridView.visibility = View.VISIBLE
        }
    }

    private inner class DrawerAdapter : BaseAdapter() {
        override fun getCount(): Int = filteredApps.size
        override fun getItem(position: Int): AppEntry = filteredApps[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val holder: CellHolder
            val view: View
            if (convertView == null) {
                val cell = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    minimumHeight = KitCompat.dp(context, 84)
                    setPadding(
                        KitCompat.dp(context, 4),
                        KitCompat.dp(context, 10),
                        KitCompat.dp(context, 4),
                        KitCompat.dp(context, 8)
                    )
                }
                val iconFrame = FrameLayout(context)
                val iconImg = ImageView(context).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                val favBadge = ImageView(context).apply {
                    val bSz = KitCompat.dp(context, 14)
                    layoutParams = FrameLayout.LayoutParams(bSz, bSz, Gravity.TOP or Gravity.END)
                    setImageDrawable(VectorIconDrawable(KitIcon.STAR, 0xFFFFCA28.toInt()))
                }
                iconFrame.addView(iconImg)
                iconFrame.addView(favBadge)

                val label = TextView(context).apply {
                    gravity = Gravity.CENTER
                    typeface = KitCompat.regularTypeface()
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = KitCompat.dp(context, 6)
                    }
                }
                cell.addView(iconFrame)
                cell.addView(label)

                holder = CellHolder(iconFrame, iconImg, favBadge, label)
                cell.tag = holder
                view = cell
            } else {
                view = convertView
                holder = convertView.tag as CellHolder
            }

            val entry = filteredApps[position]
            val iconPx = KitCompat.dp(context, prefs.iconSizePreset.iconDp)
            val labelSp = prefs.iconSizePreset.labelDp.toFloat()
            val innerPad = KitCompat.dp(context, 6)
            val iconStyle = prefs.iconStyle

            holder.iconFrame.layoutParams = (holder.iconFrame.layoutParams as LayoutParams).apply {
                width = iconPx + KitCompat.dp(context, 8)
                height = iconPx + KitCompat.dp(context, 8)
            }
            val radiusDp = prefs.tileCornerRadiusDp.toFloat()
            val opacity = prefs.tileOpacityPercent
            holder.iconFrame.setPadding(innerPad, innerPad, innerPad, innerPad)
            KitCompat.setBackgroundCompat(
                holder.iconFrame,
                KitCompat.createRoundedIconTile(
                    context,
                    accentColor,
                    cornerRadiusDp = radiusDp,
                    opacityPercent = opacity,
                    darkGlass = isDark,
                    darkSurfaceColor = prefs.activeTheme.bgSurface
                )
            )
            holder.iconImg.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
            holder.iconImg.contentDescription = entry.label
            holder.label.text = entry.label
            holder.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp)
            holder.label.setTextColor(if (isDark) 0xF5F3E8FF.toInt() else 0xFF1A102B.toInt())

            val isFav = entry.componentKey in prefs.getFavorites()
            holder.favBadge.visibility = if (isFav) View.VISIBLE else View.GONE

            val highlight = if (isDark) 0x33FFFFFF else 0x22000000
            KitCompat.setBackgroundCompat(
                view,
                KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 12f, highlightColor = highlight)
            )

            KitIconPack.bindAppIcon(
                entry = entry,
                imageView = holder.iconImg,
                targetPx = iconPx,
                iconStyle = iconStyle,
                accentColor = accentColor,
                repo = repo
            )
            return view
        }
    }

    private class CellHolder(
        val iconFrame: FrameLayout,
        val iconImg: ImageView,
        val favBadge: ImageView,
        val label: TextView
    )
}
