package io.github.samaral79.perseid

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

fun View.dp(value: Float): Float = value * resources.displayMetrics.density
fun View.dp(value: Int): Int = dp(value.toFloat()).toInt()

/** A row that looks like dark frosted glass over the wallpaper behind it. */
class GlassLayout(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    private val radius = dp(26f)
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

/** One app card. Grows while focused. */
@SuppressLint("ViewConstructor")
class TileView(context: Context, val app: AppEntry, private val names: NameStyle) : LinearLayout(context) {
    private val card = ImageView(context)
    private val label = TextView(context)

    var moving = false
        set(value) {
            field = value
            card.animate().rotation(if (value) -3f else 0f).setDuration(DURATION).start()
        }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        isLongClickable = true
        defaultFocusHighlightEnabled = false
        clipChildren = false
        clipToPadding = false
        contentDescription = app.label

        card.setImageBitmap(app.image)
        card.scaleType = ImageView.ScaleType.CENTER_CROP
        card.elevation = dp(3f)
        card.clipToOutline = true
        card.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) =
                outline.setRoundRect(0, 0, view.width, view.height, dp(13f))
        }
        addView(card, LayoutParams(dp(WIDTH), dp(HEIGHT)))

        label.text = app.label
        label.textSize = 12f
        label.setTextColor(Color.WHITE)
        label.setShadowLayer(6f, 0f, 1f, 0x99000000.toInt())
        label.gravity = Gravity.CENTER
        label.isSingleLine = true
        label.ellipsize = TextUtils.TruncateAt.END
        label.alpha = labelAlpha(focused = false)
        addView(label, LayoutParams(dp(WIDTH), dp(20)).apply { topMargin = dp(8) })
    }

    override fun onFocusChanged(gained: Boolean, direction: Int, previous: android.graphics.Rect?) {
        super.onFocusChanged(gained, direction, previous)
        val scale = if (gained) 1.16f else 1f
        card.animate().scaleX(scale).scaleY(scale).translationZ(if (gained) dp(14f) else 0f)
            .setDuration(DURATION).setInterpolator(DecelerateInterpolator()).start()
        label.animate().alpha(labelAlpha(gained)).setDuration(DURATION).start()
        card.foreground = if (gained) highlight() else null
    }

    private fun labelAlpha(focused: Boolean) = when (names) {
        NameStyle.FOCUSED -> if (focused) 1f else 0f
        NameStyle.ALWAYS -> if (focused) 1f else 0.7f
        NameStyle.NEVER -> 0f
    }

    /** A soft light from above, like a glossy card tilted towards the viewer. */
    private fun highlight() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(0x40FFFFFF, 0x0DFFFFFF, 0x00FFFFFF),
    ).apply {
        cornerRadius = dp(13f)
        setStroke(dp(1), 0x73FFFFFF)
    }

    companion object {
        const val WIDTH = 124
        const val HEIGHT = 70
        private const val DURATION = 180L
    }
}
