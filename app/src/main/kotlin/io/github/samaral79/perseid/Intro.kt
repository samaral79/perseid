package io.github.samaral79.perseid

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.samaral79.perseid.shared.dp

enum class IntroStep { TITLE, MOVE, APPS, RETURN, MOTION, HOME_BUTTON }

/** Which steps the introduction has, and where it is. */
class Intro(needsHomeButton: Boolean) {
    private val steps = IntroStep.entries.filter { it != IntroStep.HOME_BUTTON || needsHomeButton }
    private var index = 0

    /** Null once it is over. */
    val step: IntroStep? get() = steps.getOrNull(index)

    /** The title does not count as a step. */
    val number get() = index - 1
    val count get() = steps.size - 1

    fun next() {
        index++
    }

    companion object {
        /** Only for someone who has just installed Perseid: an update changes the second time. */
        fun isNew(introSeen: Boolean, installed: Long, updated: Long) = !introSeen && installed == updated

        fun isNew(context: Context, prefs: Prefs): Boolean {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            return isNew(prefs.introSeen, info.firstInstallTime, info.lastUpdateTime)
        }

        fun create() = Intro(needsHomeButton = Build.MANUFACTURER == "Amazon" && !HomeButtonService.enabled)
    }
}

/** Explains one step at a time over the real home screen, which stays usable underneath. */
@SuppressLint("ViewConstructor")
class IntroView(context: Context) : FrameLayout(context) {
    private val title = TitleView(context)
    private val subtitle = text(16f, R.color.text_secondary, R.string.intro_subtitle)
    private val start = LinearLayout(context)
    private val panel = LinearLayout(context)

    init {
        addView(title, LayoutParams(MATCH_PARENT, dp(150), Gravity.CENTER).apply { bottomMargin = dp(56) })
        addView(subtitle, LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER).apply { topMargin = dp(48) })
        start.gravity = Gravity.CENTER_VERTICAL
        start.addView(keycap(R.string.key_ok))
        start.addView(text(14f, R.color.text_secondary, R.string.intro_start), margin(start = 12))
        addView(start, LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply { bottomMargin = dp(72) })
        subtitle.alpha = 0f
        start.alpha = 0f

        panel.orientation = LinearLayout.VERTICAL
        panel.gravity = Gravity.CENTER_HORIZONTAL
        panel.setBackgroundResource(R.drawable.menu_background)
        panel.setPadding(dp(32), dp(24), dp(32), dp(20))
        panel.visibility = GONE
        addView(panel, LayoutParams(dp(460), WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.TOP))
    }

    fun showTitle() = title.play {
        subtitle.animate().alpha(1f).setDuration(600).start()
        start.animate().alpha(1f).setStartDelay(500).setDuration(600).start()
    }

    fun show(step: IntroStep, intro: Intro, motion: Motion) {
        title.stop()
        listOf(title, subtitle, start).forEach { it.animate().alpha(0f).setStartDelay(0).setDuration(250).start() }
        panel.removeAllViews()
        val keys = LinearLayout(context).apply { gravity = Gravity.CENTER }
        when (step) {
            IntroStep.TITLE -> return
            IntroStep.MOVE -> {
                keys.addView(keycap(icon = R.drawable.ic_chevron_right, turned = 180f))
                keys.addView(keycap(icon = R.drawable.ic_chevron_right), margin(start = 8))
                fill(keys, R.string.intro_move, R.string.intro_move_more)
            }
            IntroStep.APPS -> {
                keys.addView(keycap(icon = R.drawable.ic_chevron_down))
                fill(keys, R.string.intro_apps, R.string.intro_apps_more)
            }
            IntroStep.RETURN -> {
                keys.addView(keycap(R.string.key_back))
                fill(keys, R.string.intro_return, R.string.intro_return_more)
            }
            IntroStep.MOTION -> {
                Motion.entries.forEachIndexed { i, option ->
                    keys.addView(choice(option, option == motion), margin(start = if (i == 0) 0 else 8))
                }
                fill(keys, R.string.intro_motion, R.string.intro_motion_more)
            }
            IntroStep.HOME_BUTTON -> {
                keys.addView(keycap(R.string.key_home))
                fill(keys, R.string.intro_home, R.string.intro_home_more)
            }
        }
        val footer = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        footer.addView(DotsView(context, null).apply { show(intro.count, intro.number) })
        footer.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        footer.addView(text(12f, R.color.text_secondary, hint(step)))
        panel.addView(footer, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(20) })

        // Out of the way: over the sky normally, below the apps while the grid is open.
        panel.layoutParams = (panel.layoutParams as LayoutParams).apply {
            val low = step == IntroStep.RETURN
            gravity = Gravity.CENTER_HORIZONTAL or if (low) Gravity.BOTTOM else Gravity.TOP
            topMargin = dp(88)
            bottomMargin = dp(24)
        }
        if (panel.visibility != VISIBLE || step != shown) {
            panel.visibility = VISIBLE
            panel.alpha = 0f
            panel.translationY = dp(12f)
            panel.animate().alpha(1f).translationY(0f).setStartDelay(200).setDuration(360).setInterpolator(Ease).start()
        }
        shown = step
    }

    private var shown: IntroStep? = null

    private fun hint(step: IntroStep) = when (step) {
        IntroStep.MOTION -> R.string.intro_ok_next
        IntroStep.HOME_BUTTON -> R.string.intro_ok_done
        IntroStep.RETURN -> R.string.intro_try
        else -> R.string.intro_back_skips
    }

    private fun fill(keys: View, heading: Int, more: Int) {
        panel.addView(keys)
        panel.addView(text(20f, R.color.text_primary, heading), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(16) })
        panel.addView(text(14f, R.color.text_secondary, more), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(8) })
    }

    private fun margin(start: Int) = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(start) }

    private fun text(size: Float, color: Int, content: Int) = TextView(context).apply {
        setText(content)
        textSize = size
        gravity = Gravity.CENTER
        setTextColor(context.getColor(color))
        setLineSpacing(dp(3f), 1f)
    }

    /** A button of the remote. */
    private fun keycap(label: Int = 0, icon: Int = 0, turned: Float = 0f): View = FrameLayout(context).apply {
        background = GradientDrawable().apply {
            setColor(context.getColor(R.color.ink_raised))
            setStroke(dp(1), 0x33EEF0F5)
            cornerRadius = dp(8f)
        }
        minimumWidth = dp(40)
        minimumHeight = dp(36)
        setPadding(dp(12), 0, dp(12), 0)
        if (icon != 0) {
            addView(ImageView(context).apply { setImageResource(icon); rotation = turned }, LayoutParams(dp(18), dp(18), Gravity.CENTER))
        } else {
            addView(text(14f, R.color.text_primary, label), LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
        }
    }

    private fun choice(option: Motion, chosen: Boolean) = text(
        15f, if (chosen) R.color.ink_deep else R.color.text_primary,
        when (option) {
            Motion.CALM -> R.string.motion_calm
            Motion.FULL -> R.string.motion_full
            Motion.OFF -> R.string.off
        },
    ).apply {
        background = GradientDrawable().apply {
            setColor(context.getColor(if (chosen) R.color.text_primary else R.color.ink_raised))
            cornerRadius = dp(8f)
        }
        minWidth = dp(96)
        setPadding(dp(16), dp(10), dp(16), dp(10))
    }

    /** A shooting star crosses the sky and leaves the name behind. */
    private class TitleView(context: Context) : View(context) {
        private val name = context.getString(R.string.app_name)
        private val ink = context.getColor(R.color.text_primary)
        private val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textSize = dp(84f)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        private val star = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = context.getColor(R.color.star)
            strokeCap = Paint.Cap.ROUND
        }
        private val reveal = LinearGradient(0f, 0f, 1f, 0f, ink, ink and 0x00FFFFFF, Shader.TileMode.CLAMP)
        private val place = Matrix()
        private var progress = 0f
        private var flight: ValueAnimator? = null

        fun play(then: () -> Unit) {
            flight = ValueAnimator.ofFloat(0f, 1f).apply {
                startDelay = 900
                duration = 2200
                interpolator = LinearInterpolator()
                var told = false
                addUpdateListener {
                    progress = it.animatedValue as Float
                    if (progress > 0.75f && !told) {
                        told = true
                        then()
                    }
                    invalidate()
                }
                start()
            }
        }

        /** Keeps it from announcing the title after the user has moved on. */
        fun stop() {
            flight?.cancel()
        }

        override fun onDetachedFromWindow() {
            flight?.cancel()
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            if (progress <= 0f) return
            val half = letters.measureText(name) / 2
            val from = width / 2f - half - dp(260f)
            val to = width / 2f + half + dp(420f)
            val head = from + (to - from) * progress
            if (progress < 1f) {
                val soft = dp(150f)
                place.setScale(soft, 1f)
                place.postTranslate(head - soft, 0f)
                reveal.setLocalMatrix(place)
                letters.shader = reveal
            } else {
                letters.shader = null
            }
            canvas.drawText(name, width / 2f, height / 2f + letters.textSize * 0.35f, letters)
            if (progress >= 1f) return

            val fade = (4f * (1f - progress)).coerceAtMost(1f)
            fun y(x: Float) = height * (0.12f + 0.62f * (x - from) / (to - from))
            val length = dp(230f)
            for (i in 0 until TAIL) {
                val a = head - length * i / TAIL
                val b = head - length * (i + 1) / TAIL
                val strength = 1f - i / TAIL.toFloat()
                star.alpha = (255 * strength * strength * fade).toInt()
                star.strokeWidth = dp(4f) * strength
                canvas.drawLine(a, y(a), b, y(b), star)
            }
            star.alpha = (60 * fade).toInt()
            canvas.drawCircle(head, y(head), dp(14f), star)
            star.alpha = (255 * fade).toInt()
            canvas.drawCircle(head, y(head), dp(3.5f), star)
        }

        private companion object {
            const val TAIL = 24
        }
    }
}
