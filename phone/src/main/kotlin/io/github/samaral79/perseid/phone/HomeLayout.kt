package io.github.samaral79.perseid.phone

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import io.github.samaral79.perseid.shared.dp
import kotlin.math.abs

/** Follows the finger to pull the app list up over the home screen and back down. */
class HomeLayout(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    /** 0 on the home screen, 1 with the app list fully open. */
    var progress = 0f
        private set(value) {
            field = value
            onProgress(value)
        }
    var onProgress: (Float) -> Unit = {}

    /** Whether the app list is at its top, so that pulling down should close it. */
    var listAtTop: () -> Boolean = { true }

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var velocity: VelocityTracker? = null
    private var animator: ValueAnimator? = null
    private var dragging = false
    private var startX = 0f
    private var startY = 0f
    private var startProgress = 0f

    fun settle(open: Boolean, animate: Boolean = true) {
        animator?.cancel()
        val target = if (open) 1f else 0f
        if (!animate || progress == target) {
            progress = target
            return
        }
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = 280
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { progress = it.animatedValue as Float }
            start()
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            velocity?.recycle()
            velocity = VelocityTracker.obtain()
            dragging = false
            startX = event.x
            startY = event.y
        }
        velocity?.addMovement(event)
        return super.dispatchTouchEvent(event)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = isDrag(event)

    private fun isDrag(event: MotionEvent): Boolean {
        if (dragging || event.actionMasked != MotionEvent.ACTION_MOVE) return dragging
        val dx = event.x - startX
        val dy = event.y - startY
        val vertical = abs(dy) > slop && abs(dy) > abs(dx)
        if (vertical && (dy < 0 && progress < 1f || dy > 0 && progress > 0f && listAtTop())) {
            animator?.cancel()
            cancelLongPress()
            dragging = true
            startY = event.y
            startProgress = progress
        }
        return dragging
    }

    @SuppressLint("ClickableViewAccessibility") // clicks still go through super
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isDrag(event)) {
            super.onTouchEvent(event)
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE ->
                progress = (startProgress + (startY - event.y) / (height * 0.45f)).coerceIn(0f, 1f)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                velocity?.computeCurrentVelocity(1000)
                val speed = velocity?.yVelocity ?: 0f
                settle(open = if (abs(speed) > dp(500f)) speed < 0 else progress > 0.5f)
            }
        }
        return true
    }
}
