package com.example.ui.mini

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.R
import com.example.data.LauncherPrefs
import com.example.ui.KitCompat
import com.example.ui.KitIcon
import com.example.ui.SystemInsets
import com.example.ui.VectorIconDrawable
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Redesigned Notes mini-app (API 19 KitKat through API 37).
 * Features search, color-coded note grid (responsive 1–3 columns for tablet),
 * clean centered paper-sheet editor with header Save/Delete, color picker dots,
 * and live character counter. Stored locally in SharedPreferences JSON.
 */
class MiniNotesView(
    context: Context,
    private val prefs: LauncherPrefs,
    private val onClose: () -> Unit
) : LinearLayout(context), MiniAppScreen {

    private data class NoteItem(
        val id: String,
        var title: String,
        var body: String,
        var updatedAt: Long,
        var colorIndex: Int = 0
    )

    private val c = MiniApps.colors(prefs)
    private val noteColors = intArrayOf(
        c.accent,
        0xFF38BDF8.toInt(), // Sky
        0xFF34D399.toInt(), // Emerald
        0xFFFBBF24.toInt(), // Amber
        0xFFFB7185.toInt(), // Rose
        0xFF94A3B8.toInt()  // Slate
    )

    private val notes = mutableListOf<NoteItem>()
    private val host = FrameLayout(context)
    private var editingNote: NoteItem? = null
    private var editingColorIndex: Int = 0
    private var titleInput: EditText? = null
    private var bodyInput: EditText? = null
    private var searchQuery: String = ""
    private var isEditorOpen = false
    private var listColumns = 1
    private var rebuildPending = false

    init {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        isFocusable = true
        setBackgroundColor(c.bg)
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        loadNotes()
        host.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        addView(host)
        showList()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availW = MeasureSpec.getSize(widthMeasureSpec)
        val newCols = when {
            availW >= KitCompat.dp(context, 860) -> 3
            availW >= KitCompat.dp(context, 540) -> 2
            else -> 1
        }
        if (newCols != listColumns) {
            listColumns = newCols
            if (!isEditorOpen && !rebuildPending) {
                rebuildPending = true
                post {
                    rebuildPending = false
                    if (!isEditorOpen) showList()
                }
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun applyInsets(insets: SystemInsets) {
        setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    override fun onBack(): Boolean {
        return if (isEditorOpen) {
            saveCurrentEditor(showToast = false)
            hideKeyboard()
            showList()
            true
        } else {
            false
        }
    }

    private fun loadNotes() {
        notes.clear()
        try {
            val arr = JSONArray(prefs.getNotesJson())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                notes.add(
                    NoteItem(
                        id = o.optString("id", UUID.randomUUID().toString().take(8)),
                        title = o.optString("title", ""),
                        body = o.optString("body", ""),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                        colorIndex = o.optInt("color", 0).coerceIn(0, noteColors.lastIndex)
                    )
                )
            }
            notes.sortByDescending { it.updatedAt }
        } catch (_: Exception) {
        }
    }

    private fun persistNotes() {
        val arr = JSONArray()
        for (n in notes) {
            arr.put(JSONObject().apply {
                put("id", n.id)
                put("title", n.title)
                put("body", n.body)
                put("updatedAt", n.updatedAt)
                put("color", n.colorIndex)
            })
        }
        prefs.saveNotesJson(arr.toString())
    }

    private fun showList() {
        isEditorOpen = false
        editingNote = null
        titleInput = null
        bodyInput = null
        host.removeAllViews()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(
            MiniApps.createHeader(
                context,
                context.getString(R.string.mini_notes_title),
                c,
                onBack = onClose,
                trailingAction = KitIcon.PLUS to { openEditor(null) }
            )
        )

        // Search bar + count pill
        val topControls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 10)
            )
        }
        val searchBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(KitCompat.dp(context, 12), 0, KitCompat.dp(context, 10), 0)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(c.surface, KitCompat.dpF(context, 14f), KitCompat.dp(context, 1), c.divider)
            )
            layoutParams = LayoutParams(0, KitCompat.dp(context, 48), 1f).apply {
                rightMargin = KitCompat.dp(context, 10)
            }
        }
        searchBox.addView(ImageView(context).apply {
            setImageDrawable(VectorIconDrawable(KitIcon.SEARCH, c.muted))
            val sz = KitCompat.dp(context, 18)
            layoutParams = LayoutParams(sz, sz).apply {
                rightMargin = KitCompat.dp(context, 8)
            }
        })
        val gridContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 2),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 28)
            )
        }
        val searchInput = EditText(context).apply {
            hint = context.getString(R.string.mini_notes_search_hint)
            setText(searchQuery)
            setSelection(searchQuery.length)
            setTextColor(c.fg)
            setHintTextColor(KitCompat.withAlpha(c.muted, 0xAA))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            isSingleLine = true
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    searchQuery = s?.toString().orEmpty()
                    renderNotesGrid(gridContainer)
                }
            })
        }
        searchBox.addView(searchInput)
        topControls.addView(searchBox)

        topControls.addView(TextView(context).apply {
            text = context.getString(R.string.mini_notes_count_fmt, notes.size)
            setTextColor(c.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            setPadding(KitCompat.dp(context, 12), KitCompat.dp(context, 8), KitCompat.dp(context, 12), KitCompat.dp(context, 8))
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(c.surface, KitCompat.dpF(context, 12f), KitCompat.dp(context, 1), c.divider)
            )
        })
        root.addView(topControls)

        val scroll = ScrollView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            isVerticalScrollBarEnabled = false
        }
        scroll.addView(gridContainer)
        root.addView(scroll)
        host.addView(root)

        renderNotesGrid(gridContainer)
    }

    private fun renderNotesGrid(container: LinearLayout) {
        container.removeAllViews()
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        val filtered = notes.filter {
            q.isEmpty() ||
                it.title.lowercase(Locale.getDefault()).contains(q) ||
                it.body.lowercase(Locale.getDefault()).contains(q)
        }

        if (filtered.isEmpty()) {
            val emptyBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(KitCompat.dp(context, 24), KitCompat.dp(context, 72), KitCompat.dp(context, 24), KitCompat.dp(context, 32))
            }
            emptyBox.addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.PIN, KitCompat.withAlpha(c.accent, 0xBB)))
                val sz = KitCompat.dp(context, 42)
                layoutParams = LayoutParams(sz, sz).apply {
                    bottomMargin = KitCompat.dp(context, 12)
                }
            })
            emptyBox.addView(TextView(context).apply {
                text = context.getString(R.string.mini_notes_empty)
                setTextColor(c.fg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = KitCompat.boldTypeface()
                gravity = Gravity.CENTER
            })
            emptyBox.addView(TextView(context).apply {
                text = context.getString(R.string.mini_notes_empty_hint)
                setTextColor(c.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = KitCompat.dp(context, 6)
                }
            })
            container.addView(emptyBox)
            return
        }

        val cols = listColumns.coerceAtLeast(1)
        val rows = (filtered.size + cols - 1) / cols
        for (r in 0 until rows) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = KitCompat.dp(context, 10)
                }
            }
            for (col in 0 until cols) {
                val idx = r * cols + col
                val lp = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                    if (col > 0) leftMargin = KitCompat.dp(context, 10)
                }
                if (idx >= filtered.size) {
                    row.addView(View(context).apply { layoutParams = lp })
                    continue
                }
                val note = filtered[idx]
                row.addView(buildNoteCard(note), lp)
            }
            container.addView(row)
        }
    }

    private fun buildNoteCard(note: NoteItem): View {
        val stripeColor = noteColors[note.colorIndex.coerceIn(0, noteColors.lastIndex)]
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            minimumHeight = KitCompat.dp(context, 112)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(
                    context,
                    KitCompat.createRoundRectDrawable(
                        c.surface,
                        KitCompat.dpF(context, 16f),
                        KitCompat.dp(context, 1),
                        KitCompat.withAlpha(stripeColor, 0x66)
                    ),
                    cornerRadiusDp = 16f
                )
            )
            setOnClickListener { openEditor(note) }
            setOnLongClickListener {
                confirmDeleteNote(note)
                true
            }
        }
        // Colored top accent bar
        card.addView(View(context).apply {
            setBackgroundColor(stripeColor)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 5)).apply {
                leftMargin = KitCompat.dp(context, 14)
                rightMargin = KitCompat.dp(context, 14)
                topMargin = KitCompat.dp(context, 10)
                bottomMargin = KitCompat.dp(context, 8)
            }
        })
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(KitCompat.dp(context, 14), 0, KitCompat.dp(context, 14), KitCompat.dp(context, 12))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val titleText = note.title.ifBlank { context.getString(R.string.mini_notes_untitled) }
        inner.addView(TextView(context).apply {
            text = titleText
            setTextColor(c.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = KitCompat.boldTypeface()
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (note.body.isNotBlank()) {
            inner.addView(TextView(context).apply {
                text = note.body
                setTextColor(c.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    topMargin = KitCompat.dp(context, 4)
                }
            })
        } else {
            inner.addView(View(context).apply {
                layoutParams = LayoutParams(1, 0, 1f)
            })
        }
        inner.addView(TextView(context).apply {
            text = KitCompat.formatBackupTimestamp(note.updatedAt)
            setTextColor(stripeColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = KitCompat.boldTypeface()
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = KitCompat.dp(context, 8)
            }
        })
        card.addView(inner)
        return card
    }

    private fun openEditor(existing: NoteItem?) {
        isEditorOpen = true
        editingNote = existing
        editingColorIndex = existing?.colorIndex ?: 0
        host.removeAllViews()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Clean header with Back, Title, optional Trash, and compact Save pill
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(KitCompat.dp(context, 4), KitCompat.dp(context, 8), KitCompat.dp(context, 12), KitCompat.dp(context, 6))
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
            setOnClickListener {
                saveCurrentEditor(showToast = false)
                hideKeyboard()
                showList()
            }
        })
        header.addView(TextView(context).apply {
            text = if (existing == null) context.getString(R.string.mini_notes_new) else context.getString(R.string.mini_notes_title)
            setTextColor(c.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = KitCompat.thinTypeface()
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = KitCompat.dp(context, 4)
            }
        })
        if (existing != null) {
            header.addView(FrameLayout(context).apply {
                isClickable = true
                isFocusable = true
                contentDescription = context.getString(R.string.mini_notes_delete)
                val sz = KitCompat.dp(context, 48)
                layoutParams = LayoutParams(sz, sz).apply {
                    rightMargin = KitCompat.dp(context, 4)
                }
                addView(ImageView(context).apply {
                    setImageDrawable(VectorIconDrawable(KitIcon.TRASH, 0xFFEF5350.toInt()))
                    val iSz = KitCompat.dp(context, 20)
                    layoutParams = FrameLayout.LayoutParams(iSz, iSz, Gravity.CENTER)
                })
                KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 24f))
                setOnClickListener { confirmDeleteNote(existing) }
            })
        }
        val savePill = TextView(context).apply {
            text = context.getString(R.string.mini_notes_save)
            setTextColor(c.accentText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 48)
            setPadding(KitCompat.dp(context, 16), 0, KitCompat.dp(context, 16), 0)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(
                    context,
                    KitCompat.createRoundRectDrawable(c.accent, KitCompat.dpF(context, 14f)),
                    cornerRadiusDp = 14f
                )
            )
            setOnClickListener {
                saveCurrentEditor(showToast = true)
                hideKeyboard()
                showList()
            }
        }
        header.addView(savePill)
        root.addView(header)

        // Centered comfortable paper sheet (doesn't stretch awkwardly on wide tablets)
        val sheetWrap = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            setPadding(KitCompat.dp(context, 14), KitCompat.dp(context, 4), KitCompat.dp(context, 14), KitCompat.dp(context, 16))
        }
        val editorCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                KitCompat.dp(context, 20),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 20),
                KitCompat.dp(context, 14)
            )
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER_HORIZONTAL
            )
        }

        fun updateSheetStroke() {
            val activeColor = noteColors[editingColorIndex.coerceIn(0, noteColors.lastIndex)]
            KitCompat.setBackgroundCompat(
                editorCard,
                KitCompat.createRoundRectDrawable(
                    c.surface,
                    KitCompat.dpF(context, 18f),
                    KitCompat.dp(context, 1.5f).coerceAtLeast(1),
                    KitCompat.withAlpha(activeColor, 0x88)
                )
            )
        }
        updateSheetStroke()

        // Color picker row + live character counter
        val metaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(context, 8)
            }
        }
        val dotsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val charCountView = TextView(context).apply {
            setTextColor(c.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            text = context.getString(R.string.mini_notes_chars_fmt, existing?.body?.length ?: 0)
        }
        fun renderDots() {
            dotsRow.removeAllViews()
            noteColors.forEachIndexed { idx, col ->
                val selected = idx == editingColorIndex
                val wrap = FrameLayout(context).apply {
                    isClickable = true
                    isFocusable = true
                    contentDescription = context.getString(R.string.mini_notes_color)
                    val touchSz = KitCompat.dp(context, 48)
                    layoutParams = LayoutParams(touchSz, touchSz)
                    val dot = View(context).apply {
                        val sz = KitCompat.dp(context, if (selected) 26 else 20)
                        layoutParams = FrameLayout.LayoutParams(sz, sz, Gravity.CENTER)
                        KitCompat.setBackgroundCompat(
                            this,
                            KitCompat.createCircleDrawable(
                                col,
                                if (selected) KitCompat.dp(context, 3) else 0,
                                if (selected) Color.WHITE else 0
                            )
                        )
                    }
                    addView(dot)
                    setOnClickListener {
                        editingColorIndex = idx
                        renderDots()
                        updateSheetStroke()
                    }
                }
                dotsRow.addView(wrap)
            }
        }
        renderDots()
        metaRow.addView(dotsRow)
        metaRow.addView(charCountView)
        editorCard.addView(metaRow)

        val tIn = EditText(context).apply {
            hint = context.getString(R.string.mini_notes_title_hint)
            setText(existing?.title.orEmpty())
            setTextColor(c.fg)
            setHintTextColor(KitCompat.withAlpha(c.muted, 0xAA))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            typeface = KitCompat.boldTypeface()
            isSingleLine = true
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, KitCompat.dp(context, 4), 0, KitCompat.dp(context, 10))
        }
        val bIn = EditText(context).apply {
            hint = context.getString(R.string.mini_notes_body_hint)
            setText(existing?.body.orEmpty())
            setTextColor(c.fg)
            setHintTextColor(KitCompat.withAlpha(c.muted, 0xAA))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.TOP or Gravity.START
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = KitCompat.dp(context, 10)
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    charCountView.text = context.getString(R.string.mini_notes_chars_fmt, s?.length ?: 0)
                }
            })
        }
        titleInput = tIn
        bodyInput = bIn

        editorCard.addView(tIn)
        editorCard.addView(View(context).apply {
            setBackgroundColor(c.divider)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 1))
        })
        editorCard.addView(bIn)
        sheetWrap.addView(editorCard)
        root.addView(sheetWrap)
        host.addView(root)
    }

    private fun confirmDeleteNote(note: NoteItem) {
        val themeRes = if (c.isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        AlertDialog.Builder(context, themeRes)
            .setTitle(R.string.mini_notes_delete)
            .setMessage(note.title.ifBlank { context.getString(R.string.mini_notes_untitled) })
            .setPositiveButton(R.string.mini_notes_delete) { _, _ ->
                notes.removeAll { it.id == note.id }
                persistNotes()
                hideKeyboard()
                Toast.makeText(context, R.string.mini_notes_deleted, Toast.LENGTH_SHORT).show()
                showList()
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun saveCurrentEditor(showToast: Boolean) {
        val t = titleInput?.text?.toString()?.trim().orEmpty()
        val b = bodyInput?.text?.toString()?.trim().orEmpty()
        if (t.isEmpty() && b.isEmpty()) return
        val existing = editingNote
        if (existing != null) {
            existing.title = t
            existing.body = b
            existing.colorIndex = editingColorIndex
            existing.updatedAt = System.currentTimeMillis()
        } else {
            notes.add(
                0,
                NoteItem(
                    id = UUID.randomUUID().toString().take(8),
                    title = t,
                    body = b,
                    updatedAt = System.currentTimeMillis(),
                    colorIndex = editingColorIndex
                )
            )
        }
        notes.sortByDescending { it.updatedAt }
        persistNotes()
        if (showToast) {
            Toast.makeText(context, R.string.mini_notes_saved, Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(windowToken, 0)
    }
}
