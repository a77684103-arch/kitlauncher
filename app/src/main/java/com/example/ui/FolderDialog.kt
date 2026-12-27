package com.example.ui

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
import com.example.data.AppRepository
import com.example.data.LauncherPrefs
import com.example.model.AppEntry
import com.example.model.DrawerTheme
import com.example.model.FolderData
import com.example.model.IconStyle

/**
 * Clean dark/light purple glass Folder popup dialog.
 * Allows launching apps inside, renaming, adding apps, removing apps, or dissolving the folder.
 */
object FolderDialog {

    data class Callbacks(
        val onLaunchApp: (AppEntry) -> Unit,
        val onRename: (String) -> Unit,
        val onAddApp: (AppEntry) -> Unit,
        val onRemoveApp: (AppEntry) -> Unit,
        val onDissolve: () -> Unit,
        val onAppLongPress: (AppEntry) -> Unit
    )

    fun show(
        context: Context,
        folder: FolderData,
        allApps: List<AppEntry>,
        prefs: LauncherPrefs,
        repo: AppRepository,
        callbacks: Callbacks,
        keyAliases: Map<String, String> = emptyMap()
    ) {
        val theme = prefs.drawerTheme
        val preset = prefs.activeTheme
        val isDark = theme != DrawerTheme.LIGHT
        val accent = preset.color
        val cardBg = when (theme) {
            DrawerTheme.AMOLED -> 0xF8000000.toInt()
            DrawerTheme.DARK -> KitCompat.withAlpha(preset.bgSurface, 0xF5)
            DrawerTheme.LIGHT -> 0xF8F6F2FC.toInt()
        }
        val fgColor = if (isDark) 0xFFF3E8FF.toInt() else 0xFF1A102B.toInt()
        val mutedColor = if (isDark) 0xB3E2E8F0.toInt() else 0xFF6B5A82.toInt()
        val rippleColor = if (isDark) KitCompat.withAlpha(accent, 0x33) else 0x22000000

        val appsByKey = allApps.associateBy { it.componentKey }
        val folderApps = folder.appKeys
            .mapNotNull { appsByKey[keyAliases[it] ?: it] }
            .distinctBy { it.componentKey }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(
                    cardBg,
                    KitCompat.dpF(context, 28f),
                    KitCompat.dp(context, 1.2f).coerceAtLeast(1),
                    KitCompat.withAlpha(accent, if (prefs.launcherStyle.isGlass) 0x99 else 0x44)
                )
            )
            setPadding(
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 16)
            )
        }

        // Header: editable title + add app + dissolve folder
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(KitCompat.dp(context, 8), 0, 0, KitCompat.dp(context, 8))
        }
        val titleView = TextView(context).apply {
            text = folder.name
            setTextColor(fgColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = KitCompat.boldTypeface()
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            isClickable = true
            isFocusable = true
            minimumHeight = KitCompat.dp(context, 48)
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val dialogHolder = arrayOfNulls<AlertDialog>(1)

        titleView.setOnClickListener {
            showRenameDialog(context, folder.name, isDark) { newName ->
                dialogHolder[0]?.dismiss()
                callbacks.onRename(newName)
            }
        }

        fun iconBtn(icon: KitIcon, tint: Int, descRes: Int, onClick: () -> Unit): FrameLayout {
            return FrameLayout(context).apply {
                isClickable = true
                isFocusable = true
                contentDescription = context.getString(descRes)
                val sz = KitCompat.dp(context, 48)
                layoutParams = LinearLayout.LayoutParams(sz, sz)
                addView(ImageView(context).apply {
                    setImageDrawable(VectorIconDrawable(icon, tint))
                    val iSz = KitCompat.dp(context, 20)
                    layoutParams = FrameLayout.LayoutParams(iSz, iSz, Gravity.CENTER)
                })
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 24f, highlightColor = rippleColor)
                )
                setOnClickListener { onClick() }
            }
        }

        header.addView(titleView)
        header.addView(iconBtn(KitIcon.PLUS, accent, R.string.folder_add_app) {
            showAddAppPicker(context, allApps, folder.appKeys.toSet(), isDark) { picked ->
                dialogHolder[0]?.dismiss()
                callbacks.onAddApp(picked)
            }
        })
        header.addView(iconBtn(KitIcon.TRASH, 0xFFEF5350.toInt(), R.string.folder_dissolve) {
            dialogHolder[0]?.dismiss()
            callbacks.onDissolve()
        })
        root.addView(header)

        // Subtle divider
        root.addView(View(context).apply {
            setBackgroundColor(KitCompat.withAlpha(accent, 0x33))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, KitCompat.dp(context, 1)).apply {
                bottomMargin = KitCompat.dp(context, 12)
            }
        })

        // Scrollable 4-column grid of rounded-square app icons
        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            isVerticalScrollBarEnabled = false
        }
        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        if (folderApps.isEmpty()) {
            grid.addView(TextView(context).apply {
                text = context.getString(R.string.folder_empty)
                setTextColor(mutedColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
                setPadding(0, KitCompat.dp(context, 24), 0, KitCompat.dp(context, 24))
            })
        } else {
            val cols = 4
            val rows = (folderApps.size + cols - 1) / cols
            val iconPx = KitCompat.dp(context, prefs.iconSizePreset.iconDp.coerceAtMost(50))
            val tileSz = iconPx + KitCompat.dp(context, 6)
            val innerPad = KitCompat.dp(context, 6)
            val radiusDp = prefs.tileCornerRadiusDp.toFloat()
            val opacity = prefs.tileOpacityPercent
            val iconStyle = prefs.iconStyle

            for (r in 0 until rows) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = KitCompat.dp(context, 10)
                    }
                }
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    if (idx < folderApps.size) {
                        val entry = folderApps[idx]
                        val cell = LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER_HORIZONTAL
                            minimumWidth = KitCompat.dp(context, 48)
                            minimumHeight = KitCompat.dp(context, 48)
                            isClickable = true
                            isFocusable = true
                            setPadding(KitCompat.dp(context, 2), KitCompat.dp(context, 6), KitCompat.dp(context, 2), KitCompat.dp(context, 4))
                            KitCompat.setBackgroundCompat(
                                this,
                                KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = radiusDp, highlightColor = rippleColor)
                            )
                            setOnClickListener {
                                dialogHolder[0]?.dismiss()
                                callbacks.onLaunchApp(entry)
                            }
                            setOnLongClickListener {
                                dialogHolder[0]?.dismiss()
                                callbacks.onAppLongPress(entry)
                                true
                            }
                            layoutParams = lp
                        }
                        val tile = FrameLayout(context).apply {
                            layoutParams = LinearLayout.LayoutParams(tileSz, tileSz)
                            setPadding(innerPad, innerPad, innerPad, innerPad)
                            KitCompat.setBackgroundCompat(
                                this,
                                KitCompat.createRoundedIconTile(
                                    context,
                                    accent,
                                    radiusDp,
                                    opacity,
                                    darkGlass = isDark,
                                    darkSurfaceColor = preset.bgSurface
                                )
                            )
                        }
                        val img = ImageView(context).apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            contentDescription = entry.label
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                Gravity.CENTER
                            )
                        }
                        KitIconPack.bindAppIcon(
                            entry = entry,
                            imageView = img,
                            targetPx = iconPx,
                            iconStyle = iconStyle,
                            accentColor = accent,
                            repo = repo
                        )
                        tile.addView(img)
                        cell.addView(tile)
                        cell.addView(TextView(context).apply {
                            text = entry.label
                            setTextColor(fgColor)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                            gravity = Gravity.CENTER
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                topMargin = KitCompat.dp(context, 4)
                            }
                        })
                        row.addView(cell)
                        KitSpring.attachPressSpring(cell, 0.90f) { prefs.springStiffness }
                        cell.scaleX = 0.65f
                        cell.scaleY = 0.65f
                        cell.alpha = 0f
                        cell.postDelayed({
                            KitSpring.springEnterCard(cell, prefs.springStiffness, fromScale = 0.65f)
                        }, (idx.coerceAtMost(8) * 24L))
                    } else {
                        row.addView(View(context).apply { layoutParams = lp })
                    }
                }
                grid.addView(row)
            }
        }

        scroll.addView(grid)
        root.addView(scroll)

        val dialog = AlertDialog.Builder(context)
            .setView(root)
            .create()
        dialog.window?.setBackgroundDrawable(KitCompat.createRoundRectDrawable(Color.TRANSPARENT, 0f))
        dialog.window?.setDimAmount(0.45f)
        dialogHolder[0] = dialog
        dialog.show()
        KitSpring.springEnterCard(root, prefs.springStiffness, fromScale = 0.80f)
    }

    fun showRenameDialog(
        context: Context,
        currentName: String,
        isDark: Boolean,
        onConfirm: (String) -> Unit
    ) {
        val input = EditText(context).apply {
            setText(currentName)
            setSelection(currentName.length)
            isSingleLine = true
            setPadding(KitCompat.dp(context, 16), KitCompat.dp(context, 12), KitCompat.dp(context, 16), KitCompat.dp(context, 12))
        }
        val themeRes = if (isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        AlertDialog.Builder(context, themeRes)
            .setTitle(R.string.folder_rename)
            .setView(input)
            .setPositiveButton(R.string.option_ok) { _, _ ->
                onConfirm(input.text?.toString()?.trim().orEmpty().ifEmpty {
                    context.getString(R.string.folder_default_name)
                })
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun showAddAppPicker(
        context: Context,
        allApps: List<AppEntry>,
        excludeKeys: Set<String>,
        isDark: Boolean,
        onPicked: (AppEntry) -> Unit
    ) {
        val candidates = allApps.filter { it.componentKey !in excludeKeys }
        if (candidates.isEmpty()) return
        val labels = candidates.map { it.label }.toTypedArray()
        val themeRes = if (isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        AlertDialog.Builder(context, themeRes)
            .setTitle(R.string.folder_add_app)
            .setItems(labels) { _, which -> onPicked(candidates[which]) }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }
}
