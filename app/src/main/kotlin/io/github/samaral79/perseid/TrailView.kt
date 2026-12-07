package io.github.samaral79.perseid

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import io.github.samaral79.perseid.shared.dp
import kotlin.math.abs

/** Perseid's one flourish: a thin shooting star that travels from the last card to the next. */
class TrailView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        color = context.getColor(R.color.star)
    }
    private var x0 = 0f
    private var y0 = 0f
    private var x1 = 0f
    private var y1 = 0f
    private var bendX = 0f
    private var bendY = 0f
    private var progress = 1f
    private val flight = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 800
        interpolator = LinearInterpolator()
        addUpdateListener {
            progress = it.animatedValue as Float
            invalidate()
        }
    }

    fun fly(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        x0 = fromX; y0 = fromY; x1 = toX; y1 = toY
        // Bow away from the cards: upwards along a row, sideways between rows.
        val alongRow = abs(toX - fromX) >= abs(toY - fromY)
        bendX = (fromX + toX) / 2 + if (alongRow) 0f else dp(56f)
        bendY = (fromY + toY) / 2 - if (alongRow) dp(36f) else 0f
        flight.cancel()
        flight.start()
    }

    override fun onDetachedFromWindow() {
        flight.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (progress >= 1f) return
        // The head arrives early; the tail catches up and fades.
        val head = Ease.getInterpolation((progress / 0.75f).coerceAtMost(1f))
        val tail = Ease.getInterpolation(((progress - 0.3f) / 0.7f).coerceIn(0f, 1f))
        val fade = 1f - progress * progress * progress
        for (i in 0 until SEGMENTS) {
            val a = tail + (head - tail) * i / SEGMENTS
            val b = tail + (head - tail) * (i + 1) / SEGMENTS
            val strength = (i + 1f) / SEGMENTS
            paint.alpha = (255 * strength * strength * fade).toInt()
            paint.strokeWidth = dp(3.5f) * strength
            canvas.drawLine(at(a, x0, bendX, x1), at(a, y0, bendY, y1), at(b, x0, bendX, x1), at(b, y0, bendY, y1), paint)
        }
        val x = at(head, x0, bendX, x1)
        val y = at(head, y0, bendY, y1)
        paint.alpha = (70 * fade).toInt()
        canvas.drawCircle(x, y, dp(7f), paint)
        paint.alpha = (255 * fade).toInt()
        canvas.drawCircle(x, y, dp(2.6f), paint)
    }

    private fun at(t: Float, from: Float, bend: Float, to: Float) =
        (1 - t) * (1 - t) * from + 2 * (1 - t) * t * bend + t * t * to

    private companion object {
        const val SEGMENTS = 18
    }
}
