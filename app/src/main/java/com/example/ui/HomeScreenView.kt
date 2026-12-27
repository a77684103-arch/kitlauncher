package com.example.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.DragEvent
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import kotlin.math.hypot
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.data.AppRepository
import com.example.data.LauncherPrefs
import com.example.model.AppEntry
import com.example.model.ClockStyle
import com.example.model.FolderData
import com.example.model.IconStyle
import com.example.model.LauncherStyle
import com.example.model.SpringStiffness
import com.example.model.WallpaperMode

/**
 * Adaptive dark-purple glass KitLauncher Home Screen.
 * - Portrait: classic vertical layout (search, lightning clock card, icon grid, CPU/RAM strip, dock).
 * - Landscape (tablets): full-width 2-column dashboard (left: clock card + CPU/RAM + music,
 *   right: spacious rounded-square icon pager grid, bottom: balanced centered glass dock).
 * Zero animations/blurs — runs smoothly even on old Android 4.4 KitKat tablets.
 */
class HomeScreenView(
    context: Context,
    private val prefs: LauncherPrefs,
    private val repo: AppRepository
) : FrameLayout(context) {

    var onSearchClick: (() -> Unit)? = null
    var onAllAppsClick: (() -> Unit)? = null
    var onSettingsClick: (() -> Unit)? = null
    var onClockClick: (() -> Unit)? = null
    var onMusicClick: (() -> Unit)? = null
    var onAppClick: ((AppEntry) -> Unit)? = null
    var onAppClickFromView: ((AppEntry, View?) -> Unit)? = null
    var onAppLongClick: ((AppEntry, Boolean, Int) -> Unit)? = null
    var onFolderClick: ((FolderData) -> Unit)? = null
    var onFolderLongClick: ((FolderData) -> Unit)? = null
    var onItemDropped: ((sourceKey: String, targetKey: String) -> Unit)? = null
    var onMoveItemToEnd: ((sourceKey: String) -> Unit)? = null
    var onWallpaperLongClick: (() -> Unit)? = null
    var onBatchRemoveHome: ((List<String>) -> Unit)? = null
    var onBatchCreateFolder: ((List<String>) -> Unit)? = null
    var onBatchUninstall: ((List<String>) -> Unit)? = null

    private var multiSelectMode = false
    private val selectedKeys = LinkedHashSet<String>()
    private var visibleHomeAppKeys: List<String> = emptyList()
    val isInMultiSelectMode: Boolean get() = multiSelectMode

    private val wallpaperView: ImageView
    private val topScrim: View
    private val bottomScrim: View
    private val dragHintBanner: TextView
    private val multiTopBar: LinearLayout
    private val multiCountText: TextView
    private val multiSelectAllBtn: TextView
    private val multiCloseBtn: FrameLayout
    private val multiBottomBar: LinearLayout
    private val multiFolderBtn: LinearLayout
    private val multiRemoveBtn: LinearLayout
    private val multiUninstallBtn: LinearLayout
    private val outerWrapper: FrameLayout
    private val contentColumn: LinearLayout

    private var activeDragKey: String? = null
    private var dragHandledByOther = false
    private var dragMovedFar = false
    private var dragStartScreenX = 0f
    private var dragStartScreenY = 0f
    private var lastTouchScreenX = 0f
    private var lastTouchScreenY = 0f
    private val dragSlopPx: Float = KitCompat.dpF(context, 16f)
    private val tmpScreenLoc = IntArray(2)
    private var customWallpaperDrawable: Drawable? = null
    private var currentFoldersById: Map<String, FolderData> = emptyMap()

    private val searchWrapper: LinearLayout
    private val searchBar: LinearLayout
    private val searchLabel: TextView
    private val searchIconView: ImageView
    private val settingsBtn: FrameLayout
    private val settingsIconView: ImageView

    // Reusable workspace children reparented cleanly between portrait & landscape containers
    private val workspaceHost: FrameLayout
    private val landscapeSplitRow: LinearLayout
    private val landscapeLeftCol: LinearLayout
    private val landscapeRightCol: LinearLayout

    private val pager: HomePagerView
    private val page0: LinearLayout
    private val page0Spacer: View
    private val page1: LinearLayout
    private val page0Grid: LinearLayout
    private val page1Grid: LinearLayout
    private val page1EmptyHint: LinearLayout

    private val clockCard: LinearLayout
    private val clockBadge: TextView
    private val clockCardBg: LightningCardFrameDrawable
    private val hourText: TextView
    private val colonText: TextView
    private val minText: TextView
    private val dateText: TextView
    private val statusIcon: ImageView
    private val statusText: TextView

    private val pageIndicatorRow: LinearLayout
    private val dot0: View
    private val dot1: View

    private val monitorBar: LinearLayout
    private val waveView: ImageView
    private val waveDrawable: MiniWaveDrawable
    private val monitorText: TextView
    private val musicPill: LinearLayout
    private val musicIcon: ImageView
    private val musicBars: ImageView
    private val musicBarsDrawable: MusicBarsDrawable

    private val dockWrapper: FrameLayout
    private val dockCard: LinearLayout
    private val dockAllAppsView: ImageView
    private val allAppsDrawable: AllAppsCircleDrawable
    private val dockSlotContainers = arrayOfNulls<FrameLayout>(LauncherPrefs.DOCK_APP_SLOTS)

    private var cachedWallpaperMode: WallpaperMode? = null
    private var purpleWallpaper: PurpleFacetWallpaperDrawable? = null
    private var builtinWallpaper: Drawable? = null
    private var currentAppsByKey: Map<String, AppEntry> = emptyMap()
    private var currentKeyAliases: Map<String, String> = emptyMap()
    private var isLandscapeMode: Boolean? = null

    init {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)

        // 1. Full-bleed wallpaper layer
        wallpaperView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = context.getString(R.string.cd_wallpaper)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        addView(wallpaperView)

        // 2. Subtle translucent system bar scrims
        topScrim = View(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 84), Gravity.TOP)
        }
        KitCompat.setBackgroundCompat(topScrim, ScrimGradientDrawable(fromTop = true, peakAlpha = 0x8A))
        addView(topScrim)

        bottomScrim = View(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 120), Gravity.BOTTOM)
        }
        KitCompat.setBackgroundCompat(bottomScrim, ScrimGradientDrawable(fromTop = false, peakAlpha = 0xA8))
        addView(bottomScrim)

        // 3. Outer inset wrapper + main vertical column
        outerWrapper = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        contentColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL)
            setOnLongClickListener {
                if (activeDragKey != null) return@setOnLongClickListener true
                onWallpaperLongClick?.invoke()
                true
            }
            setOnDragListener { view, event ->
                if (event.action == DragEvent.ACTION_DRAG_LOCATION) {
                    recordDragMove(view, event)
                }
                true
            }
        }
        outerWrapper.addView(contentColumn)
        addView(outerWrapper)

        // Subtle drag-and-drop hint banner (visible only while dragging a Home tile)
        dragHintBanner = TextView(context).apply {
            text = context.getString(R.string.drag_hint)
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 8)
            )
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(
                    0xE6180E2A.toInt(),
                    KitCompat.dpF(context, 20f),
                    KitCompat.dp(context, 1),
                    0xAAC084FC.toInt()
                )
            )
            layoutParams = LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = KitCompat.dp(context, 64)
            }
        }
        addView(dragHintBanner)

        // Multi-select floating top bar & bottom action bar (added inside outerWrapper so insets apply automatically)
        multiTopBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            minimumHeight = KitCompat.dp(context, 52)
            setPadding(
                KitCompat.dp(context, 6),
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 4)
            )
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            ).apply {
                setMargins(
                    KitCompat.dp(context, 14),
                    KitCompat.dp(context, 8),
                    KitCompat.dp(context, 14),
                    0
                )
            }
        }
        multiCloseBtn = FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(R.string.cd_close)
            val sz = KitCompat.dp(context, 48)
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 24f))
            addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.CLOSE, 0xFFF3E8FF.toInt()))
                val iSz = KitCompat.dp(context, 20)
                layoutParams = LayoutParams(iSz, iSz, Gravity.CENTER)
            })
            setOnClickListener { exitMultiSelect() }
        }
        multiCountText = TextView(context).apply {
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = KitCompat.boldTypeface()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = KitCompat.dp(context, 4)
            }
        }
        multiSelectAllBtn = TextView(context).apply {
            text = context.getString(R.string.multi_select_all)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 48)
            setPadding(KitCompat.dp(context, 14), 0, KitCompat.dp(context, 14), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (selectedKeys.size >= visibleHomeAppKeys.size && visibleHomeAppKeys.isNotEmpty()) {
                    selectedKeys.clear()
                } else {
                    selectedKeys.clear()
                    selectedKeys.addAll(visibleHomeAppKeys)
                }
                updateMultiSelectBars()
                rebuildHomeGrids()
            }
        }
        multiTopBar.addView(multiCloseBtn)
        multiTopBar.addView(multiCountText)
        multiTopBar.addView(multiSelectAllBtn)
        outerWrapper.addView(multiTopBar)

        multiBottomBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 6),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 6)
            )
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                setMargins(
                    KitCompat.dp(context, 12),
                    0,
                    KitCompat.dp(context, 12),
                    KitCompat.dp(context, 12)
                )
            }
        }
        multiFolderBtn = createMultiActionBtn(KitIcon.PLUS, R.string.multi_action_folder) {
            if (selectedKeys.isNotEmpty()) onBatchCreateFolder?.invoke(selectedKeys.toList())
        }
        multiRemoveBtn = createMultiActionBtn(KitIcon.EYE_OFF, R.string.multi_action_remove) {
            if (selectedKeys.isNotEmpty()) onBatchRemoveHome?.invoke(selectedKeys.toList())
        }
        multiUninstallBtn = createMultiActionBtn(KitIcon.TRASH, R.string.multi_action_uninstall) {
            if (selectedKeys.isNotEmpty()) onBatchUninstall?.invoke(selectedKeys.toList())
        }
        multiBottomBar.addView(multiFolderBtn)
        multiBottomBar.addView(multiRemoveBtn)
        multiBottomBar.addView(multiUninstallBtn)
        outerWrapper.addView(multiBottomBar)

        // 4. Frosted violet glass search bar
        searchWrapper = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 6)
            )
        }
        searchBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = KitCompat.dp(context, 48)
            contentDescription = context.getString(R.string.cd_search)
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                KitCompat.dp(context, 52)
            )
            setPadding(KitCompat.dp(context, 18), 0, KitCompat.dp(context, 4), 0)
            setOnClickListener { onSearchClick?.invoke() }
            KitSpring.attachPressSpring(this, 0.96f) { prefs.springStiffness }
        }
        searchLabel = TextView(context).apply {
            text = context.getString(R.string.pixel_search_hint)
            setTextColor(0xF2F3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = KitCompat.regularTypeface()
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        searchIconView = ImageView(context).apply {
            val sz = KitCompat.dp(context, 20)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                rightMargin = KitCompat.dp(context, 10)
            }
        }
        settingsIconView = ImageView(context).apply {
            val sz = KitCompat.dp(context, 20)
            layoutParams = LayoutParams(sz, sz, Gravity.CENTER)
        }
        settingsBtn = FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(R.string.cd_settings)
            val sz = KitCompat.dp(context, 48)
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            addView(settingsIconView)
            setOnClickListener { onSettingsClick?.invoke() }
            KitSpring.attachPressSpring(this, 0.88f) { prefs.springStiffness }
        }
        searchBar.addView(searchIconView)
        searchBar.addView(searchLabel)
        searchBar.addView(settingsBtn)
        searchWrapper.addView(searchBar)

        // 5. Clock card with static electric violet lightning corner arcs
        clockCardBg = LightningCardFrameDrawable(
            prefs.activeTheme.color,
            KitCompat.dpF(context, 18f),
            prefs.activeTheme.bgSurface
        )
        clockCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(R.string.cd_clock)
            setPadding(
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 18)
            )
            KitCompat.setBackgroundCompat(this, clockCardBg)
            setOnClickListener { onClockClick?.invoke() }
            KitSpring.attachPressSpring(this, 0.97f) { prefs.springStiffness }
        }

        val badgeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        clockBadge = TextView(context).apply {
            text = context.getString(R.string.clock_badge)
            setTextColor(0xB3E9D5FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = KitCompat.regularTypeface()
            setPadding(KitCompat.dp(context, 6), 0, 0, 0)
        }
        badgeRow.addView(clockBadge)
        clockCard.addView(badgeRow)

        val clockRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = KitCompat.dp(context, 2)
            }
        }
        hourText = TextView(context).apply {
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 62f)
            includeFontPadding = false
            setShadowLayer(12f, 0f, 2f, 0x883B0764.toInt())
        }
        colonText = TextView(context).apply {
            text = ":"
            setTextColor(0xFFE9D5FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 58f)
            includeFontPadding = false
            setShadowLayer(10f, 0f, 2f, 0x773B0764.toInt())
            setPadding(KitCompat.dp(context, 2), 0, KitCompat.dp(context, 2), KitCompat.dp(context, 4))
        }
        minText = TextView(context).apply {
            setTextColor(0xFFF3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 62f)
            includeFontPadding = false
            setShadowLayer(12f, 0f, 2f, 0x883B0764.toInt())
        }
        clockRow.addView(hourText)
        clockRow.addView(colonText)
        clockRow.addView(minText)
        clockCard.addView(clockRow)

        dateText = TextView(context).apply {
            setTextColor(0xE8E9D5FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = KitCompat.boldTypeface()
            letterSpacingCompat(this, 0.08f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = KitCompat.dp(context, 4)
            }
        }
        clockCard.addView(dateText)

        val statusRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = KitCompat.dp(context, 10)
            }
        }
        statusIcon = ImageView(context).apply {
            val sz = KitCompat.dp(context, 22)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                rightMargin = KitCompat.dp(context, 8)
            }
        }
        statusText = TextView(context).apply {
            setTextColor(0xF5F3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = KitCompat.regularTypeface()
        }
        statusRow.addView(statusIcon)
        statusRow.addView(statusText)
        clockCard.addView(statusRow)

        // 6. Real CPU/RAM Monitor strip + Music shortcut pill
        monitorBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 6),
                KitCompat.dp(context, 4)
            )
        }
        waveDrawable = MiniWaveDrawable(prefs.activeTheme.color)
        waveView = ImageView(context).apply {
            setImageDrawable(waveDrawable)
            layoutParams = LinearLayout.LayoutParams(KitCompat.dp(context, 48), KitCompat.dp(context, 22)).apply {
                rightMargin = KitCompat.dp(context, 10)
            }
        }
        monitorText = TextView(context).apply {
            setTextColor(0xF0F3E8FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = KitCompat.regularTypeface()
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        musicPill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(R.string.cd_music)
            minimumHeight = KitCompat.dp(context, 48)
            setPadding(KitCompat.dp(context, 10), 0, KitCompat.dp(context, 10), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                KitCompat.dp(context, 36)
            )
            setOnClickListener { onMusicClick?.invoke() }
        }
        musicIcon = ImageView(context).apply {
            val sz = KitCompat.dp(context, 16)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                rightMargin = KitCompat.dp(context, 6)
            }
        }
        musicBarsDrawable = MusicBarsDrawable(prefs.activeTheme.color)
        musicBars = ImageView(context).apply {
            setImageDrawable(musicBarsDrawable)
            layoutParams = LinearLayout.LayoutParams(KitCompat.dp(context, 38), KitCompat.dp(context, 15))
        }
        musicPill.addView(musicIcon)
        musicPill.addView(musicBars)
        monitorBar.addView(waveView)
        monitorBar.addView(monitorText)
        monitorBar.addView(musicPill)

        // 7. Swipeable 2-page workspace pager
        pager = HomePagerView(context).apply {
            onPageChanged = { page -> updatePageIndicator(page) }
            onSwipeUp = { onAllAppsClick?.invoke() }
        }

        page0 = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        page0Spacer = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        page0Grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        pager.addView(page0)

        page1 = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 2)
            )
        }
        val page1Header = TextView(context).apply {
            text = context.getString(R.string.page_apps_title).uppercase()
            setTextColor(0xCCE9D5FF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = KitCompat.boldTypeface()
            letterSpacingCompat(this, 0.08f)
            setPadding(KitCompat.dp(context, 10), 0, KitCompat.dp(context, 10), KitCompat.dp(context, 8))
        }
        page1.addView(page1Header)

        page1Grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        page1.addView(page1Grid)

        page1EmptyHint = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(
                KitCompat.dp(context, 24),
                KitCompat.dp(context, 24),
                KitCompat.dp(context, 24),
                KitCompat.dp(context, 24)
            )
            addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.PLUS, 0xFFE9D5FF.toInt()))
                val sz = KitCompat.dp(context, 28)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                    bottomMargin = KitCompat.dp(context, 10)
                }
            })
            addView(TextView(context).apply {
                text = context.getString(R.string.empty_home_slot)
                setTextColor(0xDDE9D5FF.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                typeface = KitCompat.regularTypeface()
            })
            isClickable = true
            isFocusable = true
            setOnClickListener { onAllAppsClick?.invoke() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(
                    KitCompat.dp(context, 16),
                    KitCompat.dp(context, 16),
                    KitCompat.dp(context, 16),
                    0
                )
            }
        }
        page1.addView(page1EmptyHint)
        pager.addView(page1)

        // 8. Page indicator row
        pageIndicatorRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        dot0 = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(KitCompat.dp(context, 20), KitCompat.dp(context, 4)).apply {
                rightMargin = KitCompat.dp(context, 6)
            }
            setOnClickListener { pager.snapToPage(0) }
        }
        dot1 = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(KitCompat.dp(context, 8), KitCompat.dp(context, 4))
            setOnClickListener { pager.snapToPage(1) }
        }
        pageIndicatorRow.addView(dot0)
        pageIndicatorRow.addView(dot1)

        // 9. Adaptive Workspace host & Landscape split panes
        workspaceHost = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        landscapeSplitRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setPadding(
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 4)
            )
        }
        landscapeLeftCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.42f).apply {
                rightMargin = KitCompat.dp(context, 12)
            }
        }
        landscapeRightCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.58f)
        }
        landscapeSplitRow.addView(landscapeLeftCol)
        landscapeSplitRow.addView(landscapeRightCol)
        contentColumn.addView(workspaceHost)

        // 10. Dock wrapper centers dock comfortably on wide landscape tablets
        dockWrapper = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding(
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 10)
            )
        }
        dockCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 7),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 7)
            )
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL
            )
        }
        allAppsDrawable = AllAppsCircleDrawable(prefs.activeTheme.color)
        dockAllAppsView = ImageView(context).apply {
            setImageDrawable(allAppsDrawable)
            val sz = KitCompat.dp(context, 50)
            layoutParams = LayoutParams(sz, sz, Gravity.CENTER)
        }

        for (i in 0 until 5) {
            if (i == 2) {
                val allAppsBtn = FrameLayout(context).apply {
                    isClickable = true
                    isFocusable = true
                    contentDescription = context.getString(R.string.cd_all_apps)
                    minimumWidth = KitCompat.dp(context, 48)
                    minimumHeight = KitCompat.dp(context, 54)
                    layoutParams = LinearLayout.LayoutParams(0, KitCompat.dp(context, 56), 1f)
                    addView(dockAllAppsView)
                    KitCompat.setBackgroundCompat(
                        this,
                        KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 30f, highlightColor = 0x44E9D5FF)
                    )
                    setOnClickListener { onAllAppsClick?.invoke() }
                    KitSpring.attachPressSpring(this, 0.87f) { prefs.springStiffness }
                }
                dockCard.addView(allAppsBtn)
            } else {
                val slotIndex = if (i < 2) i else i - 1
                val slotBox = FrameLayout(context).apply {
                    minimumHeight = KitCompat.dp(context, 54)
                    layoutParams = LinearLayout.LayoutParams(0, KitCompat.dp(context, 56), 1f)
                }
                dockSlotContainers[slotIndex] = slotBox
                dockCard.addView(slotBox)
            }
        }
        dockWrapper.addView(dockCard)
        contentColumn.addView(dockWrapper)
        contentColumn.addView(searchWrapper)

        val dm = context.resources.displayMetrics
        applyLayoutMode(landscape = dm.widthPixels > dm.heightPixels * 1.15f)
        applyAppearance()
        updateClock()
        updateBattery()
        updateSystemStats()
        updatePageIndicator(0)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val landscape = w > h * 1.15f
        if (isLandscapeMode != landscape) {
            post { applyLayoutMode(landscape) }
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availW = MeasureSpec.getSize(widthMeasureSpec)
        val availH = MeasureSpec.getSize(heightMeasureSpec)
        val landscape = availW > availH * 1.15f

        val maxW = if (landscape) KitCompat.dp(context, 1080) else KitCompat.dp(context, 560)
        val targetColW = if (availW > maxW) maxW else LayoutParams.MATCH_PARENT
        val colLp = contentColumn.layoutParams as LayoutParams
        if (colLp.width != targetColW) {
            colLp.width = targetColW
            contentColumn.layoutParams = colLp
        }

        val dockTargetW = if (landscape) {
            val desired = (availW * 0.62f).toInt()
            desired.coerceIn(KitCompat.dp(context, 380), KitCompat.dp(context, 560))
        } else {
            LayoutParams.MATCH_PARENT
        }
        val dockLp = dockCard.layoutParams as LayoutParams
        if (dockLp.width != dockTargetW) {
            dockLp.width = dockTargetW
            dockCard.layoutParams = dockLp
        }

        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun detachFromParent(view: View) {
        val p = view.parent as? ViewGroup
        p?.removeView(view)
    }

    private fun applyLayoutMode(landscape: Boolean) {
        isLandscapeMode = landscape
        detachFromParent(clockCard)
        detachFromParent(monitorBar)
        detachFromParent(pager)
        detachFromParent(pageIndicatorRow)
        detachFromParent(page0Spacer)
        detachFromParent(page0Grid)
        workspaceHost.removeAllViews()
        landscapeLeftCol.removeAllViews()
        landscapeRightCol.removeAllViews()
        page0.removeAllViews()

        if (landscape) {
            // --- Tablet Landscape 2-Column Dashboard ---
            searchWrapper.setPadding(
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 2)
            )
            clockCard.setPadding(
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 18)
            )
            hourText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 58f)
            colonText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 54f)
            minText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 58f)

            clockCard.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = KitCompat.dp(context, 10)
            }
            monitorBar.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                KitCompat.dp(context, 48)
            )
            landscapeLeftCol.addView(clockCard)
            landscapeLeftCol.addView(monitorBar)

            page0.gravity = Gravity.CENTER_VERTICAL
            page0.setPadding(
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 2)
            )
            page0.addView(page0Grid)

            pager.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            pageIndicatorRow.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                KitCompat.dp(context, 14)
            )
            landscapeRightCol.addView(pager)
            landscapeRightCol.addView(pageIndicatorRow)
            workspaceHost.addView(landscapeSplitRow)

            dockWrapper.setPadding(
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 16),
                KitCompat.dp(context, 8)
            )
        } else {
            // --- Classic Vertical Portrait Layout ---
            searchWrapper.setPadding(
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 6)
            )
            clockCard.setPadding(
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 18)
            )
            hourText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 62f)
            colonText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 58f)
            minText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 62f)

            clockCard.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = KitCompat.dp(context, 10)
            }
            page0.gravity = Gravity.TOP
            page0.setPadding(
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 10),
                KitCompat.dp(context, 2)
            )
            page0.addView(clockCard)
            page0.addView(page0Spacer)
            page0.addView(page0Grid)

            val portraitStack = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            }
            pager.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            pageIndicatorRow.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                KitCompat.dp(context, 16)
            )
            monitorBar.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                KitCompat.dp(context, 48)
            ).apply {
                setMargins(
                    KitCompat.dp(context, 14),
                    KitCompat.dp(context, 4),
                    KitCompat.dp(context, 14),
                    KitCompat.dp(context, 4)
                )
            }
            portraitStack.addView(pager)
            portraitStack.addView(pageIndicatorRow)
            portraitStack.addView(monitorBar)
            workspaceHost.addView(portraitStack)

            dockWrapper.setPadding(
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 12),
                KitCompat.dp(context, 12)
            )
        }

        if (currentAppsByKey.isNotEmpty()) {
            rebuildHomeGrids()
        }
    }

    private fun letterSpacingCompat(tv: TextView, value: Float) {
        if (Build.VERSION.SDK_INT >= 21) {
            tv.letterSpacing = value
        }
    }

    fun applyInsets(insets: SystemInsets) {
        outerWrapper.setPadding(insets.left, insets.top, insets.right, insets.bottom)
        topScrim.layoutParams = (topScrim.layoutParams as LayoutParams).apply {
            height = insets.top + KitCompat.dp(context, 64)
        }
        bottomScrim.layoutParams = (bottomScrim.layoutParams as LayoutParams).apply {
            height = insets.bottom + KitCompat.dp(context, 108)
        }
    }

    /** Smoothly drives API 31+ backdrop blur & subtle zoom on desktop while drawer/overlay opens. */
    fun setBackdropBlurProgress(progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        KitSpring.applyBackdropBlur(wallpaperView, p * KitCompat.dpF(context, 18f))
        val scale = 1f + p * 0.045f
        wallpaperView.scaleX = scale
        wallpaperView.scaleY = scale
        outerWrapper.alpha = (1f - p * 0.28f).coerceIn(0.68f, 1f)
        outerWrapper.scaleX = 1f - p * 0.04f
        outerWrapper.scaleY = 1f - p * 0.04f
    }

    fun applyAppearance() {
        val preset = prefs.activeTheme
        val style = prefs.launcherStyle
        val isGlass = style == LauncherStyle.N1X_GLASS
        val isLight = style == LauncherStyle.PIXEL_LIGHT
        val accent = preset.color
        val rimColor = when {
            isGlass -> KitCompat.withAlpha(accent, 0x88)
            isLight -> 0x1A000000
            else -> KitCompat.withAlpha(0xFFFFFFFF.toInt(), 0x18)
        }
        val pillFill = when {
            isGlass -> KitCompat.withAlpha(preset.bgSurface, 0x82)
            isLight -> 0xF2FFFFFF.toInt()
            else -> 0xE622202B.toInt()
        }
        val inkColor = if (isLight) 0xFF1D1B20.toInt() else 0xFFF3E8FF.toInt()
        val mutedInk = if (isLight) 0xCC49454F.toInt() else 0xD0E6E1E5.toInt()

        // Full-pill bottom Search Bar (28dp radius)
        val pillBg = KitCompat.createRoundRectDrawable(
            fillColor = pillFill,
            cornerRadiusPx = KitCompat.dpF(context, 28f),
            strokeWidthPx = KitCompat.dp(context, if (isGlass) 1.2f else 0.8f).coerceAtLeast(1),
            strokeColor = rimColor
        )
        KitCompat.setBackgroundCompat(
            searchBar,
            KitCompat.createRippleOrSelector(context, pillBg, cornerRadiusDp = 28f)
        )
        KitCompat.setElevationCompat(searchBar, KitCompat.dpF(context, if (isGlass) 4f else 6f))
        searchLabel.setTextColor(mutedInk)
        searchLabel.text = context.getString(R.string.pixel_search_hint)
        searchIconView.setImageDrawable(VectorIconDrawable(KitIcon.SEARCH, if (isGlass) accent else mutedInk))
        settingsIconView.setImageDrawable(VectorIconDrawable(KitIcon.SETTINGS, accent))
        KitCompat.setBackgroundCompat(
            settingsBtn,
            KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 24f)
        )

        // Top At a Glance zone: clean airy Pixel OS typography vs N1x Glass lightning card
        if (isGlass) {
            clockCard.gravity = Gravity.CENTER_HORIZONTAL
            clockBadge.visibility = View.VISIBLE
            clockCardBg.setTheme(accent, preset.bgSurface)
            KitCompat.setBackgroundCompat(clockCard, clockCardBg)
            hourText.setTextColor(0xFFF3E8FF.toInt())
            colonText.setTextColor(0xFFE9D5FF.toInt())
            minText.setTextColor(0xFFF3E8FF.toInt())
            dateText.setTextColor(0xE8E9D5FF.toInt())
            statusText.setTextColor(0xE8E9D5FF.toInt())
        } else {
            // Pixel OS clean At a Glance card — generous air, no boxy border, strong wallpaper legibility
            clockCard.gravity = Gravity.START
            clockBadge.visibility = View.GONE
            KitCompat.setBackgroundCompat(clockCard, null)
            hourText.setTextColor(Color.WHITE)
            colonText.setTextColor(0xEEFFFFFF.toInt())
            minText.setTextColor(Color.WHITE)
            dateText.setTextColor(0xF5FFFFFF.toInt())
            statusText.setTextColor(0xF0FFFFFF.toInt())
            hourText.setShadowLayer(14f, 0f, 3f, 0x99000000.toInt())
            colonText.setShadowLayer(12f, 0f, 3f, 0x88000000.toInt())
            minText.setShadowLayer(14f, 0f, 3f, 0x99000000.toInt())
            dateText.setShadowLayer(10f, 0f, 2f, 0xAA000000.toInt())
            statusText.setShadowLayer(8f, 0f, 2f, 0xAA000000.toInt())
        }
        statusIcon.setImageDrawable(VectorIconDrawable(KitIcon.CLOUD_BOLT, accent))

        if (prefs.clockStyle == ClockStyle.KITKAT_THIN) {
            hourText.typeface = KitCompat.thinTypeface()
            minText.typeface = KitCompat.thinTypeface()
            colonText.typeface = KitCompat.thinTypeface()
        } else {
            hourText.typeface = KitCompat.regularTypeface()
            minText.typeface = KitCompat.regularTypeface()
            colonText.typeface = KitCompat.regularTypeface()
        }

        KitCompat.setBackgroundCompat(
            page1EmptyHint,
            KitCompat.createRippleOrSelector(
                context,
                KitCompat.createRoundRectDrawable(
                    fillColor = pillFill,
                    cornerRadiusPx = KitCompat.dpF(context, 24f),
                    strokeWidthPx = KitCompat.dp(context, 1),
                    strokeColor = rimColor
                ),
                cornerRadiusDp = 24f
            )
        )

        monitorBar.visibility = if (prefs.showSysMonitor) View.VISIBLE else View.GONE
        KitCompat.setBackgroundCompat(
            monitorBar,
            KitCompat.createRoundRectDrawable(
                fillColor = pillFill,
                cornerRadiusPx = KitCompat.dpF(context, 24f),
                strokeWidthPx = KitCompat.dp(context, if (isGlass) 1.2f else 0.8f).coerceAtLeast(1),
                strokeColor = rimColor
            )
        )
        monitorText.setTextColor(inkColor)
        waveDrawable.setTintColor(accent)
        musicBarsDrawable.setTintColor(if (isLight) 0xCC1D1B20.toInt() else 0xE8E9D5FF.toInt())
        musicIcon.setImageDrawable(VectorIconDrawable(KitIcon.MUSIC, accent))
        val musicBg = KitCompat.createRoundRectDrawable(
            fillColor = KitCompat.withAlpha(accent, if (isLight) 0x20 else 0x28),
            cornerRadiusPx = KitCompat.dpF(context, 22f),
            strokeWidthPx = KitCompat.dp(context, 1),
            strokeColor = KitCompat.withAlpha(accent, 0x80)
        )
        KitCompat.setBackgroundCompat(
            musicPill,
            KitCompat.createRippleOrSelector(context, musicBg, cornerRadiusDp = 22f)
        )

        // Floating pill dock (30dp radius)
        KitCompat.setBackgroundCompat(
            dockCard,
            KitCompat.createRoundRectDrawable(
                fillColor = pillFill,
                cornerRadiusPx = KitCompat.dpF(context, 30f),
                strokeWidthPx = KitCompat.dp(context, if (isGlass) 1.2f else 0.8f).coerceAtLeast(1),
                strokeColor = rimColor
            )
        )
        KitCompat.setElevationCompat(dockCard, KitCompat.dpF(context, if (isGlass) 4f else 8f))
        allAppsDrawable.setAccent(accent)

        val wpMode = prefs.wallpaperMode
        if (cachedWallpaperMode != wpMode) {
            cachedWallpaperMode = wpMode
            when (wpMode) {
                WallpaperMode.VIOLET_LIGHTNING -> {
                    if (purpleWallpaper == null) {
                        purpleWallpaper = PurpleFacetWallpaperDrawable(accent, preset.bgDeep, preset.bgSurface)
                    } else {
                        purpleWallpaper?.setTheme(accent, preset.bgDeep, preset.bgSurface)
                    }
                    wallpaperView.setImageDrawable(purpleWallpaper)
                }
                WallpaperMode.BUILTIN_KITKAT -> {
                    wallpaperView.setImageDrawable(getBuiltinKitKatWallpaper())
                }
                WallpaperMode.CUSTOM_GALLERY -> {
                    val custom = getCustomGalleryWallpaper()
                    if (custom != null) {
                        wallpaperView.setImageDrawable(custom)
                    } else {
                        if (purpleWallpaper == null) purpleWallpaper = PurpleFacetWallpaperDrawable(accent, preset.bgDeep, preset.bgSurface)
                        purpleWallpaper?.setTheme(accent, preset.bgDeep, preset.bgSurface)
                        wallpaperView.setImageDrawable(purpleWallpaper)
                    }
                }
                WallpaperMode.SYSTEM -> {
                    val sysWp = try {
                        WallpaperManager.getInstance(context).drawable
                    } catch (_: SecurityException) {
                        null
                    } catch (_: Exception) {
                        null
                    }
                    if (sysWp != null) {
                        wallpaperView.setImageDrawable(sysWp)
                    } else {
                        if (purpleWallpaper == null) purpleWallpaper = PurpleFacetWallpaperDrawable(accent, preset.bgDeep, preset.bgSurface)
                        purpleWallpaper?.setTheme(accent, preset.bgDeep, preset.bgSurface)
                        wallpaperView.setImageDrawable(purpleWallpaper)
                    }
                }
            }
        } else if (wpMode == WallpaperMode.VIOLET_LIGHTNING) {
            purpleWallpaper?.setTheme(accent, preset.bgDeep, preset.bgSurface)
        } else if (wpMode == WallpaperMode.CUSTOM_GALLERY) {
            val custom = getCustomGalleryWallpaper()
            if (custom != null) wallpaperView.setImageDrawable(custom)
        }

        updatePageIndicator(pager.currentPage)
        updateClock()
        updateBattery()
        updateSystemStats()
    }

    private fun getBuiltinKitKatWallpaper(): Drawable {
        if (builtinWallpaper == null) {
            builtinWallpaper = KitCompat.decodeWallpaperSafe(context, R.drawable.img_kitkat_wallpaper)
                ?: ColorDrawable(0xFF0F1E36.toInt())
        }
        return builtinWallpaper!!
    }

    private fun getCustomGalleryWallpaper(): Drawable? {
        if (customWallpaperDrawable == null) {
            customWallpaperDrawable = KitCompat.loadCustomWallpaperFile(context, prefs.getCustomWallpaperFile())
        }
        return customWallpaperDrawable
    }

    fun reloadCustomWallpaper() {
        customWallpaperDrawable = null
        cachedWallpaperMode = null
        applyAppearance()
    }

    private fun updatePageIndicator(activePage: Int) {
        val accent = prefs.activeTheme.color
        val activeColor = if (accent == Color.WHITE) Color.WHITE else accent
        val inactiveColor = 0x55E9D5FF

        dot0.layoutParams = (dot0.layoutParams as LinearLayout.LayoutParams).apply {
            width = KitCompat.dp(context, if (activePage == 0) 20 else 8)
            height = KitCompat.dp(context, 4)
        }
        dot1.layoutParams = (dot1.layoutParams as LinearLayout.LayoutParams).apply {
            width = KitCompat.dp(context, if (activePage == 1) 20 else 8)
            height = KitCompat.dp(context, 4)
        }
        KitCompat.setBackgroundCompat(
            dot0,
            KitCompat.createRoundRectDrawable(
                if (activePage == 0) activeColor else inactiveColor,
                KitCompat.dpF(context, 2f)
            )
        )
        KitCompat.setBackgroundCompat(
            dot1,
            KitCompat.createRoundRectDrawable(
                if (activePage == 1) activeColor else inactiveColor,
                KitCompat.dpF(context, 2f)
            )
        )
    }

    fun updateClock() {
        val (hh, mm) = KitCompat.formatClockParts(use24h = prefs.use24HourClock)
        hourText.text = hh
        minText.text = mm
        dateText.text = KitCompat.formatRussianDateUpper()
    }

    fun updateBattery() {
        val snap = KitCompat.readBattery(context)
        val temp = snap.tempCelsius
        statusText.text = when {
            temp != null && snap.isCharging ->
                context.getString(R.string.status_battery_charging_fmt, temp, snap.percent)
            temp != null ->
                context.getString(R.string.status_battery_fmt, temp, snap.percent)
            snap.isCharging ->
                context.getString(R.string.status_battery_charging_simple_fmt, snap.percent)
            else ->
                context.getString(R.string.status_battery_simple_fmt, snap.percent)
        }
    }

    fun updateSystemStats() {
        if (!prefs.showSysMonitor) return
        val stats = KitCompat.readSystemStats(context)
        monitorText.text = when {
            stats.cpuMhz != null ->
                context.getString(R.string.monitor_cpu_ram_fmt, stats.cpuMhz, stats.ramUsedPercent)
            stats.cpuCores in 2..4 ->
                context.getString(R.string.monitor_cores_ram_fmt, stats.cpuCores, stats.ramUsedPercent)
            stats.cpuCores >= 5 ->
                context.getString(R.string.monitor_cores_many_ram_fmt, stats.cpuCores, stats.ramUsedPercent)
            else ->
                context.getString(R.string.monitor_ram_only_fmt, stats.ramUsedPercent)
        }
    }

    fun returnToHomePage(animate: Boolean = true) {
        pager.snapToPage(0, animate = animate)
    }

    fun bindApps(apps: List<AppEntry>, keyAliases: Map<String, String> = emptyMap()) {
        currentAppsByKey = apps.associateBy { it.componentKey }
        currentKeyAliases = keyAliases
        currentFoldersById = prefs.getFolders()
        rebuildHomeGrids()
        rebuildDock()
    }

    private fun resolveApp(key: String): AppEntry? =
        currentAppsByKey[currentKeyAliases[key] ?: key]

    private fun rebuildHomeGrids() {
        val preset = prefs.gridPreset
        val cols = preset.cols
        val page0Capacity = cols * preset.homeRows
        val page1Capacity = cols * 4
        val showLabels = prefs.showHomeLabels
        val iconPx = KitCompat.dp(context, prefs.iconSizePreset.iconDp)
        val labelSp = prefs.iconSizePreset.labelDp.toFloat()

        currentFoldersById = prefs.getFolders()
        val seenAppKeys = HashSet<String>()
        val pinnedKeys = prefs.getHomePins().filter { key ->
            if (FolderData.isFolderKey(key)) {
                currentFoldersById.containsKey(FolderData.extractId(key))
            } else {
                val resolved = resolveApp(key) ?: return@filter false
                seenAppKeys.add(resolved.componentKey)
            }
        }
        val p0Keys = pinnedKeys.take(page0Capacity)
        val p1Keys = if (pinnedKeys.size > page0Capacity) {
            pinnedKeys.drop(page0Capacity).take(page1Capacity)
        } else {
            emptyList()
        }
        visibleHomeAppKeys = (p0Keys + p1Keys).filter { !FolderData.isFolderKey(it) }
        if (multiSelectMode) {
            val validSet = visibleHomeAppKeys.toSet()
            selectedKeys.retainAll(validSet)
            updateMultiSelectBars()
        }

        populateGrid(page0Grid, p0Keys, cols, showLabels, iconPx, labelSp)
        populateGrid(page1Grid, p1Keys, cols, showLabels, iconPx, labelSp)
        page1EmptyHint.visibility = if (p1Keys.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun createMultiActionBtn(icon: KitIcon, labelRes: Int, onClick: () -> Unit): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 56)
            setPadding(KitCompat.dp(context, 8), KitCompat.dp(context, 6), KitCompat.dp(context, 8), KitCompat.dp(context, 6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            contentDescription = context.getString(labelRes)
            addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(icon, 0xFFF3E8FF.toInt()))
                val sz = KitCompat.dp(context, 22)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                    bottomMargin = KitCompat.dp(context, 3)
                }
            })
            addView(TextView(context).apply {
                text = context.getString(labelRes)
                setTextColor(0xFFF3E8FF.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = KitCompat.boldTypeface()
                maxLines = 1
            })
            setOnClickListener { onClick() }
        }

    fun enterMultiSelect(initialKey: String? = null) {
        multiSelectMode = true
        selectedKeys.clear()
        if (initialKey != null && !FolderData.isFolderKey(initialKey)) {
            selectedKeys.add(initialKey)
        }
        multiTopBar.visibility = View.VISIBLE
        multiBottomBar.visibility = View.VISIBLE
        dockWrapper.visibility = View.INVISIBLE
        searchWrapper.visibility = View.INVISIBLE
        updateMultiSelectBars()
        rebuildHomeGrids()
    }

    fun exitMultiSelect() {
        if (!multiSelectMode) return
        multiSelectMode = false
        selectedKeys.clear()
        multiTopBar.visibility = View.GONE
        multiBottomBar.visibility = View.GONE
        dockWrapper.visibility = View.VISIBLE
        searchWrapper.visibility = View.VISIBLE
        rebuildHomeGrids()
    }

    private fun updateMultiSelectBars() {
        val preset = prefs.activeTheme
        val accent = preset.color
        val count = selectedKeys.size
        val glassBg = KitCompat.withAlpha(preset.bgDeep, 0xEE)
        val stroke = KitCompat.withAlpha(accent, 0xAA)

        KitCompat.setBackgroundCompat(
            multiTopBar,
            KitCompat.createRoundRectDrawable(glassBg, KitCompat.dpF(context, 18f), KitCompat.dp(context, 1), stroke)
        )
        KitCompat.setBackgroundCompat(
            multiBottomBar,
            KitCompat.createRoundRectDrawable(glassBg, KitCompat.dpF(context, 22f), KitCompat.dp(context, 1), stroke)
        )

        multiCountText.text = context.getString(R.string.multi_selected_fmt, count)
        val allSelected = visibleHomeAppKeys.isNotEmpty() && count >= visibleHomeAppKeys.size
        multiSelectAllBtn.text = context.getString(if (allSelected) R.string.multi_select_none else R.string.multi_select_all)
        multiSelectAllBtn.setTextColor(accent)
        KitCompat.setBackgroundCompat(
            multiSelectAllBtn,
            KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 14f)
        )

        val hasSelection = count > 0
        val btnSpecs = listOf(
            Triple(multiFolderBtn, KitIcon.PLUS, accent),
            Triple(multiRemoveBtn, KitIcon.EYE_OFF, 0xFFF3E8FF.toInt()),
            Triple(multiUninstallBtn, KitIcon.TRASH, 0xFFEF5350.toInt())
        )
        for ((btn, icon, tint) in btnSpecs) {
            btn.alpha = if (hasSelection) 1f else 0.38f
            btn.isEnabled = hasSelection
            KitCompat.setBackgroundCompat(
                btn,
                KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 14f)
            )
            val iv = btn.getChildAt(0) as? ImageView
            val tv = btn.getChildAt(1) as? TextView
            iv?.setImageDrawable(VectorIconDrawable(icon, tint))
            tv?.setTextColor(tint)
        }
    }

    private fun toggleSelection(key: String) {
        if (!selectedKeys.add(key)) {
            selectedKeys.remove(key)
        }
        updateMultiSelectBars()
        rebuildHomeGrids()
    }

    private fun populateGrid(
        container: LinearLayout,
        itemKeys: List<String>,
        cols: Int,
        showLabels: Boolean,
        iconPx: Int,
        labelSp: Float
    ) {
        container.removeAllViews()
        if (itemKeys.isEmpty()) return

        val rowGap = if (isLandscapeMode == true) 10 else 6
        val rowCount = (itemKeys.size + cols - 1) / cols
        for (r in 0 until rowCount) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = KitCompat.dp(context, rowGap)
                }
            }
            for (c in 0 until cols) {
                val idx = r * cols + c
                val cellParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                if (idx < itemKeys.size) {
                    val key = itemKeys[idx]
                    val cell = if (FolderData.isFolderKey(key)) {
                        val folder = currentFoldersById[FolderData.extractId(key)]
                        if (folder != null) createHomeFolderCell(folder, showLabels, iconPx, labelSp) else View(context)
                    } else {
                        val entry = resolveApp(key)
                        if (entry != null) createHomeAppCell(entry, key, showLabels, iconPx, labelSp) else View(context)
                    }
                    cell.layoutParams = cellParams
                    row.addView(cell)
                } else {
                    val spacer = createEmptySlotDropTarget()
                    spacer.layoutParams = cellParams
                    row.addView(spacer)
                }
            }
            container.addView(row)
        }
    }

    private fun recordDragMove(view: View, event: DragEvent) {
        if (dragMovedFar || activeDragKey == null) return
        view.getLocationOnScreen(tmpScreenLoc)
        val sx = tmpScreenLoc[0] + event.x
        val sy = tmpScreenLoc[1] + event.y
        if (hypot(sx - dragStartScreenX, sy - dragStartScreenY) > dragSlopPx) {
            dragMovedFar = true
        }
    }

    private fun createEmptySlotDropTarget(): View {
        val accent = prefs.activeTheme.color
        val highlightBg = KitCompat.createRoundRectDrawable(
            KitCompat.withAlpha(accent, 0x22),
            KitCompat.dpF(context, prefs.tileCornerRadiusDp.toFloat()),
            KitCompat.dp(context, 1),
            KitCompat.withAlpha(accent, 0x77)
        )
        return View(context).apply {
            minimumHeight = KitCompat.dp(context, 64)
            setOnDragListener { v, event ->
                val srcKey = event.localState as? String ?: activeDragKey
                when (event.action) {
                    DragEvent.ACTION_DRAG_STARTED -> true
                    DragEvent.ACTION_DRAG_ENTERED -> {
                        if (srcKey != null) {
                            dragMovedFar = true
                            KitCompat.setBackgroundCompat(v, highlightBg)
                        }
                        true
                    }
                    DragEvent.ACTION_DRAG_LOCATION -> {
                        dragMovedFar = true
                        true
                    }
                    DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> {
                        KitCompat.setBackgroundCompat(v, null)
                        true
                    }
                    DragEvent.ACTION_DROP -> {
                        KitCompat.setBackgroundCompat(v, null)
                        if (srcKey != null) {
                            dragMovedFar = true
                            dragHandledByOther = true
                            onMoveItemToEnd?.invoke(srcKey)
                            true
                        } else {
                            false
                        }
                    }
                    else -> true
                }
            }
        }
    }

    private fun attachDragHandlers(
        cell: View,
        tileFrame: View,
        itemKey: String,
        onTapFallbackLongPress: () -> Unit
    ) {
        var pressHandle: KitSpring.Handle? = null
        cell.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastTouchScreenX = ev.rawX
                    lastTouchScreenY = ev.rawY
                    pressHandle?.cancel()
                    pressHandle = KitSpring.animate(
                        from = tileFrame.scaleX,
                        to = 0.90f,
                        config = com.example.model.SpringStiffness.SNAPPY,
                        onUpdate = { s ->
                            tileFrame.scaleX = s
                            tileFrame.scaleY = s
                        }
                    )
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pressHandle?.cancel()
                    pressHandle = KitSpring.animate(
                        from = tileFrame.scaleX,
                        to = 1f,
                        config = prefs.springStiffness,
                        onUpdate = { s ->
                            tileFrame.scaleX = s
                            tileFrame.scaleY = s
                        }
                    )
                }
            }
            false
        }

        cell.setOnLongClickListener {
            activeDragKey = itemKey
            dragHandledByOther = false
            dragMovedFar = false
            if (lastTouchScreenX != 0f || lastTouchScreenY != 0f) {
                dragStartScreenX = lastTouchScreenX
                dragStartScreenY = lastTouchScreenY
            } else {
                cell.getLocationOnScreen(tmpScreenLoc)
                dragStartScreenX = tmpScreenLoc[0] + cell.width * 0.5f
                dragStartScreenY = tmpScreenLoc[1] + cell.height * 0.5f
            }
            tileFrame.alpha = 0.45f
            dragHintBanner.visibility = View.VISIBLE
            KitCompat.startDragCompat(tileFrame, itemKey)
            true
        }

        cell.setOnDragListener { v, event ->
            val srcKey = event.localState as? String ?: activeDragKey
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> {
                    if (srcKey != null && srcKey != itemKey) {
                        dragMovedFar = true
                        tileFrame.scaleX = 1.12f
                        tileFrame.scaleY = 1.12f
                        tileFrame.alpha = 0.85f
                    }
                    true
                }
                DragEvent.ACTION_DRAG_LOCATION -> {
                    if (srcKey != null && srcKey != itemKey) {
                        dragMovedFar = true
                    } else {
                        recordDragMove(v, event)
                    }
                    true
                }
                DragEvent.ACTION_DRAG_EXITED -> {
                    tileFrame.scaleX = 1f
                    tileFrame.scaleY = 1f
                    tileFrame.alpha = if (activeDragKey == itemKey) 0.45f else 1f
                    true
                }
                DragEvent.ACTION_DROP -> {
                    tileFrame.scaleX = 1f
                    tileFrame.scaleY = 1f
                    tileFrame.alpha = 1f
                    if (srcKey != null && srcKey != itemKey) {
                        dragMovedFar = true
                        dragHandledByOther = true
                        onItemDropped?.invoke(srcKey, itemKey)
                        true
                    } else {
                        false
                    }
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    tileFrame.scaleX = 1f
                    tileFrame.scaleY = 1f
                    tileFrame.alpha = 1f
                    dragHintBanner.visibility = View.GONE
                    if (activeDragKey == itemKey) {
                        val shouldOpenMenu = !dragHandledByOther && !dragMovedFar
                        activeDragKey = null
                        dragHandledByOther = false
                        dragMovedFar = false
                        if (shouldOpenMenu) {
                            post { onTapFallbackLongPress() }
                        }
                    }
                    true
                }
                else -> true
            }
        }
    }

    private fun createHomeFolderCell(
        folder: FolderData,
        showLabel: Boolean,
        iconPx: Int,
        labelSp: Float
    ): View {
        val accent = prefs.activeTheme.color
        val radiusDp = prefs.tileCornerRadiusDp.toFloat()
        val opacity = prefs.tileOpacityPercent
        val tileSize = iconPx + KitCompat.dp(context, 6)
        val innerPad = KitCompat.dp(context, 6)

        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 48)
            isClickable = true
            isFocusable = true
            contentDescription = folder.name
            setPadding(
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 4)
            )
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = radiusDp, highlightColor = 0x30E9D5FF)
            )
            setOnClickListener {
                if (multiSelectMode) return@setOnClickListener
                onFolderClick?.invoke(folder)
            }
            alpha = if (multiSelectMode) 0.42f else 1f
        }

        val tileFrame = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(tileSize, tileSize)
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
        }

        // Crisp 2x2 mini icon preview inside the rounded folder tile
        val previewEntries = folder.appKeys
            .mapNotNull { resolveApp(it) }
            .distinctBy { it.componentKey }
            .take(4)
        val miniGap = KitCompat.dp(context, 2)
        for (r in 0..1) {
            val miniRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            }
            for (c in 0..1) {
                val idx = r * 2 + c
                val miniWrap = FrameLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        setMargins(miniGap, miniGap, miniGap, miniGap)
                    }
                }
                if (idx < previewEntries.size) {
                    val entry = previewEntries[idx]
                    val miniImg = ImageView(context).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        contentDescription = entry.label
                        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                    }
                    loadIconInto(entry, miniImg, tileSize / 2)
                    miniWrap.addView(miniImg)
                }
                miniRow.addView(miniWrap)
            }
            tileFrame.addView(miniRow)
        }
        cell.addView(tileFrame)

        if (showLabel) {
            cell.addView(TextView(context).apply {
                text = folder.name
                setTextColor(0xF2F3E8FF.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp)
                typeface = KitCompat.regularTypeface()
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setShadowLayer(6f, 0f, 1.5f, 0xCC000000.toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = KitCompat.dp(context, 4)
                }
            })
        }

        attachDragHandlers(cell, tileFrame, folder.itemKey) {
            onFolderLongClick?.invoke(folder)
        }
        return cell
    }

    private fun createHomeAppCell(
        entry: AppEntry,
        storedKey: String,
        showLabel: Boolean,
        iconPx: Int,
        labelSp: Float
    ): View {
        val accent = prefs.activeTheme.color
        val radiusDp = prefs.tileCornerRadiusDp.toFloat()
        val opacity = prefs.tileOpacityPercent
        val tileSize = iconPx + KitCompat.dp(context, 6)
        val innerPad = KitCompat.dp(context, 6)
        val isSelected = multiSelectMode && selectedKeys.contains(storedKey)

        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 48)
            isClickable = true
            isFocusable = true
            setPadding(
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 4)
            )
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = radiusDp, highlightColor = 0x30E9D5FF)
            )
            setOnClickListener {
                if (multiSelectMode) {
                    toggleSelection(storedKey)
                } else {
                    onAppClick?.invoke(entry)
                }
            }
        }

        val tileHolder = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(tileSize + KitCompat.dp(context, 6), tileSize + KitCompat.dp(context, 4))
        }
        val tileFrame = FrameLayout(context).apply {
            layoutParams = LayoutParams(tileSize, tileSize, Gravity.CENTER)
            setPadding(innerPad, innerPad, innerPad, innerPad)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundedIconTile(
                    context,
                    accent,
                    cornerRadiusDp = radiusDp,
                    opacityPercent = if (isSelected) (opacity + 22).coerceAtMost(100) else opacity,
                    darkGlass = true,
                    darkSurfaceColor = prefs.activeTheme.bgSurface
                )
            )
        }
        val iconView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = entry.label
            alpha = if (multiSelectMode && !isSelected) 0.78f else 1f
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER)
        }
        loadIconInto(entry, iconView, iconPx)
        tileFrame.addView(iconView)
        tileHolder.addView(tileFrame)

        if (isSelected) {
            tileFrame.addView(View(context).apply {
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                setPadding(0, 0, 0, 0)
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundRectDrawable(
                        Color.TRANSPARENT,
                        KitCompat.dpF(context, radiusDp),
                        KitCompat.dp(context, 2),
                        accent
                    )
                )
            })
        }

        if (multiSelectMode) {
            val badgeSz = KitCompat.dp(context, 22)
            val badge = FrameLayout(context).apply {
                layoutParams = LayoutParams(badgeSz, badgeSz, Gravity.TOP or Gravity.END)
                KitCompat.setBackgroundCompat(
                    this,
                    if (isSelected) {
                        KitCompat.createCircleDrawable(accent, KitCompat.dp(context, 1.5f).coerceAtLeast(1), Color.WHITE)
                    } else {
                        KitCompat.createCircleDrawable(0x99000000.toInt(), KitCompat.dp(context, 1.5f).coerceAtLeast(1), 0xCCFFFFFF.toInt())
                    }
                )
                if (isSelected) {
                    val lum = (0.299 * Color.red(accent) + 0.587 * Color.green(accent) + 0.114 * Color.blue(accent)) / 255.0
                    val checkColor = if (lum > 0.62) 0xFF0E0718.toInt() else Color.WHITE
                    addView(ImageView(context).apply {
                        setImageDrawable(VectorIconDrawable(KitIcon.CHECK, checkColor))
                        val cSz = KitCompat.dp(context, 13)
                        layoutParams = LayoutParams(cSz, cSz, Gravity.CENTER)
                    })
                }
            }
            tileHolder.addView(badge)
        }
        cell.addView(tileHolder)

        if (showLabel) {
            val label = TextView(context).apply {
                text = entry.label
                setTextColor(0xF2F3E8FF.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp)
                typeface = KitCompat.regularTypeface()
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setShadowLayer(6f, 0f, 1.5f, 0xCC000000.toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = KitCompat.dp(context, 4)
                }
            }
            cell.addView(label)
        }

        if (!multiSelectMode) {
            attachDragHandlers(cell, tileFrame, storedKey) {
                onAppLongClick?.invoke(entry, false, -1)
            }
        }
        cell.setOnClickListener {
            if (multiSelectMode) {
                toggleSelection(storedKey)
            } else {
                val cb = onAppClickFromView
                if (cb != null) cb(entry, tileFrame) else onAppClick?.invoke(entry)
            }
        }
        return cell
    }

    private fun rebuildDock() {
        val slots = prefs.getDockSlots()
        val accent = prefs.activeTheme.color
        val radiusDp = prefs.tileCornerRadiusDp.coerceAtMost(24).toFloat()
        val opacity = prefs.tileOpacityPercent
        val tileSz = KitCompat.dp(context, prefs.iconSizePreset.iconDp.coerceAtMost(46) + 2)
        val innerPad = KitCompat.dp(context, 5)
        val isGlass = prefs.launcherStyle == LauncherStyle.N1X_GLASS

        for (i in 0 until LauncherPrefs.DOCK_APP_SLOTS) {
            val container = dockSlotContainers[i] ?: continue
            container.removeAllViews()
            val key = slots[i] ?: continue
            val entry = resolveApp(key) ?: continue

            val slotBtn = FrameLayout(context).apply {
                isClickable = true
                isFocusable = true
                contentDescription = entry.label
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = radiusDp, highlightColor = 0x38E9D5FF)
                )
            }
            val tile = FrameLayout(context).apply {
                layoutParams = LayoutParams(tileSz, tileSz, Gravity.CENTER)
                setPadding(innerPad, innerPad, innerPad, innerPad)
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundedIconTile(
                        context,
                        accent,
                        cornerRadiusDp = radiusDp,
                        opacityPercent = opacity,
                        darkGlass = isGlass || prefs.launcherStyle == LauncherStyle.PIXEL_DARK,
                        darkSurfaceColor = prefs.activeTheme.bgSurface
                    )
                )
            }
            val iconView = ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = entry.label
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER)
            }
            loadIconInto(entry, iconView, tileSz)
            tile.addView(iconView)
            slotBtn.addView(tile)
            slotBtn.setOnClickListener {
                val cb = onAppClickFromView
                if (cb != null) cb(entry, tile) else onAppClick?.invoke(entry)
            }
            slotBtn.setOnLongClickListener {
                onAppLongClick?.invoke(entry, true, i)
                true
            }
            KitSpring.attachPressSpring(slotBtn, 0.88f) { prefs.springStiffness }
            container.addView(slotBtn)
        }
    }

    private fun loadIconInto(entry: AppEntry, imageView: ImageView, targetPx: Int) {
        KitIconPack.bindAppIcon(
            entry = entry,
            imageView = imageView,
            targetPx = targetPx,
            iconStyle = prefs.iconStyle,
            accentColor = prefs.activeTheme.color,
            repo = repo
        )
    }

    fun releaseBitmaps() {
        purpleWallpaper?.release()
        purpleWallpaper = null
        builtinWallpaper = null
        customWallpaperDrawable = null
    }
}
