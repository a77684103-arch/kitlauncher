package com.example.ui

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.example.R
import com.example.data.AppRepository
import com.example.data.LauncherPrefs
import com.example.model.AccentPreset
import com.example.model.AccentTheme
import com.example.model.ClockStyle
import com.example.model.DrawerTheme
import com.example.model.GridPreset
import com.example.model.IconSizePreset
import com.example.model.IconStyle
import com.example.model.LauncherStyle
import com.example.model.SpringStiffness
import com.example.model.WallpaperMode

/**
 * Redesigned fullscreen Settings overlay with category filter tabs,
 * responsive 2-column card layout on landscape tablets, and direct Android System Settings shortcut.
 * 100% pure Android SDK Views (API 19 KitKat through API 37).
 */
class SettingsView(
    context: Context,
    private val prefs: LauncherPrefs,
    private val repo: AppRepository
) : LinearLayout(context) {

    private enum class SettingsTab(val labelRes: Int) {
        ALL(R.string.set_tab_all),
        HOME(R.string.set_tab_home),
        LOOK(R.string.set_tab_look),
        APPS(R.string.set_tab_apps),
        KEYBOARD(R.string.set_tab_kb),
        SYSTEM(R.string.set_tab_sys)
    }

    var onClose: (() -> Unit)? = null
    var onSettingsChanged: (() -> Unit)? = null
    var onOpenHiddenApps: (() -> Unit)? = null
    var onPickGalleryWallpaper: (() -> Unit)? = null
    var onApplyWallpaperToSystem: (() -> Unit)? = null
    var onSaveLocalBackup: (() -> Unit)? = null
    var onRestoreLocalBackup: (() -> Unit)? = null
    var onExportBackupFile: (() -> Unit)? = null
    var onImportBackupFile: (() -> Unit)? = null
    var onResetDefaults: (() -> Unit)? = null
    var onReplaceSystemAppsChanged: ((Boolean) -> Unit)? = null
    var onAdaptiveColorChanged: ((Boolean) -> Unit)? = null

    private var replacedSummary: String = ""
    private var activeTab: SettingsTab = SettingsTab.ALL
    private var useTwoColumns: Boolean = false
    private var lastSidePad: Int = -1
    private var rebuildPending: Boolean = false

    fun setReplacedSummary(summary: String) {
        replacedSummary = summary
    }

    private val backBtn: FrameLayout
    private val tabsRow: LinearLayout
    private val tabsDivider: View
    private val scrollView: ScrollView
    private val body: LinearLayout
    private val packPreviewTiles = mutableListOf<FrameLayout>()

    init {
        orientation = LinearLayout.VERTICAL
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        isClickable = true
        isFocusable = true
        setBackgroundColor(0xFF0B0614.toInt())

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 4)
            )
        }
        backBtn = FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(R.string.cd_close)
            val sz = KitCompat.dp(context, 48)
            layoutParams = LayoutParams(sz, sz)
            addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.BACK, 0xFFF3E8FF.toInt()))
                val iSz = KitCompat.dp(context, 22)
                layoutParams = FrameLayout.LayoutParams(iSz, iSz, Gravity.CENTER)
            })
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 24f)
            )
            setOnClickListener { onClose?.invoke() }
        }
        val title = TextView(context).apply {
            text = context.getString(R.string.settings_title)
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = KitCompat.thinTypeface()
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = KitCompat.dp(context, 6)
            }
        }
        header.addView(backBtn)
        header.addView(title)
        addView(header)

        // Category filter tab strip
        val tabsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        tabsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 8)
            )
        }
        tabsScroll.addView(tabsRow)
        addView(tabsScroll)

        tabsDivider = View(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 1))
        }
        addView(tabsDivider)

        scrollView = ScrollView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            isVerticalScrollBarEnabled = false
        }
        body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 36)
            )
        }
        scrollView.addView(body)
        addView(scrollView)

        rebuild()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availW = MeasureSpec.getSize(widthMeasureSpec)
        val wideNow = availW >= KitCompat.dp(context, 680)
        val maxW = KitCompat.dp(context, if (wideNow) 1020 else 720)
        val pad = if (availW > maxW) (availW - maxW) / 2 else 0
        if (lastSidePad != pad) {
            lastSidePad = pad
            val hPad = KitCompat.dp(context, 16) + pad
            body.setPadding(hPad, body.paddingTop, hPad, body.paddingBottom)
            tabsRow.setPadding(
                KitCompat.dp(context, 14) + pad,
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 14) + pad,
                KitCompat.dp(context, 8)
            )
        }
        if (wideNow != useTwoColumns) {
            useTwoColumns = wideNow
            if (!rebuildPending) {
                rebuildPending = true
                post {
                    rebuildPending = false
                    rebuild()
                }
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun applyInsets(insets: SystemInsets) {
        setPadding(insets.left, insets.top, insets.right, 0)
        body.setPadding(
            body.paddingLeft,
            KitCompat.dp(context, 12),
            body.paddingRight,
            insets.bottom + KitCompat.dp(context, 36)
        )
    }

    private fun buildTabsBar(accent: Int, cardColor: Int, strokeColor: Int) {
        tabsRow.removeAllViews()
        tabsDivider.setBackgroundColor(KitCompat.withAlpha(accent, 0x26))
        for (tab in SettingsTab.values()) {
            val active = tab == activeTab
            val fg = if (active) {
                if (isLightColor(accent)) 0xFF0E0718.toInt() else Color.WHITE
            } else {
                0xD8E9D5FF.toInt()
            }
            val pill = TextView(context).apply {
                text = context.getString(tab.labelRes)
                setTextColor(fg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = if (active) KitCompat.boldTypeface() else KitCompat.regularTypeface()
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                minimumWidth = KitCompat.dp(context, 48)
                minimumHeight = KitCompat.dp(context, 48)
                setPadding(KitCompat.dp(context, 14), 0, KitCompat.dp(context, 14), 0)
                val bg = if (active) {
                    KitCompat.createRoundRectDrawable(accent, KitCompat.dpF(context, 24f))
                } else {
                    KitCompat.createRoundRectDrawable(cardColor, KitCompat.dpF(context, 24f), KitCompat.dp(context, 1), strokeColor)
                }
                KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, bg, cornerRadiusDp = 24f))
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, KitCompat.dp(context, 48)).apply {
                    rightMargin = KitCompat.dp(context, 8)
                }
                setOnClickListener {
                    if (activeTab != tab) {
                        activeTab = tab
                        scrollView.scrollTo(0, 0)
                        rebuild()
                    }
                }
            }
            tabsRow.addView(pill)
        }
    }

    fun rebuild() {
        body.removeAllViews()
        packPreviewTiles.clear()
        val preset = prefs.activeTheme
        val accent = preset.color
        val isAmoled = prefs.drawerTheme == DrawerTheme.AMOLED
        setBackgroundColor(if (isAmoled) 0xFF000000.toInt() else preset.bgDeep)
        val cardColor = if (isAmoled) 0xFF0C0C10.toInt() else preset.bgSurface
        val strokeColor = KitCompat.withAlpha(accent, 0x44)

        buildTabsBar(accent, cardColor, strokeColor)

        val showHero = activeTab == SettingsTab.ALL || activeTab == SettingsTab.SYSTEM
        if (showHero) {
            body.addView(buildHeroCard(accent))
        }

        // Build requested section blocks (title + card grouped together for clean 2-col masonry)
        val sections = ArrayList<Pair<SettingsTab, View>>()
        if (activeTab == SettingsTab.ALL || activeTab == SettingsTab.HOME) {
            sections.add(SettingsTab.HOME to wrapSection(R.string.settings_section_home, accent, buildHomeCard(accent, cardColor, strokeColor)))
        }
        if (activeTab == SettingsTab.ALL || activeTab == SettingsTab.LOOK) {
            sections.add(SettingsTab.LOOK to wrapSection(R.string.settings_section_appearance, accent, buildAppearanceCard(accent, cardColor, strokeColor)))
        }
        if (activeTab == SettingsTab.ALL || activeTab == SettingsTab.APPS) {
            sections.add(SettingsTab.APPS to wrapSection(R.string.settings_section_mini, accent, buildMiniAppsCard(accent, cardColor, strokeColor)))
        }
        if (activeTab == SettingsTab.ALL || activeTab == SettingsTab.KEYBOARD) {
            sections.add(SettingsTab.KEYBOARD to wrapSection(R.string.settings_section_keyboard, accent, buildKeyboardCard(accent, cardColor, strokeColor)))
        }
        if (activeTab == SettingsTab.ALL || activeTab == SettingsTab.SYSTEM) {
            sections.add(SettingsTab.SYSTEM to wrapSection(R.string.settings_section_backup, accent, buildBackupCard(accent, cardColor, strokeColor)))
            sections.add(SettingsTab.SYSTEM to wrapSection(R.string.settings_section_system, accent, buildSystemCard(accent, cardColor, strokeColor)))
        }

        if (useTwoColumns && sections.size >= 2) {
            val grid = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            }
            val leftCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    rightMargin = KitCompat.dp(context, 8)
                }
            }
            val rightCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = KitCompat.dp(context, 8)
                }
            }
            // Balanced pairing for landscape tablet view
            if (activeTab == SettingsTab.ALL) {
                sections.forEach { (tab, view) ->
                    when (tab) {
                        SettingsTab.HOME, SettingsTab.APPS -> leftCol.addView(view)
                        SettingsTab.LOOK, SettingsTab.KEYBOARD -> rightCol.addView(view)
                        SettingsTab.SYSTEM -> {
                            if (leftCol.childCount <= rightCol.childCount) leftCol.addView(view)
                            else rightCol.addView(view)
                        }
                        else -> leftCol.addView(view)
                    }
                }
            } else {
                sections.forEachIndexed { idx, (_, view) ->
                    if (idx % 2 == 0) leftCol.addView(view) else rightCol.addView(view)
                }
            }
            grid.addView(leftCol)
            grid.addView(rightCol)
            body.addView(grid)
        } else {
            for ((_, view) in sections) {
                body.addView(view)
            }
        }
    }

    private fun wrapSection(titleRes: Int, accent: Int, card: View): View {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        wrapper.addView(TextView(context).apply {
            text = context.getString(titleRes).uppercase()
            setTextColor(accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = KitCompat.boldTypeface()
            setPadding(KitCompat.dp(context, 4), KitCompat.dp(context, 4), 0, KitCompat.dp(context, 8))
        })
        wrapper.addView(card)
        return wrapper
    }

    private fun buildHeroCard(accent: Int): View {
        val heroCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(KitCompat.dp(context, 18), KitCompat.dp(context, 14), KitCompat.dp(context, 18), KitCompat.dp(context, 14))
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(
                    KitCompat.withAlpha(accent, 0x24),
                    KitCompat.dpF(context, 24f),
                    KitCompat.dp(context, 1),
                    KitCompat.withAlpha(accent, 0x77)
                )
            )
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(context, 14)
            }
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(context).apply {
            text = context.getString(R.string.settings_compat_badge)
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = KitCompat.boldTypeface()
        })
        textCol.addView(TextView(context).apply {
            text = "${context.getString(R.string.device_api_fmt, Build.VERSION.RELEASE, Build.VERSION.SDK_INT)}  •  ${context.getString(R.string.ram_status_fmt, repo.getMemoryUsageMb())}"
            setTextColor(0xD8E9D5FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = KitCompat.dp(context, 3)
            }
        })
        heroCard.addView(textCol)
        heroCard.addView(ImageView(context).apply {
            setImageDrawable(VectorIconDrawable(KitIcon.BOLT, accent))
            val sz = KitCompat.dp(context, 28)
            layoutParams = LayoutParams(sz, sz).apply {
                leftMargin = KitCompat.dp(context, 12)
            }
        })
        return heroCard
    }

    private fun buildHomeCard(accent: Int, cardColor: Int, strokeColor: Int): View {
        val homeCard = createCard(cardColor, strokeColor)
        homeCard.addView(createOptionRow(
            context.getString(R.string.settings_grid),
            GridPreset.values().map { it.label },
            GridPreset.values().indexOf(prefs.gridPreset),
            accent
        ) { idx ->
            prefs.gridPreset = GridPreset.values()[idx]
            onSettingsChanged?.invoke()
            rebuild()
        })
        homeCard.addView(createDivider())
        homeCard.addView(createOptionRow(
            context.getString(R.string.settings_icon_size),
            listOf(
                context.getString(R.string.option_small),
                context.getString(R.string.option_medium),
                context.getString(R.string.option_large)
            ),
            IconSizePreset.values().indexOf(prefs.iconSizePreset),
            accent
        ) { idx ->
            prefs.iconSizePreset = IconSizePreset.values()[idx]
            onSettingsChanged?.invoke()
            rebuild()
        })
        homeCard.addView(createDivider())
        homeCard.addView(createOptionRow(
            context.getString(R.string.settings_icon_style),
            listOf(
                context.getString(R.string.option_icon_pack),
                context.getString(R.string.option_icon_violet),
                context.getString(R.string.option_icon_original)
            ),
            IconStyle.values().indexOf(prefs.iconStyle),
            accent
        ) { idx ->
            prefs.iconStyle = IconStyle.values()[idx]
            onSettingsChanged?.invoke()
            rebuild()
        })
        homeCard.addView(createIconPackPreviewRow(accent))
        homeCard.addView(createDivider())
        homeCard.addView(createSwitchRow(context.getString(R.string.settings_labels), prefs.showHomeLabels) { checked ->
            prefs.showHomeLabels = checked
            onSettingsChanged?.invoke()
        })
        homeCard.addView(createDivider())
        homeCard.addView(createSwitchRow(context.getString(R.string.settings_show_monitor), prefs.showSysMonitor) { checked ->
            prefs.showSysMonitor = checked
            onSettingsChanged?.invoke()
        })
        homeCard.addView(createDivider())
        homeCard.addView(createSwitchRow(context.getString(R.string.settings_clock_24h), prefs.use24HourClock) { checked ->
            prefs.use24HourClock = checked
            onSettingsChanged?.invoke()
        })
        homeCard.addView(createDivider())
        homeCard.addView(createOptionRow(
            context.getString(R.string.settings_clock_style),
            listOf(
                context.getString(R.string.option_clock_kitkat),
                context.getString(R.string.option_clock_classic)
            ),
            ClockStyle.values().indexOf(prefs.clockStyle),
            accent
        ) { idx ->
            prefs.clockStyle = ClockStyle.values()[idx]
            onSettingsChanged?.invoke()
            rebuild()
        })
        return homeCard
    }

    private fun buildAppearanceCard(accent: Int, cardColor: Int, strokeColor: Int): View {
        val lookCard = createCard(cardColor, strokeColor)
        lookCard.addView(createOptionRow(
            context.getString(R.string.settings_launcher_style),
            listOf(
                context.getString(R.string.style_pixel_light),
                context.getString(R.string.style_pixel_dark),
                context.getString(R.string.style_n1x_glass)
            ),
            LauncherStyle.values().indexOf(prefs.launcherStyle),
            accent
        ) { idx ->
            prefs.launcherStyle = LauncherStyle.values()[idx]
            onSettingsChanged?.invoke()
            rebuild()
        })
        lookCard.addView(createDivider())
        lookCard.addView(createSpringStiffnessRow(accent))
        lookCard.addView(createDivider())
        lookCard.addView(createSwitchRowWithSubtitle(
            context.getString(R.string.settings_adaptive_wp_color),
            context.getString(R.string.settings_adaptive_wp_desc),
            prefs.adaptiveWallpaperColor
        ) { checked ->
            prefs.adaptiveWallpaperColor = checked
            if (checked) {
                prefs.useCustomAccent = false
            }
            onAdaptiveColorChanged?.invoke(checked)
            onSettingsChanged?.invoke()
            rebuild()
        })
        lookCard.addView(createDivider())
        lookCard.addView(createTileSlidersBlock(accent))
        lookCard.addView(createDivider())
        lookCard.addView(createOptionRow(
            context.getString(R.string.settings_wallpaper_mode),
            listOf(
                context.getString(R.string.option_wp_violet_themed),
                context.getString(R.string.option_wp_kitkat_short),
                context.getString(R.string.option_wp_gallery),
                context.getString(R.string.option_wp_system_short)
            ),
            WallpaperMode.values().indexOf(prefs.wallpaperMode),
            accent
        ) { idx ->
            val mode = WallpaperMode.values()[idx]
            if (mode == WallpaperMode.CUSTOM_GALLERY && !prefs.getCustomWallpaperFile().exists()) {
                onPickGalleryWallpaper?.invoke()
            } else {
                prefs.wallpaperMode = mode
                onSettingsChanged?.invoke()
                rebuild()
            }
        })
        lookCard.addView(createDivider())
        lookCard.addView(createActionRow(
            KitIcon.WALLPAPER,
            context.getString(R.string.settings_pick_gallery),
            null,
            accent
        ) {
            onPickGalleryWallpaper?.invoke()
        })
        lookCard.addView(createDivider())
        lookCard.addView(createApplyWallpaperBanner(accent))
        lookCard.addView(createDivider())
        lookCard.addView(createOptionRow(
            context.getString(R.string.settings_drawer_theme),
            listOf(
                context.getString(R.string.option_dark),
                context.getString(R.string.option_amoled),
                context.getString(R.string.option_light)
            ),
            DrawerTheme.values().indexOf(prefs.drawerTheme),
            accent
        ) { idx ->
            prefs.drawerTheme = DrawerTheme.values()[idx]
            onSettingsChanged?.invoke()
            rebuild()
        })
        lookCard.addView(createDivider())
        lookCard.addView(createAccentRow())
        return lookCard
    }

    private fun createSpringStiffnessRow(accent: Int): View {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(KitCompat.dp(context, 16), KitCompat.dp(context, 14), KitCompat.dp(context, 16), KitCompat.dp(context, 14))
        }
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(context, 10)
            }
        }
        headerRow.addView(TextView(context).apply {
            text = context.getString(R.string.settings_spring_stiffness)
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = KitCompat.regularTypeface()
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = KitCompat.dp(context, 8)
            }
        })
        val fgTest = if (isLightColor(accent)) 0xFF0E0718.toInt() else Color.WHITE
        val testBtn = TextView(context).apply {
            text = context.getString(R.string.spring_test)
            setTextColor(fgTest)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            maxLines = 1
            isClickable = true
            isFocusable = true
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 48)
            setPadding(KitCompat.dp(context, 14), 0, KitCompat.dp(context, 14), 0)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(
                    context,
                    KitCompat.createRoundRectDrawable(accent, KitCompat.dpF(context, 24f)),
                    cornerRadiusDp = 24f
                )
            )
            setOnClickListener { v -> KitSpring.pulse(v, prefs.springStiffness) }
        }
        headerRow.addView(testBtn)
        wrapper.addView(headerRow)

        val options = listOf(
            context.getString(R.string.spring_soft),
            context.getString(R.string.spring_pixel),
            context.getString(R.string.spring_snappy)
        )
        val selectedIndex = SpringStiffness.values().indexOf(prefs.springStiffness)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val bgColor = if (selected) accent else 0x22C084FC
            val fgColor = if (selected && isLightColor(accent)) 0xFF0E0718.toInt() else 0xFFF3E8FF.toInt()
            val pill = TextView(context).apply {
                text = label
                setTextColor(fgColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = if (selected) KitCompat.boldTypeface() else KitCompat.regularTypeface()
                gravity = Gravity.CENTER
                maxLines = 1
                isClickable = true
                isFocusable = true
                minimumHeight = KitCompat.dp(context, 48)
                setPadding(KitCompat.dp(context, 6), 0, KitCompat.dp(context, 6), 0)
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRippleOrSelector(
                        context,
                        KitCompat.createRoundRectDrawable(bgColor, KitCompat.dpF(context, 20f)),
                        cornerRadiusDp = 20f
                    )
                )
                layoutParams = LayoutParams(0, KitCompat.dp(context, 48), 1f).apply {
                    if (idx > 0) leftMargin = KitCompat.dp(context, 6)
                }
                setOnClickListener {
                    val chosen = SpringStiffness.values()[idx]
                    prefs.springStiffness = chosen
                    onSettingsChanged?.invoke()
                    rebuild()
                }
            }
            KitSpring.attachPressSpring(pill, pressedScale = 0.92f) { prefs.springStiffness }
            row.addView(pill)
        }
        wrapper.addView(row)
        return wrapper
    }

    private fun buildMiniAppsCard(accent: Int, cardColor: Int, strokeColor: Int): View {
        val miniCard = createCard(cardColor, strokeColor)
        val replaceSubtitle = when {
            !prefs.replaceSystemApps -> context.getString(R.string.settings_replace_system_off)
            replacedSummary.isNotEmpty() -> context.getString(R.string.settings_replace_system_on_fmt, replacedSummary)
            else -> context.getString(R.string.settings_replace_system_none)
        }
        miniCard.addView(createSwitchRowWithSubtitle(
            context.getString(R.string.settings_replace_system),
            replaceSubtitle,
            prefs.replaceSystemApps
        ) { checked ->
            prefs.replaceSystemApps = checked
            onReplaceSystemAppsChanged?.invoke(checked)
            rebuild()
        })
        return miniCard
    }

    private fun buildKeyboardCard(accent: Int, cardColor: Int, strokeColor: Int): View {
        val kbCard = createCard(cardColor, strokeColor)
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val pkgName = context.packageName
        val isKbEnabled = try {
            imm?.enabledInputMethodList?.any { it.packageName == pkgName } == true
        } catch (_: Throwable) {
            false
        }
        val defaultIme = try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        } catch (_: Throwable) {
            ""
        }
        val isKbSelected = defaultIme.startsWith("$pkgName/")
        val kbStatusText = when {
            isKbSelected -> context.getString(R.string.kb_status_selected)
            isKbEnabled -> context.getString(R.string.kb_status_enabled)
            else -> context.getString(R.string.kb_status_disabled)
        }
        val kbStatusColor = when {
            isKbSelected -> 0xFF8BC34A.toInt()
            isKbEnabled -> accent
            else -> 0xD8E9D5FF.toInt()
        }
        kbCard.addView(TextView(context).apply {
            text = kbStatusText
            setTextColor(kbStatusColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = KitCompat.boldTypeface()
            setPadding(
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 6)
            )
        })
        kbCard.addView(createActionRow(
            KitIcon.SETTINGS,
            context.getString(R.string.kb_enable_btn),
            context.getString(R.string.kb_enable_desc),
            if (isKbEnabled) 0xA6D8B4FE.toInt() else accent
        ) {
            try {
                context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Throwable) {
                Toast.makeText(context, R.string.kb_not_available, Toast.LENGTH_SHORT).show()
            }
        })
        kbCard.addView(createDivider())
        kbCard.addView(createActionRow(
            KitIcon.CHECK,
            context.getString(R.string.kb_select_btn),
            context.getString(R.string.kb_select_desc),
            if (isKbSelected) 0xFF8BC34A.toInt() else accent
        ) {
            try {
                imm?.showInputMethodPicker()
            } catch (_: Throwable) {
                Toast.makeText(context, R.string.kb_not_available, Toast.LENGTH_SHORT).show()
            }
        })
        kbCard.addView(createDivider())
        val testWrap = FrameLayout(context).apply {
            setPadding(
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 12)
            )
        }
        testWrap.addView(EditText(context).apply {
            hint = context.getString(R.string.kb_test_hint)
            setTextColor(0xFFF3E8FF.toInt())
            setHintTextColor(0x88D8B4FE.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            isSingleLine = true
            minimumHeight = KitCompat.dp(context, 48)
            setPadding(
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 10)
            )
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(
                    0x22000000,
                    KitCompat.dpF(context, 12f),
                    KitCompat.dp(context, 1),
                    KitCompat.withAlpha(accent, 0x66)
                )
            )
        })
        kbCard.addView(testWrap)
        kbCard.addView(createDivider())
        kbCard.addView(createSwitchRow(context.getString(R.string.kb_number_row), prefs.kbShowNumberRow) { checked ->
            prefs.kbShowNumberRow = checked
        })
        kbCard.addView(createDivider())
        kbCard.addView(createSwitchRow(context.getString(R.string.kb_vibrate), prefs.kbVibrate) { checked ->
            prefs.kbVibrate = checked
        })
        kbCard.addView(createDivider())
        kbCard.addView(createSwitchRow(context.getString(R.string.kb_sound), prefs.kbSound) { checked ->
            prefs.kbSound = checked
        })
        kbCard.addView(createDivider())
        kbCard.addView(createOptionRow(
            context.getString(R.string.kb_height),
            listOf(
                context.getString(R.string.kb_height_small),
                context.getString(R.string.kb_height_medium),
                context.getString(R.string.kb_height_large)
            ),
            prefs.kbHeightPreset,
            accent
        ) { idx ->
            prefs.kbHeightPreset = idx
            rebuild()
        })
        return kbCard
    }

    private fun buildBackupCard(accent: Int, cardColor: Int, strokeColor: Int): View {
        val backupCard = createCard(cardColor, strokeColor)
        val lastSaved = prefs.getInternalBackupTimestamp()
        val backupSubtitle = if (lastSaved != null) {
            context.getString(R.string.backup_last_saved_fmt, KitCompat.formatBackupTimestamp(lastSaved))
        } else {
            context.getString(R.string.backup_none)
        }
        backupCard.addView(createActionRow(
            KitIcon.CHECK,
            context.getString(R.string.backup_save_local),
            backupSubtitle,
            accent
        ) {
            onSaveLocalBackup?.invoke()
        })
        backupCard.addView(createDivider())
        backupCard.addView(createActionRow(
            KitIcon.REFRESH,
            context.getString(R.string.backup_restore_local),
            null,
            if (lastSaved != null) 0xFFF3E8FF.toInt() else 0x66D8B4FE
        ) {
            onRestoreLocalBackup?.invoke()
        })
        backupCard.addView(createDivider())
        backupCard.addView(createActionRow(
            KitIcon.PIN,
            context.getString(R.string.backup_export_file),
            null,
            0xFFF3E8FF.toInt()
        ) {
            onExportBackupFile?.invoke()
        })
        backupCard.addView(createDivider())
        backupCard.addView(createActionRow(
            KitIcon.HOME,
            context.getString(R.string.backup_import_file),
            null,
            0xFFF3E8FF.toInt()
        ) {
            onImportBackupFile?.invoke()
        })
        return backupCard
    }

    private fun buildSystemCard(accent: Int, cardColor: Int, strokeColor: Int): View {
        val sysCard = createCard(cardColor, strokeColor)
        val isDefault = repo.isDefaultLauncher()
        sysCard.addView(createActionRow(
            KitIcon.SETTINGS,
            context.getString(R.string.settings_open_android),
            context.getString(R.string.settings_open_android_desc),
            accent
        ) {
            repo.openSystemSettings()
        })
        sysCard.addView(createDivider())
        sysCard.addView(createActionRow(
            KitIcon.HOME,
            context.getString(if (isDefault) R.string.settings_default_home_active else R.string.settings_default_home),
            if (isDefault) null else context.getString(R.string.settings_default_home_desc),
            if (isDefault) 0xFF8BC34A.toInt() else accent
        ) {
            repo.openDefaultHomeSettings()
        })
        sysCard.addView(createDivider())
        sysCard.addView(createActionRow(
            KitIcon.WALLPAPER,
            context.getString(R.string.settings_pick_wallpaper),
            null,
            0xFFF3E8FF.toInt()
        ) {
            repo.openWallpaperPicker()
        })
        sysCard.addView(createDivider())
        val hiddenCount = prefs.getHiddenApps().size
        sysCard.addView(createActionRow(
            KitIcon.EYE_OFF,
            context.getString(R.string.settings_hidden_apps),
            if (hiddenCount > 0) context.getString(R.string.apps_count_fmt, hiddenCount) else null,
            0xFFF3E8FF.toInt()
        ) {
            onOpenHiddenApps?.invoke()
        })
        sysCard.addView(createDivider())
        sysCard.addView(createActionRow(
            KitIcon.REFRESH,
            context.getString(R.string.settings_reset),
            null,
            0xFFEF5350.toInt()
        ) {
            AlertDialog.Builder(context, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(R.string.settings_reset)
                .setMessage(R.string.settings_reset_confirm)
                .setPositiveButton(R.string.option_reset) { _, _ ->
                    onResetDefaults?.invoke()
                    rebuild()
                }
                .setNegativeButton(R.string.option_cancel, null)
                .show()
        })
        return sysCard
    }

    private fun createTileSlidersBlock(accent: Int): View {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(KitCompat.dp(context, 16), KitCompat.dp(context, 14), KitCompat.dp(context, 16), KitCompat.dp(context, 14))
        }

        val previewRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(context, 12)
            }
        }
        val previewTile = FrameLayout(context).apply {
            val sz = KitCompat.dp(context, 52)
            layoutParams = LayoutParams(sz, sz).apply {
                rightMargin = KitCompat.dp(context, 14)
            }
            addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.HOME, 0xFFF3E8FF.toInt()))
                val iSz = KitCompat.dp(context, 24)
                layoutParams = FrameLayout.LayoutParams(iSz, iSz, Gravity.CENTER)
            })
        }
        fun refreshPreview() {
            val radiusDp = prefs.tileCornerRadiusDp.toFloat()
            val opacity = prefs.tileOpacityPercent
            val surface = prefs.activeTheme.bgSurface
            KitCompat.setBackgroundCompat(
                previewTile,
                KitCompat.createRoundedIconTile(
                    context,
                    accent,
                    cornerRadiusDp = radiusDp,
                    opacityPercent = opacity,
                    darkGlass = true,
                    darkSurfaceColor = surface
                )
            )
            for (tile in packPreviewTiles) {
                KitCompat.setBackgroundCompat(
                    tile,
                    KitCompat.createRoundedIconTile(
                        context,
                        accent,
                        cornerRadiusDp = radiusDp,
                        opacityPercent = opacity,
                        darkGlass = true,
                        darkSurfaceColor = surface
                    )
                )
            }
        }
        refreshPreview()

        val readoutCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val radiusLabel = TextView(context).apply {
            text = "${context.getString(R.string.settings_tile_radius)}: ${context.getString(R.string.settings_radius_val_fmt, prefs.tileCornerRadiusDp)}"
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = KitCompat.regularTypeface()
        }
        val opacityLabel = TextView(context).apply {
            text = "${context.getString(R.string.settings_tile_opacity)}: ${context.getString(R.string.settings_opacity_val_fmt, prefs.tileOpacityPercent)}"
            setTextColor(0xCCD8B4FE.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = KitCompat.dp(context, 2)
            }
        }
        readoutCol.addView(radiusLabel)
        readoutCol.addView(opacityLabel)
        previewRow.addView(previewTile)
        previewRow.addView(readoutCol)
        container.addView(previewRow)

        val radiusSeek = SeekBar(context).apply {
            max = 28
            progress = prefs.tileCornerRadiusDp
            minimumHeight = KitCompat.dp(context, 48)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    prefs.tileCornerRadiusDp = value
                    radiusLabel.text = "${context.getString(R.string.settings_tile_radius)}: ${context.getString(R.string.settings_radius_val_fmt, value)}"
                    refreshPreview()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    onSettingsChanged?.invoke()
                }
            })
        }
        container.addView(TextView(context).apply {
            text = context.getString(R.string.settings_tile_radius)
            setTextColor(0xB3D8B4FE.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        })
        container.addView(radiusSeek)

        val opacitySeek = SeekBar(context).apply {
            max = 100
            progress = prefs.tileOpacityPercent
            minimumHeight = KitCompat.dp(context, 48)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    prefs.tileOpacityPercent = value
                    opacityLabel.text = "${context.getString(R.string.settings_tile_opacity)}: ${context.getString(R.string.settings_opacity_val_fmt, value)}"
                    refreshPreview()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    onSettingsChanged?.invoke()
                }
            })
        }
        container.addView(TextView(context).apply {
            text = context.getString(R.string.settings_tile_opacity)
            setTextColor(0xB3D8B4FE.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = KitCompat.dp(context, 6)
            }
        })
        container.addView(opacitySeek)

        return container
    }

    private fun createIconPackPreviewRow(accent: Int): View {
        val isActive = prefs.iconStyle == IconStyle.KIT_NEON_PACK
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            alpha = if (isActive) 1f else 0.65f
            setPadding(
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 14)
            )
        }
        wrapper.addView(TextView(context).apply {
            text = context.getString(R.string.icon_pack_preview_label)
            setTextColor(if (isActive) 0xD8E9D5FF.toInt() else 0x99D8B4FE.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = KitCompat.regularTypeface()
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(context, 8)
            }
        })

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val samples = listOf(
            PackGlyph.PHONE to R.string.pack_preview_phone,
            PackGlyph.CAMERA to R.string.pack_preview_camera,
            PackGlyph.MUSIC to R.string.pack_preview_music,
            PackGlyph.SETTINGS to R.string.pack_preview_settings
        )
        val tileSz = KitCompat.dp(context, 50)
        val innerPad = KitCompat.dp(context, 6)
        val radiusDp = prefs.tileCornerRadiusDp.toFloat()
        val opacity = prefs.tileOpacityPercent

        for ((glyph, labelRes) in samples) {
            val item = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            }
            val tile = FrameLayout(context).apply {
                layoutParams = LayoutParams(tileSz, tileSz)
                setPadding(innerPad, innerPad, innerPad, innerPad)
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundedIconTile(
                        context,
                        accent,
                        cornerRadiusDp = radiusDp,
                        opacityPercent = opacity,
                        darkGlass = true,
                        darkSurfaceColor = prefs.activeTheme.bgSurface
                    )
                )
                addView(ImageView(context).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    contentDescription = context.getString(labelRes)
                    setImageDrawable(KitIconPack.createPreviewDrawable(glyph, accent))
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER
                    )
                })
            }
            packPreviewTiles.add(tile)
            item.addView(tile)
            item.addView(TextView(context).apply {
                text = context.getString(labelRes)
                setTextColor(0xCCD8B4FE.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = KitCompat.regularTypeface()
                gravity = Gravity.CENTER
                maxLines = 1
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = KitCompat.dp(context, 4)
                }
            })
            row.addView(item)
        }
        wrapper.addView(row)
        return wrapper
    }

    private fun createCard(fillColor: Int, strokeColor: Int): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        KitCompat.setBackgroundCompat(
            this,
            KitCompat.createRoundRectDrawable(fillColor, KitCompat.dpF(context, 24f), KitCompat.dp(context, 1), strokeColor)
        )
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = KitCompat.dp(context, 16)
        }
    }

    private fun createDivider(): View = View(context).apply {
        setBackgroundColor(0x1EC084FC)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 1)).apply {
            leftMargin = KitCompat.dp(context, 16)
            rightMargin = KitCompat.dp(context, 16)
        }
    }

    private fun createOptionRow(
        title: String,
        options: List<String>,
        selectedIndex: Int,
        accent: Int,
        onSelected: (Int) -> Unit
    ): View {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(KitCompat.dp(context, 16), KitCompat.dp(context, 14), KitCompat.dp(context, 16), KitCompat.dp(context, 14))
        }
        wrapper.addView(TextView(context).apply {
            text = title
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = KitCompat.regularTypeface()
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(context, 10)
            }
        })
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val bgColor = if (selected) accent else 0x22C084FC
            val fgColor = if (selected && isLightColor(accent)) 0xFF0E0718.toInt() else 0xFFF3E8FF.toInt()
            val pill = TextView(context).apply {
                text = label
                setTextColor(fgColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (options.size >= 4) 11.5f else 12.5f)
                typeface = if (selected) KitCompat.boldTypeface() else KitCompat.regularTypeface()
                gravity = Gravity.CENTER
                maxLines = 1
                isClickable = true
                isFocusable = true
                minimumHeight = KitCompat.dp(context, 48)
                setPadding(KitCompat.dp(context, 6), 0, KitCompat.dp(context, 6), 0)
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRippleOrSelector(
                        context,
                        KitCompat.createRoundRectDrawable(bgColor, KitCompat.dpF(context, 20f)),
                        cornerRadiusDp = 20f
                    )
                )
                layoutParams = LayoutParams(0, KitCompat.dp(context, 48), 1f).apply {
                    if (idx > 0) leftMargin = KitCompat.dp(context, 6)
                }
                setOnClickListener { onSelected(idx) }
            }
            row.addView(pill)
        }
        wrapper.addView(row)
        return wrapper
    }

    private fun createSwitchRow(title: String, checked: Boolean, onToggle: (Boolean) -> Unit): View =
        createSwitchRowWithSubtitle(title, null, checked, onToggle)

    private fun createSwitchRowWithSubtitle(
        title: String,
        subtitle: String?,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = KitCompat.dp(context, 54)
            setPadding(KitCompat.dp(context, 16), KitCompat.dp(context, 8), KitCompat.dp(context, 16), KitCompat.dp(context, 8))
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = KitCompat.dp(context, 8)
            }
        }
        textCol.addView(TextView(context).apply {
            text = title
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = KitCompat.regularTypeface()
        })
        if (!subtitle.isNullOrEmpty()) {
            textCol.addView(TextView(context).apply {
                text = subtitle
                setTextColor(0xA6D8B4FE.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = KitCompat.dp(context, 2)
                }
            })
        }
        val sw = Switch(context).apply {
            isChecked = checked
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 48)
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }
        row.setOnClickListener { sw.toggle() }
        row.addView(textCol)
        row.addView(sw)
        return row
    }

    private fun createAccentRow(): View {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(KitCompat.dp(context, 16), KitCompat.dp(context, 14), KitCompat.dp(context, 16), KitCompat.dp(context, 14))
        }
        val activeTheme = prefs.activeTheme
        val useCustom = prefs.useCustomAccent
        val selectedPreset = prefs.accentPreset
        wrapper.addView(TextView(context).apply {
            text = context.getString(R.string.settings_accent)
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = KitCompat.regularTypeface()
        })
        wrapper.addView(TextView(context).apply {
            text = if (useCustom) {
                context.getString(R.string.custom_color_active_fmt, AccentTheme.formatHex(activeTheme.color))
            } else {
                context.getString(R.string.settings_theme_selected_fmt, activeTheme.label)
            }
            setTextColor(activeTheme.color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = KitCompat.boldTypeface()
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = KitCompat.dp(context, 2)
                bottomMargin = KitCompat.dp(context, 10)
            }
        })

        val allThemes = AccentPreset.values().toList()
        val perRow = 5
        val rows = (allThemes.size + perRow - 1) / perRow

        for (r in 0 until rows) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    if (r > 0) topMargin = KitCompat.dp(context, 6)
                }
            }
            for (c in 0 until perRow) {
                val idx = r * perRow + c
                val cellLp = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                if (idx >= allThemes.size) {
                    row.addView(View(context).apply { layoutParams = cellLp })
                    continue
                }
                val preset = allThemes[idx]
                val isSel = !useCustom && preset == selectedPreset
                val cell = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    isClickable = true
                    isFocusable = true
                    contentDescription = preset.label
                    minimumWidth = KitCompat.dp(context, 48)
                    minimumHeight = KitCompat.dp(context, 56)
                    setPadding(0, KitCompat.dp(context, 4), 0, KitCompat.dp(context, 4))
                    KitCompat.setBackgroundCompat(
                        this,
                        KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 12f)
                    )
                    layoutParams = cellLp
                    setOnClickListener {
                        prefs.useCustomAccent = false
                        prefs.adaptiveWallpaperColor = false
                        prefs.accentPreset = preset
                        onSettingsChanged?.invoke()
                        rebuild()
                    }
                }
                val swatchWrap = FrameLayout(context).apply {
                    val wrapSz = KitCompat.dp(context, 38)
                    layoutParams = LayoutParams(wrapSz, wrapSz)
                    val circle = View(context).apply {
                        layoutParams = FrameLayout.LayoutParams(wrapSz, wrapSz, Gravity.CENTER)
                        KitCompat.setBackgroundCompat(
                            this,
                            KitCompat.createCircleDrawable(
                                preset.color,
                                if (isSel) KitCompat.dp(context, 3) else KitCompat.dp(context, 1),
                                if (isSel) Color.WHITE else 0x44FFFFFF
                            )
                        )
                    }
                    addView(circle)
                    if (isSel) {
                        addView(ImageView(context).apply {
                            val iconColor = if (isLightColor(preset.color)) 0xFF0E0718.toInt() else Color.WHITE
                            setImageDrawable(VectorIconDrawable(KitIcon.CHECK, iconColor))
                            val cSz = KitCompat.dp(context, 16)
                            layoutParams = FrameLayout.LayoutParams(cSz, cSz, Gravity.CENTER)
                        })
                    }
                }
                cell.addView(swatchWrap)
                cell.addView(TextView(context).apply {
                    text = preset.label
                    setTextColor(if (isSel) 0xFFFFFFFF.toInt() else 0xB3E2E8F0.toInt())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    typeface = if (isSel) KitCompat.boldTypeface() else KitCompat.regularTypeface()
                    gravity = Gravity.CENTER
                    maxLines = 1
                    layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                        topMargin = KitCompat.dp(context, 3)
                    }
                })
                row.addView(cell)
            }
            wrapper.addView(row)
        }

        // Custom color picker row
        val openPicker = {
            ColorPickerDialog.show(context, activeTheme.color) { pickedColor ->
                prefs.customAccentColor = pickedColor
                prefs.useCustomAccent = true
                prefs.adaptiveWallpaperColor = false
                onSettingsChanged?.invoke()
                rebuild()
            }
        }
        val customColor = prefs.customAccentColor
        val customRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            minimumHeight = KitCompat.dp(context, 56)
            setPadding(
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 8)
            )
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(
                    context,
                    KitCompat.createRoundRectDrawable(
                        KitCompat.withAlpha(if (useCustom) customColor else activeTheme.color, if (useCustom) 0x24 else 0x14),
                        KitCompat.dpF(context, 14f),
                        KitCompat.dp(context, 1),
                        KitCompat.withAlpha(if (useCustom) customColor else activeTheme.color, if (useCustom) 0x88 else 0x44)
                    ),
                    cornerRadiusDp = 14f
                )
            )
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = KitCompat.dp(context, 12)
            }
            setOnClickListener { openPicker() }
        }
        val customSwatchWrap = FrameLayout(context).apply {
            val sz = KitCompat.dp(context, 34)
            layoutParams = LayoutParams(sz, sz).apply {
                rightMargin = KitCompat.dp(context, 12)
            }
            addView(View(context).apply {
                layoutParams = FrameLayout.LayoutParams(sz, sz, Gravity.CENTER)
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createCircleDrawable(
                        customColor,
                        if (useCustom) KitCompat.dp(context, 2.5f).coerceAtLeast(2) else KitCompat.dp(context, 1),
                        if (useCustom) Color.WHITE else 0x66FFFFFF
                    )
                )
            })
            if (useCustom) {
                addView(ImageView(context).apply {
                    val iconColor = if (isLightColor(customColor)) 0xFF0E0718.toInt() else Color.WHITE
                    setImageDrawable(VectorIconDrawable(KitIcon.CHECK, iconColor))
                    contentDescription = context.getString(R.string.custom_color_btn)
                    val cSz = KitCompat.dp(context, 16)
                    layoutParams = FrameLayout.LayoutParams(cSz, cSz, Gravity.CENTER)
                })
            } else {
                addView(ImageView(context).apply {
                    val iconColor = if (isLightColor(customColor)) 0xFF0E0718.toInt() else Color.WHITE
                    setImageDrawable(VectorIconDrawable(KitIcon.PLUS, iconColor))
                    contentDescription = context.getString(R.string.custom_color_btn)
                    val cSz = KitCompat.dp(context, 16)
                    layoutParams = FrameLayout.LayoutParams(cSz, cSz, Gravity.CENTER)
                })
            }
        }
        val customTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = KitCompat.dp(context, 8)
            }
        }
        customTextCol.addView(TextView(context).apply {
            text = context.getString(R.string.custom_color_btn)
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = KitCompat.boldTypeface()
        })
        customTextCol.addView(TextView(context).apply {
            text = if (useCustom) {
                AccentTheme.formatHex(customColor)
            } else {
                context.getString(R.string.custom_color_desc)
            }
            setTextColor(if (useCustom) customColor else 0xA6D8B4FE.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            maxLines = 1
        })
        val pillBg = if (useCustom) customColor else activeTheme.color
        val pillFg = if (isLightColor(pillBg)) 0xFF0E0718.toInt() else Color.WHITE
        val customBtn = TextView(context).apply {
            text = context.getString(R.string.custom_color_action)
            setTextColor(pillFg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            maxLines = 1
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 48)
            setPadding(KitCompat.dp(context, 12), 0, KitCompat.dp(context, 12), 0)
            isClickable = true
            isFocusable = true
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(
                    context,
                    KitCompat.createRoundRectDrawable(pillBg, KitCompat.dpF(context, 12f)),
                    cornerRadiusDp = 12f
                )
            )
            setOnClickListener { openPicker() }
        }
        customRow.addView(customSwatchWrap)
        customRow.addView(customTextCol)
        customRow.addView(customBtn)
        wrapper.addView(customRow)
        return wrapper
    }

    private fun createActionRow(
        icon: KitIcon,
        title: String,
        subtitle: String?,
        tint: Int,
        onClick: () -> Unit
    ): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = KitCompat.dp(context, 56)
            setPadding(KitCompat.dp(context, 16), KitCompat.dp(context, 10), KitCompat.dp(context, 16), KitCompat.dp(context, 10))
            isClickable = true
            isFocusable = true
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 0f, highlightColor = 0x26D8B4FE)
            )
            setOnClickListener { onClick() }
        }
        row.addView(ImageView(context).apply {
            setImageDrawable(VectorIconDrawable(icon, tint))
            val sz = KitCompat.dp(context, 22)
            layoutParams = LayoutParams(sz, sz).apply {
                rightMargin = KitCompat.dp(context, 16)
            }
        })
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(context).apply {
            text = title
            setTextColor(tint)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = KitCompat.regularTypeface()
        })
        if (!subtitle.isNullOrEmpty()) {
            textCol.addView(TextView(context).apply {
                text = subtitle
                setTextColor(0xA6D8B4FE.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = KitCompat.dp(context, 2)
                }
            })
        }
        row.addView(textCol)
        return row
    }

    private fun createApplyWallpaperBanner(accent: Int): View {
        val mode = prefs.wallpaperMode
        val isSystem = mode == WallpaperMode.SYSTEM
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = KitCompat.dp(context, 72)
            setPadding(
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 12)
            )
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(R.string.settings_apply_wp_system)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(
                    context,
                    if (isSystem) null else KitCompat.createRoundRectDrawable(
                        KitCompat.withAlpha(accent, 0x18),
                        0f
                    ),
                    cornerRadiusDp = 0f,
                    highlightColor = 0x26D8B4FE
                )
            )
            setOnClickListener { onApplyWallpaperToSystem?.invoke() }
        }

        val thumbW = KitCompat.dp(context, 44)
        val thumbH = KitCompat.dp(context, 60)
        val cornerPx = KitCompat.dpF(context, 9f)
        val thumbFrame = FrameLayout(context).apply {
            layoutParams = LayoutParams(thumbW, thumbH).apply {
                rightMargin = KitCompat.dp(context, 14)
            }
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(
                    0x2A000000,
                    cornerPx,
                    KitCompat.dp(context, 1),
                    KitCompat.withAlpha(accent, if (isSystem) 0x44 else 0xAA)
                )
            )
            if (Build.VERSION.SDK_INT >= 21) {
                outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
                clipToOutline = true
            }
        }
        val previewBmp = if (!isSystem) {
            KitCompat.createWallpaperPreview(
                context,
                mode,
                prefs.activeTheme,
                prefs.getCustomWallpaperFile(),
                R.drawable.img_kitkat_wallpaper,
                thumbW * 2,
                thumbH * 2
            )
        } else {
            null
        }
        if (previewBmp != null) {
            thumbFrame.addView(ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(previewBmp)
                contentDescription = context.getString(R.string.cd_wallpaper)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            })
        } else {
            thumbFrame.addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.WALLPAPER, if (isSystem) 0x88D8B4FE.toInt() else accent))
                contentDescription = context.getString(R.string.cd_wallpaper)
                val iconSz = KitCompat.dp(context, 22)
                layoutParams = FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER)
            })
        }
        // Border overlay stays sharp above CENTER_CROP image on all APIs including KitKat
        thumbFrame.addView(View(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(
                    Color.TRANSPARENT,
                    cornerPx,
                    KitCompat.dp(context, 1),
                    KitCompat.withAlpha(accent, if (isSystem) 0x44 else 0xAA)
                )
            )
        })
        row.addView(thumbFrame)

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = KitCompat.dp(context, 10)
            }
        }
        textCol.addView(TextView(context).apply {
            text = context.getString(R.string.settings_apply_wp_system)
            setTextColor(if (isSystem) 0xA6D8B4FE.toInt() else 0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = if (isSystem) KitCompat.regularTypeface() else KitCompat.boldTypeface()
        })
        textCol.addView(TextView(context).apply {
            text = when (mode) {
                WallpaperMode.VIOLET_LIGHTNING -> "${context.getString(R.string.option_wp_violet_themed)} • ${prefs.activeTheme.label}"
                WallpaperMode.BUILTIN_KITKAT -> context.getString(R.string.option_wp_builtin)
                WallpaperMode.CUSTOM_GALLERY -> context.getString(R.string.option_wp_gallery)
                WallpaperMode.SYSTEM -> context.getString(R.string.toast_wp_already_system)
            }
            setTextColor(0xB3D8B4FE.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 2
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = KitCompat.dp(context, 2)
            }
        })
        row.addView(textCol)

        val btnBg = if (isSystem) 0x22C084FC else accent
        val btnFg = when {
            isSystem -> 0x88D8B4FE.toInt()
            isLightColor(accent) -> 0xFF0E0718.toInt()
            else -> Color.WHITE
        }
        row.addView(TextView(context).apply {
            text = context.getString(R.string.settings_wp_apply_btn)
            setTextColor(btnFg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            maxLines = 1
            isClickable = true
            isFocusable = true
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 48)
            setPadding(KitCompat.dp(context, 14), 0, KitCompat.dp(context, 14), 0)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(
                    context,
                    KitCompat.createRoundRectDrawable(btnBg, KitCompat.dpF(context, 14f)),
                    cornerRadiusDp = 14f
                )
            )
            setOnClickListener { onApplyWallpaperToSystem?.invoke() }
        })
        return row
    }

    private fun isLightColor(color: Int): Boolean {
        val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
        return lum > 0.62
    }
}
