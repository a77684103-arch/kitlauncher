package com.example.ui.mini

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.View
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
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Ultra-lightweight zero-permission Gallery mini-app (API 19-37).
 * Shows photos taken by the built-in Camera and photos imported via the system Photo Picker / SAF.
 * Supports fullscreen preview, prev/next browsing, delete, and 1-tap "На обои".
 */
class MiniGalleryView(
    private val activity: Activity,
    private val prefs: LauncherPrefs,
    private val onClose: () -> Unit,
    private val onOpenCamera: () -> Unit,
    private val onImportPhotoRequest: () -> Unit,
    private val onWallpaperSaved: () -> Unit
) : FrameLayout(activity), MiniAppScreen {

    private val c = MiniApps.colors(prefs)
    private val photosDir: File = prefs.getPhotosDir()
    private val executor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val thumbCache = LruCache<String, Bitmap>(36)

    private val mainPanel: LinearLayout
    private val gridContainer: LinearLayout
    private val emptyState: LinearLayout
    private val viewerOverlay: FrameLayout
    private val viewerImage: ImageView
    private val viewerTitle: TextView
    private val prevBtn: TextView
    private val nextBtn: TextView

    private var photos: List<File> = emptyList()
    private var viewerIndex = -1
    private var viewerBitmap: Bitmap? = null

    init {
        isClickable = true
        isFocusable = true
        setBackgroundColor(c.bg)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)

        mainPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        mainPanel.addView(
            MiniApps.createHeader(
                activity,
                activity.getString(R.string.mini_gallery_title),
                c,
                onBack = onClose,
                trailingAction = KitIcon.PLUS to { onImportPhotoRequest() }
            )
        )

        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            isVerticalScrollBarEnabled = false
        }
        val contentHost = FrameLayout(activity)
        gridContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                KitCompat.dp(activity, 12),
                KitCompat.dp(activity, 4),
                KitCompat.dp(activity, 12),
                KitCompat.dp(activity, 24)
            )
        }

        emptyState = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(
                KitCompat.dp(activity, 28),
                KitCompat.dp(activity, 64),
                KitCompat.dp(activity, 28),
                KitCompat.dp(activity, 40)
            )
            addView(TextView(activity).apply {
                text = activity.getString(R.string.mini_gal_empty)
                setTextColor(c.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = KitCompat.dp(activity, 22)
                }
            })
            addView(createActionPill(R.string.mini_gal_open_cam, filled = true) { onOpenCamera() })
            addView(createActionPill(R.string.mini_gal_import, filled = false) { onImportPhotoRequest() })
        }

        contentHost.addView(gridContainer)
        contentHost.addView(emptyState)
        scroll.addView(contentHost)
        mainPanel.addView(scroll)
        addView(mainPanel)

        // Fullscreen photo viewer overlay
        viewerOverlay = FrameLayout(activity).apply {
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            setBackgroundColor(0xF5000000.toInt())
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        viewerImage = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = activity.getString(R.string.mini_gallery_title)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        viewerOverlay.addView(viewerImage)

        val viewerTopBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0x88000000.toInt())
            setPadding(
                KitCompat.dp(activity, 4),
                KitCompat.dp(activity, 8),
                KitCompat.dp(activity, 12),
                KitCompat.dp(activity, 8)
            )
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP)
        }
        viewerTopBar.addView(FrameLayout(activity).apply {
            isClickable = true
            isFocusable = true
            contentDescription = activity.getString(R.string.cd_close)
            val sz = KitCompat.dp(activity, 48)
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            addView(ImageView(activity).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.BACK, Color.WHITE))
                val iSz = KitCompat.dp(activity, 22)
                layoutParams = LayoutParams(iSz, iSz, Gravity.CENTER)
            })
            setOnClickListener { closeViewer() }
        })
        viewerTitle = TextView(activity).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = KitCompat.boldTypeface()
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = KitCompat.dp(activity, 6)
            }
        }
        viewerTopBar.addView(viewerTitle)
        viewerOverlay.addView(viewerTopBar)

        val viewerBottomBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0x99000000.toInt())
            setPadding(
                KitCompat.dp(activity, 12),
                KitCompat.dp(activity, 10),
                KitCompat.dp(activity, 12),
                KitCompat.dp(activity, 12)
            )
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        }
        prevBtn = createViewerNav("‹") { stepViewer(-1) }
        val setWpBtn = TextView(activity).apply {
            text = activity.getString(R.string.mini_gal_set_wp)
            setTextColor(c.accentText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumHeight = KitCompat.dp(activity, 48)
            val bg = KitCompat.createRoundRectDrawable(c.accent, KitCompat.dpF(activity, 16f))
            KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(activity, bg, cornerRadiusDp = 16f))
            layoutParams = LinearLayout.LayoutParams(0, KitCompat.dp(activity, 48), 1f).apply {
                leftMargin = KitCompat.dp(activity, 8)
                rightMargin = KitCompat.dp(activity, 8)
            }
            setOnClickListener { setCurrentAsWallpaper() }
        }
        val deleteBtn = FrameLayout(activity).apply {
            isClickable = true
            isFocusable = true
            contentDescription = activity.getString(R.string.mini_notes_delete)
            val sz = KitCompat.dp(activity, 48)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                rightMargin = KitCompat.dp(activity, 4)
            }
            addView(ImageView(activity).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.TRASH, 0xFFEF5350.toInt()))
                val iSz = KitCompat.dp(activity, 22)
                layoutParams = LayoutParams(iSz, iSz, Gravity.CENTER)
            })
            setOnClickListener { confirmDeleteCurrent() }
        }
        nextBtn = createViewerNav("›") { stepViewer(1) }

        viewerBottomBar.addView(prevBtn)
        viewerBottomBar.addView(setWpBtn)
        viewerBottomBar.addView(deleteBtn)
        viewerBottomBar.addView(nextBtn)
        viewerOverlay.addView(viewerBottomBar)

        addView(viewerOverlay)
        reloadPhotos()
    }

    private fun createActionPill(labelRes: Int, filled: Boolean, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = activity.getString(labelRes)
        setTextColor(if (filled) c.accentText else c.fg)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = KitCompat.boldTypeface()
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        minimumHeight = KitCompat.dp(activity, 50)
        val bg = KitCompat.createRoundRectDrawable(
            if (filled) c.accent else c.surface,
            KitCompat.dpF(activity, 16f),
            if (filled) 0 else KitCompat.dp(activity, 1),
            c.divider
        )
        KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(activity, bg, cornerRadiusDp = 16f))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            KitCompat.dp(activity, 50)
        ).apply {
            bottomMargin = KitCompat.dp(activity, 10)
        }
        setOnClickListener { onClick() }
    }

    private fun createViewerNav(symbol: String, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = symbol
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        val sz = KitCompat.dp(activity, 48)
        layoutParams = LinearLayout.LayoutParams(sz, sz)
        setOnClickListener { onClick() }
    }

    private fun reloadPhotos() {
        val list = photosDir.listFiles { f ->
            f.isFile && (f.name.endsWith(".jpg", true) || f.name.endsWith(".jpeg", true) || f.name.endsWith(".png", true))
        }?.sortedByDescending { it.lastModified() } ?: emptyList()
        photos = list
        renderGrid()
    }

    private fun renderGrid() {
        gridContainer.removeAllViews()
        if (photos.isEmpty()) {
            emptyState.visibility = View.VISIBLE
            gridContainer.visibility = View.GONE
            return
        }
        emptyState.visibility = View.GONE
        gridContainer.visibility = View.VISIBLE

        val cols = 3
        val gap = KitCompat.dp(activity, 6)
        val cellH = KitCompat.dp(activity, 112)
        val rowCount = (photos.size + cols - 1) / cols

        for (r in 0 until rowCount) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = gap
                }
            }
            for (col in 0 until cols) {
                val idx = r * cols + col
                val lp = LinearLayout.LayoutParams(0, cellH, 1f).apply {
                    if (col > 0) leftMargin = gap
                }
                if (idx < photos.size) {
                    val file = photos[idx]
                    val tile = FrameLayout(activity).apply {
                        isClickable = true
                        isFocusable = true
                        contentDescription = file.name
                        layoutParams = lp
                        KitCompat.setBackgroundCompat(
                            this,
                            KitCompat.createRoundRectDrawable(
                                c.surface,
                                KitCompat.dpF(activity, 12f),
                                KitCompat.dp(activity, 1),
                                c.divider
                            )
                        )
                        setOnClickListener { openViewer(idx) }
                    }
                    val img = ImageView(activity).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        tag = file.absolutePath
                        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                    }
                    tile.addView(img)
                    loadThumbInto(file, img)
                    row.addView(tile)
                } else {
                    row.addView(View(activity).apply { layoutParams = lp })
                }
            }
            gridContainer.addView(row)
        }
    }

    private fun loadThumbInto(file: File, img: ImageView) {
        val key = file.absolutePath
        val cached = thumbCache.get(key)
        if (cached != null) {
            img.setImageBitmap(cached)
            return
        }
        executor.execute {
            val bmp = decodeSampledBitmap(file, 260, 260)
            if (bmp != null) {
                thumbCache.put(key, bmp)
                mainHandler.post {
                    if (img.tag == key) {
                        img.setImageBitmap(bmp)
                    }
                }
            }
        }
    }

    private fun openViewer(index: Int) {
        if (index !in photos.indices) return
        viewerIndex = index
        viewerOverlay.visibility = View.VISIBLE
        showViewerFile(photos[index])
        prevBtn.alpha = if (index > 0) 1f else 0.3f
        nextBtn.alpha = if (index < photos.lastIndex) 1f else 0.3f
    }

    private fun stepViewer(delta: Int) {
        val target = viewerIndex + delta
        if (target in photos.indices) openViewer(target)
    }

    private fun showViewerFile(file: File) {
        val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        viewerTitle.text = fmt.format(Date(file.lastModified()))
        viewerImage.setImageBitmap(null)
        recycleViewerBitmap()
        executor.execute {
            val bmp = decodeSampledBitmap(file, 1280, 1280)
            mainHandler.post {
                if (viewerOverlay.visibility == View.VISIBLE && viewerIndex in photos.indices && photos[viewerIndex].absolutePath == file.absolutePath) {
                    viewerBitmap = bmp
                    viewerImage.setImageBitmap(bmp)
                } else {
                    bmp?.recycle()
                }
            }
        }
    }

    private fun closeViewer() {
        viewerOverlay.visibility = View.GONE
        viewerIndex = -1
        viewerImage.setImageBitmap(null)
        recycleViewerBitmap()
    }

    private fun recycleViewerBitmap() {
        try { viewerBitmap?.recycle() } catch (_: Throwable) {}
        viewerBitmap = null
    }

    private fun setCurrentAsWallpaper() {
        val file = photos.getOrNull(viewerIndex) ?: return
        val dest = prefs.getCustomWallpaperFile()
        executor.execute {
            val ok = try {
                file.copyTo(dest, overwrite = true)
                true
            } catch (_: Throwable) {
                false
            }
            mainHandler.post {
                if (ok) {
                    onWallpaperSaved()
                    Toast.makeText(activity, R.string.mini_gal_wp_ok, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(activity, R.string.mini_gal_import_err, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun confirmDeleteCurrent() {
        val file = photos.getOrNull(viewerIndex) ?: return
        val themeRes = if (c.isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        AlertDialog.Builder(activity, themeRes)
            .setMessage(R.string.mini_notes_delete)
            .setPositiveButton(R.string.mini_notes_delete) { _, _ ->
                thumbCache.remove(file.absolutePath)
                if (file.delete()) {
                    Toast.makeText(activity, R.string.mini_gal_deleted, Toast.LENGTH_SHORT).show()
                    closeViewer()
                    reloadPhotos()
                }
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    override fun onExternalPhotoPicked(uri: Uri) {
        executor.execute {
            val ok = try {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val dest = File(photosDir, "IMP_$stamp.jpg")
                val input = activity.contentResolver.openInputStream(uri) ?: return@execute
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                val bytes = input.use { it.readBytes() }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = calcSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 1440, 1440)
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                if (bmp != null) {
                    FileOutputStream(dest).use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    }
                    bmp.recycle()
                    true
                } else false
            } catch (_: Throwable) {
                false
            }
            mainHandler.post {
                if (ok) {
                    Toast.makeText(activity, R.string.mini_gal_import_ok, Toast.LENGTH_SHORT).show()
                    reloadPhotos()
                } else {
                    Toast.makeText(activity, R.string.mini_gal_import_err, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun decodeSampledBitmap(file: File, reqW: Int, reqH: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calcSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun calcSampleSize(srcW: Int, srcH: Int, reqW: Int, reqH: Int): Int {
        var sample = 1
        while (srcW / sample > reqW * 2 || srcH / sample > reqH * 2) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    override fun applyInsets(insets: SystemInsets) {
        mainPanel.setPadding(insets.left, insets.top, insets.right, insets.bottom)
        viewerOverlay.setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    override fun onBack(): Boolean {
        return if (viewerOverlay.visibility == View.VISIBLE) {
            closeViewer()
            true
        } else {
            false
        }
    }

    override fun onRelease() {
        closeViewer()
        thumbCache.evictAll()
        executor.shutdownNow()
    }
}
