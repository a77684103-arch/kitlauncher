package com.example.ime

import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import com.example.MainActivity
import com.example.data.LauncherPrefs

/**
 * Lightweight system InputMethodService ("KitKeyboard") built into KitLauncher.
 * Works on Android 4.4 KitKat (API 19) right up to Android 16+ (API 37) and syncs
 * automatically with KitLauncher's active color theme and Dark/AMOLED/Light mode.
 */
class KitKeyboardService : InputMethodService(), KitKeyboardView.Listener {

    private lateinit var prefs: LauncherPrefs
    private var keyboardView: KitKeyboardView? = null
    private var currentEditorInfo: EditorInfo? = null

    override fun onCreate() {
        super.onCreate()
        prefs = LauncherPrefs(this)
    }

    override fun onCreateInputView(): View {
        val view = KitKeyboardView(this, prefs, this)
        if (Build.VERSION.SDK_INT >= 20) {
            view.setOnApplyWindowInsetsListener { _, insets ->
                val bottom = if (Build.VERSION.SDK_INT >= 30) {
                    insets.getInsets(WindowInsets.Type.navigationBars()).bottom
                } else {
                    @Suppress("DEPRECATION")
                    insets.systemWindowInsetBottom
                }
                view.setBottomInset(bottom)
                insets
            }
        }
        keyboardView = view
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        currentEditorInfo = info
        val shouldCap = shouldAutoCapitalize(info)
        keyboardView?.prepareForInput(info, shouldCap)
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onFinishInputView(finishingInput: Boolean) {
        keyboardView?.stopRepeating()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        keyboardView?.stopRepeating()
        super.onDestroy()
    }

    private fun shouldAutoCapitalize(info: EditorInfo?): Boolean {
        val ic = currentInputConnection ?: return false
        val inputType = info?.inputType ?: 0
        if (inputType == 0) return false
        val caps = try {
            ic.getCursorCapsMode(inputType)
        } catch (_: Throwable) {
            0
        }
        return caps != 0
    }

    override fun onCommitText(text: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(text, 1)
        if (text == "." || text == "!" || text == "?" || text == " ") {
            keyboardView?.setAutoShift(shouldAutoCapitalize(currentEditorInfo))
        }
    }

    override fun onBackspace() {
        val ic = currentInputConnection ?: return
        val selected = try {
            ic.getSelectedText(0)
        } catch (_: Throwable) {
            null
        }
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
        keyboardView?.setAutoShift(shouldAutoCapitalize(currentEditorInfo))
    }

    override fun onEnter() {
        val ic = currentInputConnection ?: return
        val info = currentEditorInfo
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0

        if (!noEnterAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    @Suppress("DEPRECATION")
    override fun onFeedback() {
        if (prefs.kbVibrate) {
            try {
                val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (vib != null && vib.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= 26) {
                        vib.vibrate(VibrationEffect.createOneShot(12L, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        vib.vibrate(12L)
                    }
                }
            } catch (_: Throwable) {
            }
        }
        if (prefs.kbSound) {
            try {
                val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                am?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, -1f)
            } catch (_: Throwable) {
            }
        }
    }

    override fun onHideKeyboard() {
        keyboardView?.stopRepeating()
        requestHideSelf(0)
    }

    override fun onOpenLauncherSettings() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
        } catch (_: Throwable) {
        }
    }
}
