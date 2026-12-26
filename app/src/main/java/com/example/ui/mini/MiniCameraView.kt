package com.example.ui.mini

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.Camera
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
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

/**
 * Lightweight built-in Camera mini-app using android.hardware.Camera + TextureView.
 * Works genuinely on Android 4.4 KitKat (API 19) through Android 16+ (API 37).
 * Saves upright compressed JPEGs directly into app-private filesDir/kit_photos/ for MiniGalleryView.
 */
@Suppress("DEPRECATION")
class MiniCameraView(
    private val activity: Activity,
    private val prefs: LauncherPrefs,
    private val onClose: () -> Unit,
    private val onOpenGallery: () -> Unit
) : FrameLayout(activity), MiniAppScreen, TextureView.SurfaceTextureListener {

    private val c = MiniApps.colors(prefs)
    private val photosDir: File = prefs.getPhotosDir()

    private val textureView: TextureView
    private val topBar: LinearLayout
    private val bottomBar: FrameLayout
    private val flashBtn: TextView
    private val switchBtn: FrameLayout
    private val shutterBtn: FrameLayout
    private val thumbBtn: FrameLayout
    private val thumbImg: ImageView
    private val flashOverlay: View
    private val messageBox: LinearLayout
    private val messageText: TextView
    private val grantBtn: TextView

    private var camera: Camera? = null
    private var cameraCount = 0
    private var currentCameraId = 0
    private var flashModeIdx = 0 // 0 = off, 1 = on, 2 = auto
    private var isTakingPicture = false
    private var previewReady = false
    private var displayOrientationDeg = 90
    private var currentFacing = Camera.CameraInfo.CAMERA_FACING_BACK

    init {
        isClickable = true
        isFocusable = true
        setBackgroundColor(Color.BLACK)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)

        cameraCount = try {
            Camera.getNumberOfCameras()
        } catch (_: Throwable) {
            0
        }

        textureView = TextureView(activity).apply {
            surfaceTextureListener = this@MiniCameraView
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        addView(textureView)

        flashOverlay = View(activity).apply {
            setBackgroundColor(Color.WHITE)
            alpha = 0f
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        addView(flashOverlay)

        // Centered message/permission box
        messageBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(
                KitCompat.dp(activity, 28),
                KitCompat.dp(activity, 24),
                KitCompat.dp(activity, 28),
                KitCompat.dp(activity, 24)
            )
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        messageText = TextView(activity).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = KitCompat.dp(activity, 16)
            }
        }
        grantBtn = TextView(activity).apply {
            text = activity.getString(R.string.mini_rec_grant)
            setTextColor(c.accentText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumHeight = KitCompat.dp(activity, 48)
            setPadding(KitCompat.dp(activity, 24), 0, KitCompat.dp(activity, 24), 0)
            val bg = KitCompat.createRoundRectDrawable(c.accent, KitCompat.dpF(activity, 16f))
            KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(activity, bg, cornerRadiusDp = 16f))
            setOnClickListener { requestCameraPermission() }
        }
        messageBox.addView(messageText)
        messageBox.addView(grantBtn)
        addView(messageBox)

        // Translucent top controls bar
        topBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0x66000000)
            setPadding(
                KitCompat.dp(activity, 4),
                KitCompat.dp(activity, 8),
                KitCompat.dp(activity, 12),
                KitCompat.dp(activity, 8)
            )
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP)
        }
        topBar.addView(FrameLayout(activity).apply {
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
            setOnClickListener {
                releaseCamera()
                onClose()
            }
        })
        topBar.addView(TextView(activity).apply {
            text = activity.getString(R.string.mini_camera_title)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = KitCompat.thinTypeface()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = KitCompat.dp(activity, 6)
            }
        })
        flashBtn = TextView(activity).apply {
            text = activity.getString(R.string.mini_cam_flash_off)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumHeight = KitCompat.dp(activity, 48)
            setPadding(KitCompat.dp(activity, 14), 0, KitCompat.dp(activity, 14), 0)
            val bg = KitCompat.createRoundRectDrawable(0x44FFFFFF, KitCompat.dpF(activity, 16f))
            KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(activity, bg, cornerRadiusDp = 16f))
            setOnClickListener { cycleFlashMode() }
        }
        topBar.addView(flashBtn)
        addView(topBar)

        // Bottom shutter bar
        bottomBar = FrameLayout(activity).apply {
            setBackgroundColor(0x88000000.toInt())
            setPadding(
                KitCompat.dp(activity, 24),
                KitCompat.dp(activity, 16),
                KitCompat.dp(activity, 24),
                KitCompat.dp(activity, 20)
            )
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        }

        // Latest photo thumbnail button (opens built-in Gallery)
        thumbBtn = FrameLayout(activity).apply {
            isClickable = true
            isFocusable = true
            contentDescription = activity.getString(R.string.mini_gallery_title)
            val sz = KitCompat.dp(activity, 52)
            layoutParams = LayoutParams(sz, sz, Gravity.START or Gravity.CENTER_VERTICAL)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(
                    0x55222222,
                    KitCompat.dpF(activity, 12f),
                    KitCompat.dp(activity, 1.5f).coerceAtLeast(1),
                    0xAAFFFFFF.toInt()
                )
            )
            setOnClickListener {
                releaseCamera()
                onOpenGallery()
            }
        }
        thumbImg = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        thumbBtn.addView(thumbImg)
        bottomBar.addView(thumbBtn)

        // Main shutter button
        val outerSz = KitCompat.dp(activity, 74)
        shutterBtn = FrameLayout(activity).apply {
            isClickable = true
            isFocusable = true
            contentDescription = activity.getString(R.string.mini_cam_shutter)
            layoutParams = LayoutParams(outerSz, outerSz, Gravity.CENTER)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createCircleDrawable(Color.TRANSPARENT, KitCompat.dp(activity, 4), Color.WHITE)
            )
            addView(View(activity).apply {
                val inner = KitCompat.dp(activity, 56)
                layoutParams = LayoutParams(inner, inner, Gravity.CENTER)
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createCircleDrawable(Color.WHITE, 0, Color.TRANSPARENT)
                )
            })
            setOnClickListener { takePhoto() }
        }
        bottomBar.addView(shutterBtn)

        // Front/rear camera switch button
        switchBtn = FrameLayout(activity).apply {
            isClickable = true
            isFocusable = true
            contentDescription = activity.getString(R.string.mini_cam_switch)
            visibility = if (cameraCount > 1) View.VISIBLE else View.INVISIBLE
            val sz = KitCompat.dp(activity, 52)
            layoutParams = LayoutParams(sz, sz, Gravity.END or Gravity.CENTER_VERTICAL)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createCircleDrawable(0x44FFFFFF, 0, Color.TRANSPARENT)
            )
            addView(ImageView(activity).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.REFRESH, Color.WHITE))
                val iSz = KitCompat.dp(activity, 24)
                layoutParams = LayoutParams(iSz, iSz, Gravity.CENTER)
            })
            setOnClickListener { switchCamera() }
        }
        bottomBar.addView(switchBtn)
        addView(bottomBar)

        refreshLatestThumb()
        checkInitialState()
    }

    private fun checkInitialState() {
        when {
            cameraCount <= 0 -> {
                showMessage(R.string.mini_cam_no_camera, showGrant = false)
            }
            !hasCameraPermission() -> {
                showMessage(R.string.mini_cam_perm_needed, showGrant = true)
            }
            else -> {
                messageBox.visibility = View.GONE
            }
        }
    }

    private fun showMessage(textRes: Int, showGrant: Boolean) {
        messageText.text = activity.getString(textRes)
        grantBtn.visibility = if (showGrant) View.VISIBLE else View.GONE
        messageBox.visibility = View.VISIBLE
    }

    private fun hasCameraPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= 23) {
            activity.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun requestCameraPermission() {
        if (Build.VERSION.SDK_INT >= 23) {
            activity.requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAMERA)
        }
    }

    override fun onPermissionResult(requestCode: Int, granted: Boolean) {
        if (requestCode != REQ_CAMERA) return
        if (granted) {
            messageBox.visibility = View.GONE
            if (previewReady) openCamera()
        } else {
            showMessage(R.string.mini_cam_perm_needed, showGrant = true)
        }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        previewReady = true
        if (cameraCount > 0 && hasCameraPermission()) {
            openCamera()
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        updateDisplayOrientation()
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        previewReady = false
        releaseCamera()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private fun openCamera() {
        releaseCamera()
        if (cameraCount <= 0 || !hasCameraPermission()) return
        val tex = textureView.surfaceTexture ?: return
        try {
            val cam = Camera.open(currentCameraId)
            camera = cam
            val info = Camera.CameraInfo()
            Camera.getCameraInfo(currentCameraId, info)
            currentFacing = info.facing

            val params = cam.parameters
            val supportedFlash = params.supportedFlashModes ?: emptyList()
            flashBtn.visibility = if (supportedFlash.contains(Camera.Parameters.FLASH_MODE_ON)) View.VISIBLE else View.INVISIBLE

            val bestPreview = pickBestSize(params.supportedPreviewSizes, 1280, 960)
            if (bestPreview != null) params.setPreviewSize(bestPreview.width, bestPreview.height)

            val bestPicture = pickBestSize(params.supportedPictureSizes, 1600, 1200)
            if (bestPicture != null) params.setPictureSize(bestPicture.width, bestPicture.height)

            val focusModes = params.supportedFocusModes ?: emptyList()
            if (focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                params.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
            } else if (focusModes.contains(Camera.Parameters.FOCUS_MODE_AUTO)) {
                params.focusMode = Camera.Parameters.FOCUS_MODE_AUTO
            }
            applyFlashParameter(params)
            cam.parameters = params

            updateDisplayOrientation()
            cam.setPreviewTexture(tex)
            cam.startPreview()
            messageBox.visibility = View.GONE
        } catch (_: Throwable) {
            releaseCamera()
            showMessage(R.string.mini_cam_no_camera, showGrant = false)
        }
    }

    private fun updateDisplayOrientation() {
        val cam = camera ?: return
        try {
            val info = Camera.CameraInfo()
            Camera.getCameraInfo(currentCameraId, info)
            val dm = activity.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val rotation = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
            val degrees = when (rotation) {
                Surface.ROTATION_90 -> 90
                Surface.ROTATION_180 -> 180
                Surface.ROTATION_270 -> 270
                else -> 0
            }
            val result = if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
                (360 - (info.orientation + degrees) % 360) % 360
            } else {
                (info.orientation - degrees + 360) % 360
            }
            displayOrientationDeg = result
            cam.setDisplayOrientation(result)
        } catch (_: Throwable) {
        }
    }

    private fun pickBestSize(sizes: List<Camera.Size>?, maxW: Int, maxH: Int): Camera.Size? {
        if (sizes.isNullOrEmpty()) return null
        val targetArea = maxW * maxH
        return sizes.minByOrNull { s -> kotlin.math.abs(s.width * s.height - targetArea) }
    }

    private fun cycleFlashMode() {
        flashModeIdx = (flashModeIdx + 1) % 3
        flashBtn.text = activity.getString(
            when (flashModeIdx) {
                1 -> R.string.mini_cam_flash_on
                2 -> R.string.mini_cam_flash_auto
                else -> R.string.mini_cam_flash_off
            }
        )
        val cam = camera ?: return
        try {
            val params = cam.parameters
            applyFlashParameter(params)
            cam.parameters = params
        } catch (_: Throwable) {
        }
    }

    private fun applyFlashParameter(params: Camera.Parameters) {
        val supported = params.supportedFlashModes ?: return
        val target = when (flashModeIdx) {
            1 -> Camera.Parameters.FLASH_MODE_ON
            2 -> Camera.Parameters.FLASH_MODE_AUTO
            else -> Camera.Parameters.FLASH_MODE_OFF
        }
        if (target in supported) params.flashMode = target
    }

    private fun switchCamera() {
        if (cameraCount < 2 || isTakingPicture) return
        currentCameraId = (currentCameraId + 1) % cameraCount
        openCamera()
    }

    private fun takePhoto() {
        val cam = camera ?: return
        if (isTakingPicture) return
        isTakingPicture = true

        // Brief shutter flash animation
        flashOverlay.visibility = View.VISIBLE
        flashOverlay.alpha = 0.7f
        flashOverlay.animate()
            .alpha(0f)
            .setDuration(180)
            .withEndAction { flashOverlay.visibility = View.GONE }
            .start()

        try {
            cam.takePicture(null, null) { data, _ ->
                saveCapturedJpeg(data)
                try { cam.startPreview() } catch (_: Throwable) {}
                isTakingPicture = false
            }
        } catch (_: Throwable) {
            isTakingPicture = false
            Toast.makeText(activity, R.string.mini_cam_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveCapturedJpeg(data: ByteArray) {
        try {
            if (!photosDir.exists()) photosDir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(photosDir, "IMG_$stamp.jpg")

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val rawBmp = BitmapFactory.decodeByteArray(data, 0, data.size, opts)
            if (rawBmp != null) {
                val matrix = Matrix().apply {
                    if (displayOrientationDeg != 0) postRotate(displayOrientationDeg.toFloat())
                    if (currentFacing == Camera.CameraInfo.CAMERA_FACING_FRONT) postScale(-1f, 1f)
                }
                val finalBmp = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
                if (finalBmp !== rawBmp) rawBmp.recycle()
                FileOutputStream(outFile).use { out ->
                    finalBmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                finalBmp.recycle()
            } else {
                FileOutputStream(outFile).use { it.write(data) }
            }
            post {
                refreshLatestThumb()
                Toast.makeText(activity, R.string.mini_cam_saved, Toast.LENGTH_SHORT).show()
            }
        } catch (_: Throwable) {
            post {
                Toast.makeText(activity, R.string.mini_cam_error, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun refreshLatestThumb() {
        val latest = photosDir.listFiles { f ->
            f.isFile && (f.name.endsWith(".jpg", true) || f.name.endsWith(".png", true))
        }?.maxByOrNull { it.lastModified() } ?: run {
            thumbImg.setImageDrawable(VectorIconDrawable(KitIcon.WALLPAPER, 0xCCFFFFFF.toInt()))
            return
        }
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(latest.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 160 || bounds.outHeight / sample > 160) sample *= 2
            val bmp = BitmapFactory.decodeFile(
                latest.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
            )
            if (bmp != null) thumbImg.setImageBitmap(bmp)
        } catch (_: Throwable) {
        }
    }

    private fun releaseCamera() {
        try { camera?.stopPreview() } catch (_: Throwable) {}
        try { camera?.release() } catch (_: Throwable) {}
        camera = null
        isTakingPicture = false
    }

    override fun applyInsets(insets: SystemInsets) {
        topBar.setPadding(
            KitCompat.dp(activity, 4) + insets.left,
            KitCompat.dp(activity, 8) + insets.top,
            KitCompat.dp(activity, 12) + insets.right,
            KitCompat.dp(activity, 8)
        )
        bottomBar.setPadding(
            KitCompat.dp(activity, 24) + insets.left,
            KitCompat.dp(activity, 16),
            KitCompat.dp(activity, 24) + insets.right,
            KitCompat.dp(activity, 20) + insets.bottom
        )
    }

    override fun onPauseHost() {
        releaseCamera()
    }

    override fun onRelease() {
        releaseCamera()
    }

    companion object {
        const val REQ_CAMERA = 2002
    }
}
