package com.example.ui.mini

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.Camera
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.R
import com.example.data.LauncherPrefs
import com.example.ui.KitCompat
import com.example.ui.SystemInsets

/**
 * Dual-mode Flashlight mini-app compatible with ALL tablets and phones (API 19-37):
 * - Zero-permission full-screen lamp (white / warm amber / soft violet nightlight) with max brightness.
 * - Optional rear LED flash toggle when camera flash hardware is available.
 */
@Suppress("DEPRECATION")
class MiniTorchView(
    private val activity: Activity,
    prefs: LauncherPrefs,
    private val onClose: () -> Unit
) : FrameLayout(activity), MiniAppScreen {

    private val c = MiniApps.colors(prefs)
    private val panelRoot: LinearLayout
    private val screenLamp: FrameLayout
    private val flashBtn: TextView?
    private var hasFlash = false
    private var torchOn = false
    private var legacyCamera: Camera? = null
    private var originalBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

    init {
        isClickable = true
        isFocusable = true
        setBackgroundColor(c.bg)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        originalBrightness = activity.window.attributes.screenBrightness

        hasFlash = try {
            activity.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
        } catch (_: Throwable) {
            false
        }

        panelRoot = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        panelRoot.addView(
            MiniApps.createHeader(
                activity,
                activity.getString(R.string.mini_torch_title),
                c,
                onBack = {
                    turnOffTorchAndRestore()
                    onClose()
                }
            )
        )

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setPadding(
                KitCompat.dp(activity, 24),
                KitCompat.dp(activity, 20),
                KitCompat.dp(activity, 24),
                KitCompat.dp(activity, 24)
            )
        }

        if (hasFlash) {
            val btn = TextView(activity).apply {
                text = activity.getString(R.string.mini_torch_flash_off)
                setTextColor(c.fg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = KitCompat.boldTypeface()
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                val sz = KitCompat.dp(activity, 170)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                    bottomMargin = KitCompat.dp(activity, 28)
                }
                setOnClickListener { toggleHardwareTorch() }
            }
            flashBtn = btn
            styleFlashButton()
            content.addView(btn)
        } else {
            flashBtn = null
            content.addView(TextView(activity).apply {
                text = activity.getString(R.string.mini_torch_no_flash)
                setTextColor(c.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = KitCompat.dp(activity, 20)
                }
            })
        }

        // Screen-lamp mode buttons (work on every device, even without flash!)
        content.addView(createLampButton(R.string.mini_torch_screen_white, Color.WHITE, 0xFF101016.toInt()))
        content.addView(createLampButton(R.string.mini_torch_screen_warm, 0xFFFFDDA0.toInt(), 0xFF2B1B04.toInt()))
        content.addView(createLampButton(R.string.mini_torch_screen_violet, KitCompat.withAlpha(c.accent, 0xFF), c.accentText))

        panelRoot.addView(content)
        addView(panelRoot)

        // Full-screen lamp overlay
        screenLamp = FrameLayout(activity).apply {
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            addView(TextView(activity).apply {
                text = activity.getString(R.string.mini_torch_tap_exit)
                setTextColor(0x88000000.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
                layoutParams = LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                ).apply {
                    bottomMargin = KitCompat.dp(activity, 48)
                }
            })
            setOnClickListener { hideScreenLamp() }
        }
        addView(screenLamp)
    }

    private fun createLampButton(labelRes: Int, lampColor: Int, textColor: Int): TextView = TextView(activity).apply {
        text = activity.getString(labelRes)
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
        typeface = KitCompat.boldTypeface()
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        minimumHeight = KitCompat.dp(activity, 52)
        val bg = KitCompat.createRoundRectDrawable(lampColor, KitCompat.dpF(activity, 16f))
        KitCompat.setBackgroundCompat(this, KitCompat.createRippleOrSelector(activity, bg, cornerRadiusDp = 16f))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            KitCompat.dp(activity, 52)
        ).apply {
            bottomMargin = KitCompat.dp(activity, 12)
        }
        setOnClickListener { showScreenLamp(lampColor) }
    }

    private fun showScreenLamp(color: Int) {
        screenLamp.setBackgroundColor(color)
        screenLamp.visibility = View.VISIBLE
        setScreenBrightness(1.0f)
    }

    private fun hideScreenLamp() {
        screenLamp.visibility = View.GONE
        setScreenBrightness(originalBrightness)
    }

    private fun setScreenBrightness(value: Float) {
        try {
            val lp = activity.window.attributes
            lp.screenBrightness = value
            activity.window.attributes = lp
        } catch (_: Throwable) {
        }
    }

    private fun styleFlashButton() {
        val btn = flashBtn ?: return
        btn.text = activity.getString(if (torchOn) R.string.mini_torch_flash_on else R.string.mini_torch_flash_off)
        btn.setTextColor(if (torchOn) c.accentText else c.fg)
        KitCompat.setBackgroundCompat(
            btn,
            KitCompat.createCircleDrawable(
                if (torchOn) c.accent else c.surface,
                KitCompat.dp(activity, if (torchOn) 4 else 2),
                if (torchOn) Color.WHITE else KitCompat.withAlpha(c.accent, 0x99)
            )
        )
    }

    private fun toggleHardwareTorch() {
        val next = !torchOn
        val ok = setHardwareTorch(next)
        if (ok) {
            torchOn = next
            styleFlashButton()
        } else {
            Toast.makeText(activity, R.string.mini_torch_no_flash, Toast.LENGTH_SHORT).show()
        }
    }

    private fun setHardwareTorch(enable: Boolean): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= 23) {
                val cm = activity.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
                val id = cm.cameraIdList.firstOrNull() ?: return false
                cm.setTorchMode(id, enable)
                true
            } else {
                if (enable) {
                    val cam = legacyCamera ?: Camera.open()
                    legacyCamera = cam
                    val p = cam.parameters
                    p.flashMode = Camera.Parameters.FLASH_MODE_TORCH
                    cam.parameters = p
                    cam.startPreview()
                } else {
                    legacyCamera?.let { cam ->
                        val p = cam.parameters
                        p.flashMode = Camera.Parameters.FLASH_MODE_OFF
                        cam.parameters = p
                        cam.stopPreview()
                        cam.release()
                    }
                    legacyCamera = null
                }
                true
            }
        } catch (_: Throwable) {
            try { legacyCamera?.release() } catch (_: Throwable) {}
            legacyCamera = null
            false
        }
    }

    private fun turnOffTorchAndRestore() {
        if (torchOn) {
            setHardwareTorch(false)
            torchOn = false
            styleFlashButton()
        }
        hideScreenLamp()
    }

    override fun applyInsets(insets: SystemInsets) {
        panelRoot.setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    override fun onBack(): Boolean {
        return if (screenLamp.visibility == View.VISIBLE) {
            hideScreenLamp()
            true
        } else {
            false
        }
    }

    override fun onPauseHost() {
        turnOffTorchAndRestore()
    }

    override fun onRelease() {
        turnOffTorchAndRestore()
    }
}
