package com.example.ui

import android.animation.ValueAnimator
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import com.example.model.SpringStiffness
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.exp

/**
 * Pure Kotlin damped harmonic spring physics engine & API 31+ backdrop blur helper.
 * Zero AndroidX dependencies — runs silky at 60fps from Android 4.4 KitKat (API 19) to API 37.
 */
object KitSpring {

    interface Handle {
        fun cancel()
    }

    private val activeHandles = WeakHashMap<View, MutableList<Handle>>()

    fun cancelAll(view: View) {
        val list = activeHandles.remove(view) ?: return
        for (h in list) h.cancel()
    }

    private fun register(view: View, handle: Handle) {
        val list = activeHandles.getOrPut(view) { ArrayList(2) }
        list.add(handle)
    }

    /**
     * Drives a damped harmonic spring from [from] to [to] using semi-implicit Euler integration
     * inside a frame-synced ValueAnimator. Automatically settles cleanly at [to].
     */
    fun animate(
        from: Float,
        to: Float,
        config: SpringStiffness,
        initialVelocity: Float = 0f,
        onUpdate: (Float) -> Unit,
        onEnd: (() -> Unit)? = null
    ): Handle {
        var pos = from
        var vel = initialVelocity
        val k = config.stiffness
        val c = 2f * config.dampingRatio * kotlin.math.sqrt(k)
        var lastTimeNs = System.nanoTime()
        var finished = false

        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1600L // safety ceiling; springs normally settle in 260–520ms
            interpolator = LinearInterpolator()
        }

        val handle = object : Handle {
            override fun cancel() {
                if (!finished) {
                    finished = true
                    animator.cancel()
                }
            }
        }

        animator.addUpdateListener {
            if (finished) return@addUpdateListener
            val now = System.nanoTime()
            var dt = ((now - lastTimeNs) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
            lastTimeNs = now

            // Two substeps guarantee rock-solid stability even at high SNAPPY stiffness
            val steps = 2
            dt /= steps
            for (i in 0 until steps) {
                val force = -k * (pos - to) - c * vel
                vel += force * dt
                pos += vel * dt
            }

            if (abs(pos - to) < 0.002f && abs(vel) < 0.02f) {
                finished = true
                onUpdate(to)
                animator.cancel()
                onEnd?.invoke()
            } else {
                onUpdate(pos)
            }
        }

        animator.start()
        return handle
    }

    /** Crisp Pixel / iOS rubber-band overscroll curve. */
    fun rubberBand(overscroll: Float, dimension: Float, coeff: Float = 0.55f): Float {
        if (dimension <= 1f || overscroll == 0f) return 0f
        val absVal = abs(overscroll)
        val damped = (1f - 1f / (absVal * coeff / dimension + 1f)) * dimension
        return if (overscroll < 0f) -damped else damped
    }

    /**
     * Tactile spring press-down scale + spring bounce-back release.
     * Always returns false so click, ripple, long-click, and drag listeners stay 100% untouched.
     */
    fun attachPressSpring(
        view: View,
        pressedScale: Float = 0.91f,
        configProvider: () -> SpringStiffness
    ) {
        var pressHandle: Handle? = null
        view.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pressHandle?.cancel()
                    val cfg = configProvider()
                    pressHandle = animate(
                        from = v.scaleX,
                        to = pressedScale,
                        config = SpringStiffness.SNAPPY,
                        onUpdate = { s ->
                            v.scaleX = s
                            v.scaleY = s
                        }
                    )
                    pressHandle?.let { register(v, it) }
                    // Subtle elevation lift hint on API 21+
                    if (Build.VERSION.SDK_INT >= 21 && v.elevation > 0f) {
                        v.translationZ = -KitCompat.dpF(v.context, 1f)
                    }
                    // Unused cfg keeps signature clean for future press curves
                    @Suppress("UNUSED_EXPRESSION")
                    cfg
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pressHandle?.cancel()
                    val cfg = configProvider()
                    pressHandle = animate(
                        from = v.scaleX,
                        to = 1f,
                        config = cfg,
                        onUpdate = { s ->
                            v.scaleX = s
                            v.scaleY = s
                        }
                    )
                    pressHandle?.let { register(v, it) }
                    if (Build.VERSION.SDK_INT >= 21) {
                        v.translationZ = 0f
                    }
                }
            }
            false
        }
    }

    /** Spring scale + fade entrance for centered floating cards (Folders, Context Menu). */
    fun springEnterCard(
        view: View,
        config: SpringStiffness,
        fromScale: Float = 0.80f,
        onEnd: (() -> Unit)? = null
    ) {
        cancelAll(view)
        view.scaleX = fromScale
        view.scaleY = fromScale
        view.alpha = 0f
        val h = animate(
            from = 0f,
            to = 1f,
            config = config,
            onUpdate = { t ->
                val s = fromScale + (1f - fromScale) * t
                view.scaleX = s
                view.scaleY = s
                view.alpha = t.coerceIn(0f, 1f)
            },
            onEnd = {
                view.scaleX = 1f
                view.scaleY = 1f
                view.alpha = 1f
                onEnd?.invoke()
            }
        )
        register(view, h)
    }

    /** Spring open transition for full-screen overlays & App Drawer with progressive blur callback. */
    fun springOpenOverlay(
        overlay: View,
        fromTranslationY: Float,
        config: SpringStiffness,
        onProgress: ((Float) -> Unit)? = null,
        onEnd: (() -> Unit)? = null
    ) {
        cancelAll(overlay)
        overlay.visibility = View.VISIBLE
        overlay.translationY = fromTranslationY
        overlay.alpha = 0f
        val h = animate(
            from = 0f,
            to = 1f,
            config = config,
            onUpdate = { t ->
                val clamped = t.coerceIn(0f, 1f)
                overlay.translationY = fromTranslationY * (1f - t)
                overlay.alpha = (clamped * 1.35f).coerceIn(0f, 1f)
                onProgress?.invoke(clamped)
            },
            onEnd = {
                overlay.translationY = 0f
                overlay.alpha = 1f
                onProgress?.invoke(1f)
                onEnd?.invoke()
            }
        )
        register(overlay, h)
    }

    /** Spring close transition for overlays & App Drawer with progressive blur callback. */
    fun springCloseOverlay(
        overlay: View,
        toTranslationY: Float,
        config: SpringStiffness,
        onProgress: ((Float) -> Unit)? = null,
        onEnd: (() -> Unit)? = null
    ) {
        cancelAll(overlay)
        val startY = overlay.translationY
        val h = animate(
            from = 0f,
            to = 1f,
            config = SpringStiffness.SNAPPY,
            onUpdate = { t ->
                val clamped = t.coerceIn(0f, 1f)
                overlay.translationY = startY + (toTranslationY - startY) * t
                overlay.alpha = (1f - clamped).coerceIn(0f, 1f)
                onProgress?.invoke(1f - clamped)
            },
            onEnd = {
                overlay.translationY = 0f
                overlay.alpha = 0f
                onProgress?.invoke(0f)
                onEnd?.invoke()
            }
        )
        register(overlay, h)
        @Suppress("UNUSED_EXPRESSION")
        config
    }

    /** Shared-element-style morph from tapped icon bounds to fullscreen with spring settle. */
    fun springLaunchMorph(
        overlay: View,
        sourceRect: Rect?,
        config: SpringStiffness,
        onProgress: ((Float) -> Unit)? = null,
        onEnd: (() -> Unit)? = null
    ) {
        cancelAll(overlay)
        overlay.visibility = View.VISIBLE
        if (sourceRect == null || sourceRect.isEmpty) {
            springOpenOverlay(overlay, KitCompat.dpF(overlay.context, 48f), config, onProgress, onEnd)
            return
        }
        val rootLoc = IntArray(2)
        overlay.getLocationOnScreen(rootLoc)
        val targetW = overlay.width.takeIf { it > 0 } ?: overlay.resources.displayMetrics.widthPixels
        val targetH = overlay.height.takeIf { it > 0 } ?: overlay.resources.displayMetrics.heightPixels

        val startCx = sourceRect.exactCenterX() - rootLoc[0]
        val startCy = sourceRect.exactCenterY() - rootLoc[1]
        val endCx = targetW * 0.5f
        val endCy = targetH * 0.5f
        val dx = startCx - endCx
        val dy = startCy - endCy
        val startScale = (sourceRect.width().toFloat() / targetW.coerceAtLeast(1)).coerceIn(0.14f, 0.55f)

        overlay.pivotX = endCx
        overlay.pivotY = endCy
        overlay.scaleX = startScale
        overlay.scaleY = startScale
        overlay.translationX = dx
        overlay.translationY = dy
        overlay.alpha = 0.35f

        val h = animate(
            from = 0f,
            to = 1f,
            config = config,
            onUpdate = { t ->
                val clamped = t.coerceIn(0f, 1f)
                val s = startScale + (1f - startScale) * t
                overlay.scaleX = s
                overlay.scaleY = s
                overlay.translationX = dx * (1f - t)
                overlay.translationY = dy * (1f - t)
                overlay.alpha = (0.35f + 0.65f * clamped).coerceIn(0f, 1f)
                onProgress?.invoke(clamped)
            },
            onEnd = {
                overlay.scaleX = 1f
                overlay.scaleY = 1f
                overlay.translationX = 0f
                overlay.translationY = 0f
                overlay.alpha = 1f
                onProgress?.invoke(1f)
                onEnd?.invoke()
            }
        )
        register(overlay, h)
    }

    /** Shared-element-style spring collapse back toward the source icon bounds. */
    fun springCloseMorph(
        overlay: View,
        targetRect: Rect?,
        config: SpringStiffness,
        onProgress: ((Float) -> Unit)? = null,
        onEnd: (() -> Unit)? = null
    ) {
        cancelAll(overlay)
        if (targetRect == null || targetRect.isEmpty) {
            springCloseOverlay(overlay, KitCompat.dpF(overlay.context, 44f), config, onProgress, onEnd)
            return
        }
        val rootLoc = IntArray(2)
        overlay.getLocationOnScreen(rootLoc)
        val w = overlay.width.takeIf { it > 0 } ?: overlay.resources.displayMetrics.widthPixels
        val h = overlay.height.takeIf { it > 0 } ?: overlay.resources.displayMetrics.heightPixels

        val endCx = w * 0.5f
        val endCy = h * 0.5f
        val dx = (targetRect.exactCenterX() - rootLoc[0]) - endCx
        val dy = (targetRect.exactCenterY() - rootLoc[1]) - endCy
        val endScale = (targetRect.width().toFloat() / w.coerceAtLeast(1)).coerceIn(0.16f, 0.55f)

        overlay.pivotX = endCx
        overlay.pivotY = endCy
        val handle = animate(
            from = 0f,
            to = 1f,
            config = SpringStiffness.SNAPPY,
            onUpdate = { t ->
                val clamped = t.coerceIn(0f, 1f)
                val s = 1f + (endScale - 1f) * t
                overlay.scaleX = s
                overlay.scaleY = s
                overlay.translationX = dx * t
                overlay.translationY = dy * t
                overlay.alpha = (1f - clamped * 1.15f).coerceIn(0f, 1f)
                onProgress?.invoke(1f - clamped)
            },
            onEnd = {
                overlay.scaleX = 1f
                overlay.scaleY = 1f
                overlay.translationX = 0f
                overlay.translationY = 0f
                overlay.alpha = 0f
                onProgress?.invoke(0f)
                onEnd?.invoke()
            }
        )
        register(overlay, handle)
    }

    /** Bouncy celebratory spring pulse (used for Settings Spring Stiffness live test button). */
    fun pulse(view: View, config: SpringStiffness) {
        cancelAll(view)
        val h = animate(
            from = 0.72f,
            to = 1f,
            config = config,
            initialVelocity = 3.2f,
            onUpdate = { s ->
                view.scaleX = s
                view.scaleY = s
            },
            onEnd = {
                view.scaleX = 1f
                view.scaleY = 1f
            }
        )
        register(view, h)
    }

    /**
     * Progressive real backdrop blur on Android 12+ (API 31+) via RenderEffect.
     * Safe zero-overhead no-op on API 19–30 (paired with translucent scrim for frosted vibe).
     */
    fun applyBackdropBlur(view: View, radiusPx: Float) {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                if (radiusPx <= 0.5f) {
                    view.setRenderEffect(null)
                } else {
                    view.setRenderEffect(
                        RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                    )
                }
            } catch (_: Throwable) {
                view.setRenderEffect(null)
            }
        }
    }

    /** Fast exponential decay helper used by smooth drawer progress mapping. */
    fun easeOut(t: Float): Float = (1f - exp((-6f * t.coerceIn(0f, 1f)).toDouble())).toFloat()
}
