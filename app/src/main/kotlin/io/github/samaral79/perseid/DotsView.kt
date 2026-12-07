package io.github.samaral79.perseid

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import io.github.samaral79.perseid.shared.dp

/** Which dock is showing: one star, and quiet dots for the others. */
class DotsView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var count = 1
    private var current = 0

    fun show(count: Int, current: Int) {
        visibility = if (count > 1) VISIBLE else GONE
        this.current = current
        if (count != this.count) {
            this.count = count
            requestLayout()
        }
        invalidate()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) = setMeasuredDimension(dp(6) * count + dp(8) * (count - 1), dp(6))

    override fun onDraw(canvas: Canvas) {
        val radius = height / 2f
        for (i in 0 until count) {
            paint.color = context.getColor(if (i == current) R.color.star else R.color.text_secondary)
            canvas.drawCircle(radius + i * (height + dp(8f)), radius, if (i == current) radius else radius * 0.7f, paint)
        }
    }
}
