package com.example.ui

import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Scroller
import kotlin.math.abs

/**
 * Lightweight 2-page horizontal workspace pager with Scroller + VelocityTracker.
 * Also detects vertical swipe-up gestures to smoothly summon the App Drawer.
 * Zero ViewPager/AndroidX dependency — works identically on API 19 through API 37.
 */
class HomePagerView(context: Context) : ViewGroup(context) {

    private val scroller = Scroller(context, DecelerateInterpolator(1.6f))
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity * 2
    private var velocityTracker: VelocityTracker? = null

    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var draggingHorizontal = false
    private var triggeredVerticalOpen = false

    var currentPage: Int = 0
        private set

    var onPageChanged: ((Int) -> Unit)? = null
    var onSwipeUp: (() -> Unit)? = null
    var onSwipeDown: (() -> Unit)? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val childWSpec = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
        val childHSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
        for (i in 0 until childCount) {
            getChildAt(i).measure(childWSpec, childHSpec)
        }
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val width = r - l
        val height = b - t
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val left = i * width
            child.layout(left, 0, left + width, height)
        }
        if (changed) {
            scrollTo(currentPage * width, 0)
        }
    }

    fun snapToPage(page: Int, animate: Boolean = true) {
        if (childCount == 0) return
        val clamped = page.coerceIn(0, childCount - 1)
        val changed = clamped != currentPage
        currentPage = clamped
        val targetX = clamped * width
        if (animate && width > 0) {
            val dx = targetX - scrollX
            scroller.startScroll(scrollX, 0, dx, 0, 260)
            invalidate()
        } else {
            if (!scroller.isFinished) scroller.abortAnimation()
            scrollTo(targetX, 0)
        }
        if (changed) {
            onPageChanged?.invoke(clamped)
        }
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.currX, 0)
            postInvalidate()
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                lastX = ev.x
                draggingHorizontal = false
                triggeredVerticalOpen = false
                if (!scroller.isFinished) scroller.abortAnimation()
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(ev.x - downX)
                val dy = ev.y - downY
                if (dx > touchSlop && dx > abs(dy) * 1.15f) {
                    draggingHorizontal = true
                    return true
                }
                if (abs(dy) > touchSlop * 2.2f && abs(dy) > dx * 1.6f) {
                    return true
                }
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain()
        }
        velocityTracker?.addMovement(ev)

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                lastX = ev.x
                triggeredVerticalOpen = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dxTotal = ev.x - downX
                val dyTotal = ev.y - downY

                if (!draggingHorizontal && !triggeredVerticalOpen) {
                    if (abs(dxTotal) > touchSlop && abs(dxTotal) > abs(dyTotal) * 1.15f) {
                        draggingHorizontal = true
                    } else if (dyTotal < -touchSlop * 3.5f && abs(dyTotal) > abs(dxTotal) * 1.4f) {
                        triggeredVerticalOpen = true
                        onSwipeUp?.invoke()
                        return true
                    } else if (dyTotal > touchSlop * 4.5f && abs(dyTotal) > abs(dxTotal) * 1.6f) {
                        triggeredVerticalOpen = true
                        onSwipeDown?.invoke()
                        return true
                    }
                }

                if (draggingHorizontal && width > 0) {
                    val deltaX = (lastX - ev.x).toInt()
                    val maxScroll = (childCount - 1).coerceAtLeast(0) * width
                    val nextScroll = (scrollX + deltaX).coerceIn(0, maxScroll)
                    scrollTo(nextScroll, 0)
                    lastX = ev.x
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (draggingHorizontal && width > 0) {
                    val vt = velocityTracker
                    vt?.computeCurrentVelocity(1000)
                    val vx = vt?.xVelocity ?: 0f
                    val targetPage = when {
                        vx < -minFlingVelocity -> currentPage + 1
                        vx > minFlingVelocity -> currentPage - 1
                        else -> (scrollX + width / 2) / width
                    }
                    snapToPage(targetPage, animate = true)
                }
                draggingHorizontal = false
                triggeredVerticalOpen = false
                velocityTracker?.recycle()
                velocityTracker = null
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        velocityTracker?.recycle()
        velocityTracker = null
    }
}
