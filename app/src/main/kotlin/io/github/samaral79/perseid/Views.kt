package io.github.samaral79.perseid

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.samaral79.perseid.shared.dp
import io.github.samaral79.perseid.shared.games.GameView

/** How cards look and move, read once for a whole screen of them. */
class TileStyle(prefs: Prefs) {
    val names = prefs.names
    val size = prefs.cardSize
    val shape = prefs.cardShape
    val accent = prefs.accent
    val motion = prefs.motion
}

/** One app card. Springs up, tilts, glows and shines while focused. */
@SuppressLint("ViewConstructor")
class TileView(context: Context, val app: AppEntry, private val style: TileStyle) : LinearLayout(context) {
    private val stage = FrameLayout(context)
    private val glow = ImageView(context)
    private val card = ImageView(context)
    private val label = TextView(context)
    private val color = style.accent.color ?: app.color
    private val full = style.motion == Motion.FULL
    private val shine = Shine(
        dp(style.shape.radius), dp(1f), if (full) GameView.mix(color, Color.WHITE, 0.45f) else 0x66EEF0F5,
    )

    /** Runs only while focused and visible. */
    private val loops = mutableListOf<ValueAnimator>()
    private var wiggle: ValueAnimator? = null
    private var shown = false

    /** -1 or 1 when focus arrives from the left or right, so the card tilts as if pushed. */
    var pushedFrom = 0

    var moving = false
        set(value) {
            field = value
            wiggle?.cancel()
            wiggle = null
            if (value && full) {
                wiggle = ObjectAnimator.ofFloat(card, ROTATION, -2.6f, 2.6f).apply {
                    duration = 120
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    start()
                }
            } else {
                card.animate().rotation(if (value) -3f else 0f).setDuration(time(180)).start()
            }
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

        val width = dp(style.size.width)
        val height = dp(style.size.height)
        stage.clipChildren = false
        glow.setImageBitmap(glowShape(width, height, dp(GLOW), dp(style.shape.radius)))
        glow.setColorFilter(color)
        glow.alpha = 0f
        stage.addView(glow, FrameLayout.LayoutParams(width + dp(GLOW) * 2, height + dp(GLOW) * 2, Gravity.CENTER))

        card.setImageBitmap(app.image)
        card.scaleType = ImageView.ScaleType.CENTER_CROP
        card.elevation = dp(3f)
        card.cameraDistance = 9000f * resources.displayMetrics.density
        card.clipToOutline = true
        card.foreground = shine
        card.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) =
                outline.setRoundRect(0, 0, view.width, view.height, dp(style.shape.radius))
        }
        stage.addView(card, FrameLayout.LayoutParams(width, height, Gravity.CENTER))
        addView(stage, LayoutParams(width, height))

        label.text = app.label
        label.textSize = 12f
        label.setTextColor(context.getColor(R.color.text_primary))
        label.setShadowLayer(6f, 0f, 1f, 0x99000000.toInt())
        label.gravity = Gravity.CENTER
        label.isSingleLine = true
        label.ellipsize = TextUtils.TruncateAt.END
        label.alpha = labelAlpha(focused = false)
        // Without names the dock does not keep an empty line for them.
        if (style.names != NameStyle.NEVER) addView(label, LayoutParams(width, dp(20)).apply { topMargin = dp(8) })
    }

    private fun time(normal: Long) = if (style.motion == Motion.OFF) 0L else normal

    override fun onFocusChanged(gained: Boolean, direction: Int, previous: Rect?) {
        super.onFocusChanged(gained, direction, previous)
        settle(gained)
        if (gained && full && pushedFrom != 0) {
            card.rotationY = -24f * pushedFrom
            card.translationX = -dp(10f) * pushedFrom
        }
        pushedFrom = 0
        card.animate().rotationY(0f).translationX(0f)
        label.animate().alpha(labelAlpha(gained)).setDuration(time(180)).start()
        shine.focused = gained
        updateLoops()
    }

    /** Moves the card to its resting size for being focused or not. */
    private fun settle(focused: Boolean) {
        val scale = if (!focused) 1f else if (full) 1.2f else 1.12f
        card.animate().scaleX(scale).scaleY(scale).translationZ(if (focused) dp(14f) else 0f).alpha(1f)
            .setDuration(time(if (full && focused) 380 else 180))
            .setInterpolator(if (full && focused) OvershootInterpolator(2.6f) else Ease)
            .start()
        glow.animate().scaleX(scale).scaleY(scale).alpha(if (focused) 1f else 0f).setDuration(time(220)).start()
        z = if (focused) 1f else 0f // above its neighbours
    }

    override fun setPressed(pressed: Boolean) {
        val changed = pressed != isPressed
        super.setPressed(pressed)
        if (!changed || !isFocused || style.motion == Motion.OFF) return
        val pushed = if (full) 1.06f else 1.09f
        if (pressed) card.animate().scaleX(pushed).scaleY(pushed).setDuration(90).start() else settle(true)
    }

    /** Flies in from below, or from [fromX] pixels to the side. When calm it only fades and rises a little. */
    fun enter(delay: Long, fromX: Float = 0f) {
        if (style.motion == Motion.OFF) return
        if (!full) {
            alpha = 0f
            translationY = dp(12f)
            animate().alpha(1f).translationY(0f).setStartDelay(minOf(delay, 240L)).setDuration(320).setInterpolator(Ease).start()
            return
        }
        alpha = 0f
        translationX = fromX
        translationY = if (fromX == 0f) dp(46f) else 0f
        scaleX = 0.7f
        scaleY = 0.7f
        rotationX = if (fromX == 0f) -35f else 0f
        animate().alpha(1f).translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).rotationX(0f)
            .setStartDelay(delay).setDuration(460).setInterpolator(OvershootInterpolator(1.4f)).start()
    }

    /** A little hop, for waving when there is nothing else to do. */
    fun hop(delay: Long) {
        if (!full) return
        animate().cancel()
        // Also finishes an entrance that was still under way.
        animate().alpha(1f).scaleX(1f).scaleY(1f).rotationX(0f).translationX(0f).translationY(-dp(16f)).setStartDelay(delay).setDuration(150).setInterpolator(DecelerateInterpolator())
            .withEndAction {
                animate().translationY(0f).setStartDelay(0).setDuration(380).setInterpolator(OvershootInterpolator(3f)).start()
            }.start()
    }

    /** Bursts towards the viewer while its app opens. */
    fun launch() {
        if (!full) return
        card.animate().scaleX(1.9f).scaleY(1.9f).alpha(0f).setDuration(260).setInterpolator(DecelerateInterpolator()).start()
        glow.animate().scaleX(2.3f).scaleY(2.3f).alpha(0f).setDuration(300).start()
    }

    /** Undoes [launch] once we are back. */
    fun restore() = settle(isFocused)

    private fun labelAlpha(focused: Boolean) = when (style.names) {
        NameStyle.FOCUSED -> if (focused) 1f else 0f
        NameStyle.ALWAYS -> if (focused) 1f else 0.7f
        NameStyle.NEVER -> 0f
    }

    override fun onVisibilityAggregated(visible: Boolean) {
        super.onVisibilityAggregated(visible)
        shown = visible
        // Endless animations keep the processor busy even behind another app.
        if (!visible) {
            wiggle?.cancel()
            wiggle = null
        }
        updateLoops()
    }

    private fun updateLoops() {
        loops.forEach { it.cancel() }
        loops.clear()
        if (!isFocused || !shown || !full) {
            shine.sweep = -1f
            return
        }
        loops += ObjectAnimator.ofFloat(glow, ALPHA, 1f, 0.55f).apply {
            duration = 1300
            startDelay = 400
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
        }
        // The light crosses in the first third, then rests.
        loops += ValueAnimator.ofFloat(0f, 3f).apply {
            duration = 2700
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { shine.sweep = it.animatedValue as Float }
        }
        loops.forEach { it.start() }
    }

    /** A thin bright edge and a band of light that crosses the card. */
    private class Shine(private val radius: Float, private val edge: Float, tint: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = edge * 2
            color = tint
        }
        private val box = RectF()
        private val place = Matrix()
        private val band = LinearGradient(
            0f, 0f, 1f, 0.35f, intArrayOf(0x00FFFFFF, 0x73FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP,
        )

        var focused = false
            set(value) {
                field = value
                invalidateSelf()
            }

        /** 0 to 1 while the light crosses; anything else hides it. */
        var sweep = -1f
            set(value) {
                val visible = value in 0f..1f || field in 0f..1f
                field = value
                if (visible) invalidateSelf()
            }

        override fun draw(canvas: Canvas) {
            if (!focused) return
            box.set(bounds)
            if (sweep in 0f..1f) {
                val width = box.width() * 0.45f
                place.setScale(width, width)
                place.postTranslate(box.left - width + (box.width() + width) * sweep, box.top)
                band.setLocalMatrix(place)
                paint.shader = band
                canvas.drawRect(box, paint)
            }
            box.inset(edge / 2, edge / 2)
            canvas.drawRoundRect(box, radius, radius, line)
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(filter: ColorFilter?) = Unit

        @Deprecated("Required by Drawable")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    companion object {
        private const val GLOW = 48
        private var glowKey = 0
        private var glowBitmap: Bitmap? = null

        /** One soft rounded rectangle shared by all cards, coloured by each of them. */
        private fun glowShape(width: Int, height: Int, spread: Int, radius: Float): Bitmap {
            val key = (width * 31 + height) * 31 + radius.toInt()
            glowBitmap?.let { if (key == glowKey) return it }
            val shape = Bitmap.createBitmap(width + spread * 2, height + spread * 2, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(shape)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            // Real light falls off fast and then lingers: a wide faint layer under a tight bright one.
            for ((reach, strength) in listOf(0.62f to 130, 0.26f to 235)) {
                paint.color = Color.argb(strength, 255, 255, 255)
                paint.maskFilter = BlurMaskFilter(spread * reach, BlurMaskFilter.Blur.NORMAL)
                val edge = spread * 0.86f
                canvas.drawRoundRect(edge, edge, shape.width - edge, shape.height - edge, radius, radius, paint)
            }
            glowKey = key
            glowBitmap = shape
            return shape
        }
    }
}
