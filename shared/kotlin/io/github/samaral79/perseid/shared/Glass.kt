package io.github.samaral79.perseid.shared

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout

fun View.dp(value: Float): Float = value * resources.displayMetrics.density
fun View.dp(value: Int): Int = dp(value.toFloat()).toInt()

/** A row that looks like dark frosted glass over the wallpaper behind it. */
class GlassLayout(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    var radius = dp(26f)
        set(value) {
            field = value
            shapeGlass()
            invalidate()
        }
    private val shape = Path()
    private val bounds = RectF()
    private val screen = RectF()
    private val image = Paint(Paint.FILTER_BITMAP_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = 0x2EFFFFFF
    }

    var backdrop: Bitmap? = null
        set(value) {
            field = value
            invalidate()
        }

    var glass = true
        set(value) {
            field = value
            invalidate()
        }

    init {
        setWillNotDraw(false)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        bounds.set(0f, 0f, w.toFloat(), h.toFloat())
        shapeGlass()
    }

    private fun shapeGlass() {
        shape.reset()
        shape.addRoundRect(bounds, radius, radius, Path.Direction.CW)
    }

    override fun onDraw(canvas: Canvas) {
        if (!glass) return
        val parent = parent as View
        canvas.save()
        canvas.clipPath(shape)
        backdrop?.let {
            // Line the blurred copy up with the full-screen wallpaper.
            screen.set(-x, -y, parent.width - x, parent.height - y)
            canvas.drawBitmap(it, null, screen, image)
        }
        canvas.drawColor(0x8C0B0D18.toInt())
        canvas.restore()
        canvas.drawRoundRect(bounds, radius, radius, border)
    }
}
