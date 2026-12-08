package io.github.samaral79.perseid.terminal

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import io.github.samaral79.perseid.R
import io.github.samaral79.perseid.shared.dp

/** Draws the lines of a [Screen] that fit, the newest at the bottom unless scrolled. */
@SuppressLint("ViewConstructor")
class ScreenView(context: Context, private val onColumns: (Int) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, resources.displayMetrics)
    }
    private val cell = paint.measureText("M")
    private val lineHeight = paint.fontMetrics.run { descent - ascent } * 1.08f
    private val palette = intArrayOf(context.getColor(R.color.text_primary)) + COLORS
    private val rows get() = maxOf(1, (height / lineHeight).toInt())
    private var sized = false

    /** How many lines up from the newest. */
    private var scrolled = 0

    var screen: Screen? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (sized || w == 0) return
        sized = true // only the height changes later, when the keyboard opens
        onColumns(maxOf(20, (w / cell).toInt()))
    }

    /** New output brings the newest lines back into view. */
    fun refresh() {
        scrolled = 0
        invalidate()
    }

    fun scroll(pages: Int) {
        val most = maxOf(0, (screen ?: return).lines.size - rows)
        scrolled = (scrolled + pages * maxOf(1, rows - 2)).coerceIn(0, most)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val lines = screen?.lines ?: return
        // The last line is usually the empty one that the next output will go to.
        val end = lines.size - scrolled - if (scrolled == 0 && lines.last().length == 0) 1 else 0
        val start = maxOf(0, end - rows)
        for (i in start until end) {
            val line = lines[i]
            val y = (i - start) * lineHeight - paint.fontMetrics.ascent
            var from = 0
            while (from < line.length) {
                var to = from + 1
                while (to < line.length && line.colors[to] == line.colors[from]) to++
                paint.color = palette[line.colors[from].toInt()]
                canvas.drawText(line.text, from, to - from, from * cell, y, paint)
                from = to
            }
        }
        if (scrolled > 0) {
            paint.color = palette[4]
            canvas.drawRect(width - dp(2f), 0f, width.toFloat(), height.toFloat(), paint)
        }
    }

    private companion object {
        /** Black, red, green, yellow, blue, magenta, cyan and white, then the bright ones. */
        val COLORS = intArrayOf(
            0xFF5A6172.toInt(), 0xFFEB5574.toInt(), 0xFF3FC79A.toInt(), 0xFFFFE9A8.toInt(),
            0xFF6C9BF5.toInt(), 0xFFB08CF5.toInt(), 0xFF7FD0E8.toInt(), 0xFFEEF0F5.toInt(),
            0xFF7C8496.toInt(), 0xFFFF7A93.toInt(), 0xFF6BE3B8.toInt(), 0xFFFFF3CC.toInt(),
            0xFF94B8FF.toInt(), 0xFFCBB0FF.toInt(), 0xFFA8E6F7.toInt(), 0xFFFFFFFF.toInt(),
        )
    }
}
