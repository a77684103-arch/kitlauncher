package com.example.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.R
import com.example.data.AppRepository
import com.example.data.LauncherPrefs
import com.example.model.AppEntry
import com.example.model.DrawerTheme
import com.example.model.IconStyle

/**
 * Clean KitKat-styled long-press action sheet for any app on Home, Dock, Drawer, or Folder.
 */
object AppOptionsDialog {

    data class Actions(
        val onOpen: () -> Unit,
        val onToggleHomePin: () -> Unit,
        val onToggleFavorite: () -> Unit,
        val onPinToDock: (Int) -> Unit,
        val onAddToFolder: (() -> Unit)? = null,
        val onRemoveFromFolder: (() -> Unit)? = null,
        val onMoveLeft: (() -> Unit)? = null,
        val onMoveRight: (() -> Unit)? = null,
        val onToggleHidden: () -> Unit,
        val onAppInfo: () -> Unit,
        val onUninstall: () -> Unit,
        val onOpenOriginalSystem: (() -> Unit)? = null,
        val onMultiSelect: (() -> Unit)? = null
    )

    fun show(
        context: Context,
        entry: AppEntry,
        prefs: LauncherPrefs,
        repo: AppRepository,
        isFromDock: Boolean,
        dockSlotIndex: Int,
        actions: Actions,
        isPinnedHomeOverride: Boolean? = null
    ) {
        val theme = prefs.drawerTheme
        val preset = prefs.activeTheme
        val isDark = theme != DrawerTheme.LIGHT
        val cardBg = when (theme) {
            DrawerTheme.AMOLED -> 0xFF000000.toInt()
            DrawerTheme.DARK -> preset.bgSurface
            DrawerTheme.LIGHT -> Color.WHITE
        }
        val fgColor = if (isDark) 0xFFF3E8FF.toInt() else 0xFF1A102B.toInt()
        val mutedColor = if (isDark) 0xAAE2E8F0.toInt() else 0xFF6B5A82.toInt()
        val dividerColor = if (isDark) KitCompat.withAlpha(preset.color, 0x33) else 0x16000000
        val rippleColor = if (isDark) KitCompat.withAlpha(preset.color, 0x2A) else 0x18000000

        val isPinnedHome = isPinnedHomeOverride ?: prefs.getHomePins().contains(entry.componentKey)
        val isFavorite = prefs.getFavorites().contains(entry.componentKey)
        val isHidden = prefs.getHiddenApps().contains(entry.componentKey)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(
                    cardBg,
                    KitCompat.dpF(context, 24f),
                    KitCompat.dp(context, 1),
                    KitCompat.withAlpha(preset.color, if (prefs.launcherStyle.isGlass) 0x88 else 0x33)
                )
            )
            setPadding(0, KitCompat.dp(context, 16), 0, KitCompat.dp(context, 10))
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(KitCompat.dp(context, 20), 0, KitCompat.dp(context, 20), KitCompat.dp(context, 14))
        }
        val iconSz = KitCompat.dp(context, 42)
        val iconImg = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(iconSz, iconSz).apply {
                rightMargin = KitCompat.dp(context, 14)
            }
            contentDescription = entry.label
            KitIconPack.bindAppIcon(
                entry = entry,
                imageView = this,
                targetPx = iconSz,
                iconStyle = prefs.iconStyle,
                accentColor = preset.color,
                repo = repo
            )
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(context).apply {
            text = entry.label
            setTextColor(fgColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = KitCompat.boldTypeface()
            maxLines = 1
        })
        textCol.addView(TextView(context).apply {
            text = entry.packageName
            setTextColor(mutedColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
        })
        header.addView(iconImg)
        header.addView(textCol)
        root.addView(header)

        root.addView(View(context).apply {
            setBackgroundColor(dividerColor)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, KitCompat.dp(context, 1))
        })

        val scroll = ScrollView(context)
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, KitCompat.dp(context, 4), 0, 0)
        }
        scroll.addView(list)
        root.addView(scroll)

        val dialog = AlertDialog.Builder(context)
            .setView(root)
            .create()

        fun addRow(icon: KitIcon, text: String, tint: Int = fgColor, onClick: () -> Unit) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = KitCompat.dp(context, 50)
                setPadding(KitCompat.dp(context, 20), 0, KitCompat.dp(context, 20), 0)
                isClickable = true
                isFocusable = true
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 0f, highlightColor = rippleColor)
                )
                setOnClickListener {
                    dialog.dismiss()
                    onClick()
                }
            }
            row.addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(icon, tint))
                val sz = KitCompat.dp(context, 22)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                    rightMargin = KitCompat.dp(context, 16)
                }
            })
            row.addView(TextView(context).apply {
                this.text = text
                setTextColor(tint)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = KitCompat.regularTypeface()
            })
            list.addView(row)
        }

        addRow(KitIcon.CHECK, context.getString(R.string.action_open)) { actions.onOpen() }

        actions.onOpenOriginalSystem?.let { openSysCb ->
            addRow(KitIcon.INFO, context.getString(R.string.action_open_system_app), tint = mutedColor) {
                openSysCb()
            }
        }

        actions.onRemoveFromFolder?.let { removeCb ->
            addRow(KitIcon.CLOSE, context.getString(R.string.folder_remove_app), tint = prefs.activeTheme.color) {
                removeCb()
            }
        }

        actions.onMoveLeft?.let { moveLeftCb ->
            addRow(KitIcon.BACK, context.getString(R.string.action_move_left)) { moveLeftCb() }
        }
        actions.onMoveRight?.let { moveRightCb ->
            addRow(KitIcon.SORT, context.getString(R.string.action_move_right)) { moveRightCb() }
        }

        actions.onAddToFolder?.let { addFolderCb ->
            addRow(KitIcon.PLUS, context.getString(R.string.action_add_to_folder), tint = prefs.activeTheme.color) {
                addFolderCb()
            }
        }

        actions.onMultiSelect?.let { multiCb ->
            addRow(KitIcon.CHECK, context.getString(R.string.action_multi_select), tint = prefs.activeTheme.color) {
                multiCb()
            }
        }

        if (actions.onRemoveFromFolder == null) {
            addRow(
                KitIcon.HOME,
                context.getString(if (isPinnedHome) R.string.action_unpin_home else R.string.action_pin_home)
            ) { actions.onToggleHomePin() }
        }

        addRow(
            if (isFavorite) KitIcon.STAR else KitIcon.STAR_OUTLINE,
            context.getString(if (isFavorite) R.string.action_remove_fav else R.string.action_add_fav),
            tint = if (isFavorite) 0xFFFFCA28.toInt() else fgColor
        ) { actions.onToggleFavorite() }

        addRow(KitIcon.PIN, context.getString(R.string.action_pin_dock)) {
            showDockSlotPicker(context, isDark, isFromDock, dockSlotIndex, actions.onPinToDock)
        }

        addRow(
            if (isHidden) KitIcon.EYE_ON else KitIcon.EYE_OFF,
            context.getString(if (isHidden) R.string.action_unhide else R.string.action_hide)
        ) { actions.onToggleHidden() }

        if (!entry.isBuiltinMiniApp) {
            addRow(KitIcon.INFO, context.getString(R.string.action_app_info)) { actions.onAppInfo() }

            if (!entry.isSystemApp) {
                addRow(
                    KitIcon.TRASH,
                    context.getString(R.string.action_uninstall),
                    tint = 0xFFEF5350.toInt()
                ) { actions.onUninstall() }
            }
        }

        dialog.window?.setBackgroundDrawable(KitCompat.createRoundRectDrawable(Color.TRANSPARENT, 0f))
        dialog.window?.setDimAmount(0.42f)
        dialog.show()
        KitSpring.springEnterCard(root, prefs.springStiffness, fromScale = 0.84f)
    }

    private fun showDockSlotPicker(
        context: Context,
        isDark: Boolean,
        isFromDock: Boolean,
        currentSlot: Int,
        onPicked: (Int) -> Unit
    ) {
        val labels = Array(LauncherPrefs.DOCK_APP_SLOTS) { i ->
            val base = context.getString(R.string.dock_slot_fmt, i + 1)
            if (isFromDock && i == currentSlot) "$base •" else base
        }
        val themeRes = if (isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        AlertDialog.Builder(context, themeRes)
            .setTitle(R.string.pick_dock_slot)
            .setItems(labels) { _, which -> onPicked(which) }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }
}
