package com.example.ui.mini

import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.data.LauncherPrefs
import com.example.ui.KitCompat
import com.example.ui.SystemInsets
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Lightweight built-in Calculator mini-app (100% pure Android SDK, zero reflection, API 19+).
 * Includes safe recursive-descent expression parser and live preview result.
 */
class MiniCalcView(
    context: Context,
    prefs: LauncherPrefs,
    private val onClose: () -> Unit
) : LinearLayout(context), MiniAppScreen {

    private val c = MiniApps.colors(prefs)
    private val exprView: TextView
    private val resultView: TextView
    private val bodyPad: LinearLayout
    private var expr = ""
    private var justEvaluated = false

    init {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        isFocusable = true
        setBackgroundColor(c.bg)
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )

        addView(MiniApps.createHeader(context, context.getString(R.string.mini_calc_title), c, onClose))

        bodyPad = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            setPadding(
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 14),
                KitCompat.dp(context, 14)
            )
        }

        // Display card
        val displayCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM or Gravity.END
            setPadding(
                KitCompat.dp(context, 20),
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 20),
                KitCompat.dp(context, 18)
            )
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(
                    c.surface,
                    KitCompat.dpF(context, 20f),
                    KitCompat.dp(context, 1),
                    c.divider
                )
            )
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.34f).apply {
                bottomMargin = KitCompat.dp(context, 14)
            }
        }
        exprView = TextView(context).apply {
            text = ""
            setTextColor(c.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = KitCompat.regularTypeface()
            gravity = Gravity.END
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.START
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        resultView = TextView(context).apply {
            text = "0"
            setTextColor(c.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            typeface = KitCompat.thinTypeface()
            gravity = Gravity.END
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = KitCompat.dp(context, 6)
            }
        }
        displayCard.addView(exprView)
        displayCard.addView(resultView)
        bodyPad.addView(displayCard)

        // Keypad 5 x 4
        val keypad = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.66f)
        }
        val rows = listOf(
            listOf("C", "⌫", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"),
            listOf("±", "0", ".", "=")
        )
        val gap = KitCompat.dp(context, 8)
        rows.forEachIndexed { rIdx, keys ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    if (rIdx > 0) topMargin = gap
                }
            }
            keys.forEachIndexed { cIdx, key ->
                val isOp = key in setOf("÷", "×", "−", "+", "%")
                val isEq = key == "="
                val isClear = key == "C" || key == "⌫"
                val bg = when {
                    isEq -> c.accent
                    isOp -> KitCompat.withAlpha(c.accent, 0x2C)
                    isClear -> KitCompat.withAlpha(c.fg, 0x16)
                    else -> c.surface
                }
                val fg = when {
                    isEq -> c.accentText
                    isOp -> c.accent
                    isClear -> c.fg
                    else -> c.fg
                }
                val btn = TextView(context).apply {
                    text = key
                    setTextColor(fg)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isEq || isOp) 24f else 22f)
                    typeface = if (isEq || isOp) KitCompat.boldTypeface() else KitCompat.regularTypeface()
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    minimumWidth = KitCompat.dp(context, 48)
                    minimumHeight = KitCompat.dp(context, 48)
                    val base = KitCompat.createRoundRectDrawable(
                        bg,
                        KitCompat.dpF(context, 16f),
                        KitCompat.dp(context, 1),
                        if (isEq) 0 else c.divider
                    )
                    KitCompat.setBackgroundCompat(
                        this,
                        KitCompat.createRippleOrSelector(context, base, cornerRadiusDp = 16f)
                    )
                    layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        if (cIdx > 0) leftMargin = gap
                    }
                    setOnClickListener { onKey(key) }
                }
                row.addView(btn)
            }
            keypad.addView(row)
        }
        bodyPad.addView(keypad)
        addView(bodyPad)
    }

    override fun applyInsets(insets: SystemInsets) {
        setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    private fun onKey(key: String) {
        when (key) {
            "C" -> {
                expr = ""
                justEvaluated = false
                exprView.text = ""
                resultView.text = "0"
            }
            "⌫" -> {
                if (expr.isNotEmpty()) {
                    expr = expr.dropLast(1)
                    justEvaluated = false
                    updatePreview()
                }
            }
            "±" -> {
                if (expr.isEmpty()) return
                expr = if (expr.startsWith("-")) expr.substring(1) else "-$expr"
                updatePreview()
            }
            "%" -> {
                if (expr.isEmpty()) return
                val v = evalSafe(expr)
                if (v != null) {
                    expr = formatNumber(v / 100.0)
                    justEvaluated = true
                    exprView.text = expr
                    resultView.text = expr
                }
            }
            "=" -> {
                if (expr.isEmpty()) return
                val v = evalSafe(expr)
                if (v == null || v.isNaN() || v.isInfinite()) {
                    resultView.text = context.getString(R.string.mini_calc_error)
                    justEvaluated = true
                } else {
                    val formatted = formatNumber(v)
                    exprView.text = "$expr ="
                    expr = formatted
                    resultView.text = formatted
                    justEvaluated = true
                }
            }
            "÷", "×", "−", "+" -> {
                val op = when (key) {
                    "÷" -> "/"
                    "×" -> "*"
                    "−" -> "-"
                    else -> "+"
                }
                justEvaluated = false
                if (expr.isEmpty()) {
                    if (op == "-") expr = "-"
                } else {
                    val last = expr.last()
                    expr = if (last in "+-*/") expr.dropLast(1) + op else expr + op
                }
                updatePreview()
            }
            "." -> {
                if (justEvaluated) {
                    expr = "0."
                    justEvaluated = false
                } else {
                    val lastNum = expr.takeLastWhile { it.isDigit() || it == '.' }
                    if (!lastNum.contains('.')) {
                        expr += if (lastNum.isEmpty()) "0." else "."
                    }
                }
                updatePreview()
            }
            else -> {
                if (justEvaluated) {
                    expr = key
                    justEvaluated = false
                } else {
                    expr += key
                }
                updatePreview()
            }
        }
    }

    private fun updatePreview() {
        exprView.text = expr.replace('*', '×').replace('/', '÷').replace('-', '−')
        if (expr.isEmpty()) {
            resultView.text = "0"
            return
        }
        val clean = expr.trimEnd('+', '-', '*', '/')
        if (clean.isEmpty()) {
            resultView.text = "0"
            return
        }
        val v = evalSafe(clean)
        resultView.text = if (v != null && !v.isNaN() && !v.isInfinite()) formatNumber(v) else "…"
    }

    private fun formatNumber(value: Double): String {
        return try {
            val bd = BigDecimal.valueOf(value).setScale(8, RoundingMode.HALF_UP).stripTrailingZeros()
            val plain = bd.toPlainString()
            if (plain == "-0") "0" else plain
        } catch (_: Exception) {
            value.toString()
        }
    }

    private fun evalSafe(input: String): Double? = try {
        Parser(input).parse()
    } catch (_: Exception) {
        null
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun parse(): Double {
            val v = parseExpr()
            if (pos < s.length) throw IllegalArgumentException()
            return v
        }

        private fun parseExpr(): Double {
            var x = parseTerm()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> { pos++; x += parseTerm() }
                    '-' -> { pos++; x -= parseTerm() }
                    else -> return x
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> { pos++; x *= parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException()
                        x /= d
                    }
                    else -> return x
                }
            }
            return x
        }

        private fun parseFactor(): Double {
            if (pos < s.length && s[pos] == '+') { pos++; return parseFactor() }
            if (pos < s.length && s[pos] == '-') { pos++; return -parseFactor() }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException()
            return s.substring(start, pos).toDouble()
        }
    }
}
