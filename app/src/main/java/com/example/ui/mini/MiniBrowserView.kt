package com.example.ui.mini

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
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
import java.net.URLEncoder
import java.util.Locale

/**
 * Lightweight built-in WebView Browser (API 19 KitKat through API 37).
 * Includes smart URL/search address bar, progress bar, speed-dial home page,
 * persistent bookmarks, desktop-mode toggle, external open, and safe WebView defaults.
 */
class MiniBrowserView(
    context: Context,
    private val prefs: LauncherPrefs,
    private val onClose: () -> Unit
) : LinearLayout(context), MiniAppScreen {

    private data class Bookmark(val title: String, val url: String, val color: Int)

    private val c = MiniApps.colors(prefs)
    private val bookmarks = mutableListOf<Bookmark>()
    private var desktopMode = false
    private var isHomeVisible = true
    private var isLoadingPage = false
    private var defaultUserAgent = ""

    private val urlInput: EditText
    private val goBtn: TextView
    private val progressBar: ProgressBar
    private val contentHost: FrameLayout
    private val homeScroll: ScrollView
    private val homeGrid: LinearLayout
    private val webView: WebView
    private val navBackBtn: TextView
    private val navForwardBtn: TextView

    init {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        isFocusable = true
        setBackgroundColor(c.bg)
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )

        loadBookmarks()

        // Top address bar
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                KitCompat.dp(context, 4),
                KitCompat.dp(context, 6),
                KitCompat.dp(context, 8),
                KitCompat.dp(context, 6)
            )
            setBackgroundColor(c.surface)
        }
        val closeBtn = FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(R.string.cd_close)
            val sz = KitCompat.dp(context, 48)
            layoutParams = LayoutParams(sz, sz)
            addView(ImageView(context).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.CLOSE, c.fg))
                val iSz = KitCompat.dp(context, 20)
                layoutParams = FrameLayout.LayoutParams(iSz, iSz, Gravity.CENTER)
            })
            KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 24f))
            setOnClickListener { onClose() }
        }
        val addressBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(KitCompat.dp(context, 12), 0, KitCompat.dp(context, 4), 0)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(
                    c.bg,
                    KitCompat.dpF(context, 14f),
                    KitCompat.dp(context, 1),
                    c.divider
                )
            )
            layoutParams = LayoutParams(0, KitCompat.dp(context, 48), 1f).apply {
                leftMargin = KitCompat.dp(context, 4)
                rightMargin = KitCompat.dp(context, 6)
            }
        }
        urlInput = EditText(context).apply {
            hint = context.getString(R.string.mini_browser_hint)
            setTextColor(c.fg)
            setHintTextColor(KitCompat.withAlpha(c.muted, 0xAA))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            setOnEditorActionListener { _, actionId, event ->
                if (actionId == EditorInfo.IME_ACTION_GO ||
                    actionId == EditorInfo.IME_ACTION_SEARCH ||
                    (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                ) {
                    navigateFromInput()
                    true
                } else {
                    false
                }
            }
        }
        goBtn = TextView(context).apply {
            text = "→"
            contentDescription = context.getString(R.string.mini_browser_refresh)
            setTextColor(c.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            val sz = KitCompat.dp(context, 48)
            layoutParams = LayoutParams(sz, sz)
            KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 12f))
            setOnClickListener {
                if (isLoadingPage) {
                    webView.stopLoading()
                } else {
                    val typed = urlInput.text?.toString().orEmpty().trim()
                    if (isHomeVisible || typed != webView.url.orEmpty()) {
                        navigateFromInput()
                    } else {
                        webView.reload()
                    }
                }
            }
        }
        addressBox.addView(urlInput)
        addressBox.addView(goBtn)

        topBar.addView(closeBtn)
        topBar.addView(addressBox)
        addView(topBar)

        // Slim loading progress bar
        progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.INVISIBLE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 3))
            progressDrawable = createProgressDrawable()
        }
        addView(progressBar)

        // Content host (switches between Speed-Dial Home and live WebView)
        contentHost = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }

        webView = createConfiguredWebView()
        webView.visibility = View.GONE
        contentHost.addView(
            webView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        homeScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        homeGrid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 22),
                KitCompat.dp(context, 18),
                KitCompat.dp(context, 28)
            )
        }
        homeScroll.addView(homeGrid)
        contentHost.addView(homeScroll)
        addView(contentHost)

        // Bottom navigation bar
        addView(View(context).apply {
            setBackgroundColor(c.divider)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 1))
        })
        val bottomBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(c.surface)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(context, 54))
        }
        navBackBtn = createNavButton("‹", context.getString(R.string.mini_browser_back)) {
            if (!isHomeVisible && webView.canGoBack()) {
                webView.goBack()
            } else if (!isHomeVisible) {
                showHome()
            }
        }
        navForwardBtn = createNavButton("›", context.getString(R.string.mini_browser_forward)) {
            if (isHomeVisible && !webView.url.isNullOrEmpty()) {
                showWeb()
            } else if (webView.canGoForward()) {
                webView.goForward()
            }
        }
        val homeBtn = createNavButton("⌂", context.getString(R.string.mini_browser_home)) {
            showHome()
        }
        val bmBtn = createNavButton("★", context.getString(R.string.mini_browser_bookmarks)) {
            showBookmarksDialog()
        }
        val menuBtn = createNavButton("⋮", context.getString(R.string.mini_browser_menu)) {
            showBrowserMenu()
        }
        bottomBar.addView(navBackBtn)
        bottomBar.addView(navForwardBtn)
        bottomBar.addView(homeBtn)
        bottomBar.addView(bmBtn)
        bottomBar.addView(menuBtn)
        addView(bottomBar)

        renderHome()
        updateNavButtons()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(): WebView {
        return WebView(context).apply {
            setBackgroundColor(Color.WHITE)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
                setSupportZoom(true)
                // Hardened defaults (prevent local file exposure)
                allowFileAccess = false
                allowContentAccess = false
                if (Build.VERSION.SDK_INT >= 16) {
                    allowFileAccessFromFileURLs = false
                    allowUniversalAccessFromFileURLs = false
                }
                if (Build.VERSION.SDK_INT >= 21) {
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                }
                defaultUserAgent = userAgentString.orEmpty()
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    isLoadingPage = true
                    goBtn.text = "×"
                    progressBar.visibility = View.VISIBLE
                    if (!url.isNullOrEmpty() && !urlInput.hasFocus()) {
                        urlInput.setText(url)
                    }
                    updateNavButtons()
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    isLoadingPage = false
                    goBtn.text = "↻"
                    progressBar.visibility = View.INVISIBLE
                    if (!url.isNullOrEmpty() && !urlInput.hasFocus()) {
                        urlInput.setText(url)
                    }
                    updateNavButtons()
                }

                @Deprecated("Deprecated in Java")
                override fun onReceivedError(view: WebView?, errorCode: Int, description: String?, failingUrl: String?) {
                    if (Build.VERSION.SDK_INT < 23) {
                        Toast.makeText(context, R.string.mini_browser_error, Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (Build.VERSION.SDK_INT >= 23 && request?.isForMainFrame == true) {
                        Toast.makeText(context, R.string.mini_browser_error, Toast.LENGTH_SHORT).show()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                    return handleExternalScheme(url)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    return if (Build.VERSION.SDK_INT >= 21) {
                        handleExternalScheme(request?.url?.toString())
                    } else {
                        false
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progressBar.progress = newProgress
                    if (newProgress >= 100) {
                        progressBar.visibility = View.INVISIBLE
                    }
                }
            }
        }
    }

    private fun handleExternalScheme(url: String?): Boolean {
        if (url.isNullOrEmpty()) return false
        val lower = url.lowercase(Locale.ROOT)
        if (lower.startsWith("http://") || lower.startsWith("https://")) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            true
        }
    }

    private fun createProgressDrawable(): LayerDrawable {
        val bg = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
        val fg = GradientDrawable().apply { setColor(c.accent) }
        val clip = ClipDrawable(fg, Gravity.LEFT, ClipDrawable.HORIZONTAL)
        return LayerDrawable(arrayOf(bg, clip)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
    }

    private fun createNavButton(symbol: String, desc: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = symbol
            contentDescription = desc
            setTextColor(c.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumWidth = KitCompat.dp(context, 48)
            minimumHeight = KitCompat.dp(context, 48)
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(context, null, cornerRadiusDp = 12f))
            setOnClickListener { onClick() }
        }
    }

    private fun updateNavButtons() {
        val canBack = !isHomeVisible
        val canFwd = (isHomeVisible && !webView.url.isNullOrEmpty()) || (!isHomeVisible && webView.canGoForward())
        navBackBtn.alpha = if (canBack) 1f else 0.35f
        navForwardBtn.alpha = if (canFwd) 1f else 0.35f
    }

    override fun applyInsets(insets: SystemInsets) {
        setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    override fun onBack(): Boolean {
        if (!isHomeVisible) {
            if (webView.canGoBack()) {
                webView.goBack()
            } else {
                showHome()
            }
            return true
        }
        return false
    }

    override fun onPauseHost() {
        webView.onPause()
    }

    override fun onRelease() {
        try {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.destroy()
        } catch (_: Throwable) {
        }
    }

    private fun navigateFromInput() {
        val raw = urlInput.text?.toString().orEmpty().trim()
        if (raw.isEmpty()) return
        hideKeyboard()
        urlInput.clearFocus()
        loadUrl(normalizeInputToUrl(raw))
    }

    private fun normalizeInputToUrl(input: String): String {
        val lower = input.lowercase(Locale.ROOT)
        if (lower.startsWith("http://") || lower.startsWith("https://")) return input
        val looksLikeDomain = !input.contains(' ') && input.contains('.') && input.length >= 4
        return if (looksLikeDomain) {
            "https://$input"
        } else {
            val encoded = try {
                URLEncoder.encode(input, "UTF-8")
            } catch (_: Throwable) {
                input
            }
            "https://www.google.com/search?q=$encoded"
        }
    }

    private fun loadUrl(url: String) {
        showWeb()
        urlInput.setText(url)
        webView.loadUrl(url)
        updateNavButtons()
    }

    private fun showHome() {
        isHomeVisible = true
        webView.visibility = View.GONE
        homeScroll.visibility = View.VISIBLE
        urlInput.setText("")
        goBtn.text = "→"
        progressBar.visibility = View.INVISIBLE
        renderHome()
        updateNavButtons()
    }

    private fun showWeb() {
        isHomeVisible = false
        homeScroll.visibility = View.GONE
        webView.visibility = View.VISIBLE
        updateNavButtons()
    }

    private fun renderHome() {
        homeGrid.removeAllViews()
        val wide = resources.displayMetrics.widthPixels >= KitCompat.dp(context, 620)
        val cols = if (wide) 4 else 2

        homeGrid.addView(TextView(context).apply {
            text = context.getString(R.string.mini_browser_title)
            setTextColor(c.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = KitCompat.thinTypeface()
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(context, 6)
            }
        })
        homeGrid.addView(TextView(context).apply {
            text = context.getString(R.string.mini_browser_speed_dial)
            setTextColor(c.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(context, 20)
            }
        })

        val rows = (bookmarks.size + cols - 1) / cols
        for (r in 0 until rows) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = KitCompat.dp(context, 12)
                }
            }
            for (col in 0 until cols) {
                val idx = r * cols + col
                val lp = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (col > 0) leftMargin = KitCompat.dp(context, 10)
                }
                if (idx >= bookmarks.size) {
                    row.addView(View(context).apply { layoutParams = lp })
                    continue
                }
                val bm = bookmarks[idx]
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    minimumHeight = KitCompat.dp(context, 96)
                    setPadding(
                        KitCompat.dp(context, 12),
                        KitCompat.dp(context, 16),
                        KitCompat.dp(context, 12),
                        KitCompat.dp(context, 14)
                    )
                    KitCompat.setBackgroundCompat(
                        this,
                        KitCompat.createRippleOrSelector(
                            context,
                            KitCompat.createRoundRectDrawable(c.surface, KitCompat.dpF(context, 18f), KitCompat.dp(context, 1), c.divider),
                            cornerRadiusDp = 18f
                        )
                    )
                    layoutParams = lp
                    setOnClickListener { loadUrl(bm.url) }
                    setOnLongClickListener {
                        confirmDeleteBookmark(bm)
                        true
                    }
                }
                val badgeLetter = bm.title.firstOrNull()?.uppercaseChar()?.toString() ?: "W"
                card.addView(TextView(context).apply {
                    text = badgeLetter
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                    typeface = KitCompat.boldTypeface()
                    gravity = Gravity.CENTER
                    val sz = KitCompat.dp(context, 44)
                    layoutParams = LayoutParams(sz, sz).apply {
                        bottomMargin = KitCompat.dp(context, 8)
                    }
                    KitCompat.setBackgroundCompat(
                        this,
                        KitCompat.createCircleDrawable(bm.color)
                    )
                })
                card.addView(TextView(context).apply {
                    text = bm.title
                    setTextColor(c.fg)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    typeface = KitCompat.boldTypeface()
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                row.addView(card)
            }
            homeGrid.addView(row)
        }
    }

    private fun showBookmarksDialog() {
        val themeRes = if (c.isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        if (bookmarks.isEmpty()) {
            Toast.makeText(context, R.string.mini_browser_bm_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val labels = bookmarks.map { "${it.title}\n${it.url}" }.toTypedArray()
        AlertDialog.Builder(context, themeRes)
            .setTitle(R.string.mini_browser_bookmarks)
            .setItems(labels) { _, which ->
                loadUrl(bookmarks[which].url)
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun confirmDeleteBookmark(bm: Bookmark) {
        val themeRes = if (c.isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        AlertDialog.Builder(context, themeRes)
            .setTitle(bm.title)
            .setMessage(bm.url)
            .setPositiveButton(R.string.mini_notes_delete) { _, _ ->
                bookmarks.removeAll { it.url == bm.url }
                saveBookmarks()
                renderHome()
                Toast.makeText(context, R.string.mini_browser_bm_deleted, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun showBrowserMenu() {
        val themeRes = if (c.isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        val items = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()

        val currentUrl = webView.url.orEmpty()
        if (!isHomeVisible && currentUrl.startsWith("http")) {
            items.add(context.getString(R.string.mini_browser_add_bm))
            actions.add {
                if (bookmarks.any { it.url == currentUrl }) {
                    Toast.makeText(context, R.string.mini_browser_bm_exists, Toast.LENGTH_SHORT).show()
                } else {
                    val title = webView.title?.takeIf { it.isNotBlank() }
                        ?: Uri.parse(currentUrl).host ?: currentUrl
                    bookmarks.add(Bookmark(title, currentUrl, c.accent))
                    saveBookmarks()
                    Toast.makeText(context, R.string.mini_browser_bm_added, Toast.LENGTH_SHORT).show()
                }
            }
            items.add(context.getString(R.string.mini_browser_open_ext))
            actions.add {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Throwable) {
                    Toast.makeText(context, R.string.toast_launch_error, Toast.LENGTH_SHORT).show()
                }
            }
        }
        items.add(context.getString(if (desktopMode) R.string.mini_browser_desktop_on else R.string.mini_browser_desktop_off))
        actions.add {
            desktopMode = !desktopMode
            webView.settings.userAgentString = if (desktopMode) {
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
            } else {
                defaultUserAgent
            }
            if (!isHomeVisible) webView.reload()
        }
        items.add(context.getString(R.string.mini_browser_clear_hist))
        actions.add {
            webView.clearHistory()
            webView.clearCache(true)
            Toast.makeText(context, R.string.mini_browser_cleared, Toast.LENGTH_SHORT).show()
        }

        AlertDialog.Builder(context, themeRes)
            .setTitle(R.string.mini_browser_title)
            .setItems(items.toTypedArray()) { _, which -> actions[which]() }
            .show()
    }

    private fun loadBookmarks() {
        bookmarks.clear()
        val raw = prefs.getBookmarksJson()
        if (raw.isNotBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val t = o.optString("title", "")
                    val u = o.optString("url", "")
                    val col = o.optInt("color", c.accent)
                    if (t.isNotEmpty() && u.isNotEmpty()) {
                        bookmarks.add(Bookmark(t, u, col))
                    }
                }
            } catch (_: Throwable) {
            }
        }
        if (bookmarks.isEmpty()) {
            bookmarks.addAll(
                listOf(
                    Bookmark("Google", "https://www.google.com", 0xFF4285F4.toInt()),
                    Bookmark("Wikipedia", "https://ru.wikipedia.org", 0xFF546E7A.toInt()),
                    Bookmark("YouTube", "https://m.youtube.com", 0xFFE53935.toInt()),
                    Bookmark("Яндекс", "https://ya.ru", 0xFFFB8C00.toInt())
                )
            )
        }
    }

    private fun saveBookmarks() {
        val arr = JSONArray()
        for (bm in bookmarks) {
            arr.put(JSONObject().apply {
                put("title", bm.title)
                put("url", bm.url)
                put("color", bm.color)
            })
        }
        prefs.saveBookmarksJson(arr.toString())
    }

    private fun hideKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(windowToken, 0)
    }
}
