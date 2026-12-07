package io.github.samaral79.perseid.shared

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin
import kotlin.random.Random

enum class SkyEffect { METEORS, SNOW, RAIN, FIREFLIES, OFF }

/** Weather over the wallpaper. Stops completely while it cannot be seen. */
class SkyView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var effect = SkyEffect.OFF
        set(value) {
            if (field == value) return
            field = value
            scatter()
            restart()
        }

    /** Set while something opaque covers the sky. */
    var covered = false
        set(value) {
            if (field == value) return
            field = value
            restart()
        }

    /** Called with the time in seconds on every frame. */
    var onFrame: (Float) -> Unit = {}

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val x = FloatArray(MAX)
    private val y = FloatArray(MAX)
    private val depth = FloatArray(MAX) // 0 far away, 1 close by
    private val phase = FloatArray(MAX)
    private var time = 0f
    private var last = 0L
    private var shown = false

    private class Meteor(var x: Float, var y: Float, val dx: Float, val dy: Float, val size: Float, var age: Float = 0f)

    private val meteors = ArrayDeque<Meteor>()
    private var untilMeteor = 1.5f

    private val frame = object : Runnable {
        override fun run() {
            val now = System.nanoTime()
            val dt = ((now - last) / 1e9f).coerceAtMost(0.1f)
            last = now
            time += dt
            move(dt)
            onFrame(time)
            invalidate()
            postDelayed(this, FRAME_MS)
        }
    }

    private fun restart() {
        removeCallbacks(frame)
        if (shown && !covered && effect != SkyEffect.OFF) {
            last = System.nanoTime()
            post(frame)
        }
        invalidate()
    }

    override fun onVisibilityAggregated(visible: Boolean) {
        super.onVisibilityAggregated(visible)
        shown = visible
        restart()
    }

    private fun scatter() {
        for (i in 0 until MAX) {
            x[i] = Random.nextFloat()
            y[i] = Random.nextFloat()
            depth[i] = Random.nextFloat()
            phase[i] = Random.nextFloat() * 6.283f
        }
        meteors.clear()
    }

    private fun count() = when (effect) {
        SkyEffect.METEORS -> 46
        SkyEffect.SNOW -> 120
        SkyEffect.RAIN -> 130
        SkyEffect.FIREFLIES -> 30
        SkyEffect.OFF -> 0
    }

    private fun move(dt: Float) {
        when (effect) {
            SkyEffect.METEORS -> moveMeteors(dt)
            SkyEffect.SNOW -> for (i in 0 until count()) {
                y[i] += dt * (0.03f + 0.09f * depth[i])
                x[i] += dt * 0.02f * sin(time * 0.8f + phase[i])
                wrap(i)
            }
            SkyEffect.RAIN -> for (i in 0 until count()) {
                y[i] += dt * (0.9f + 0.9f * depth[i])
                x[i] -= dt * (0.06f + 0.06f * depth[i])
                wrap(i)
            }
            SkyEffect.FIREFLIES -> for (i in 0 until count()) {
                x[i] += dt * 0.025f * sin(time * 0.5f + phase[i])
                y[i] += dt * 0.03f * sin(time * 0.37f + phase[i] * 2f)
                wrap(i)
            }
            SkyEffect.OFF -> Unit
        }
    }

    private fun wrap(i: Int) {
        if (y[i] > 1.05f) {
            y[i] = -0.05f
            x[i] = Random.nextFloat() * 1.1f
        }
        if (x[i] < -0.05f) x[i] = 1.05f else if (x[i] > 1.1f) x[i] = -0.04f
    }

    private fun moveMeteors(dt: Float) {
        untilMeteor -= dt
        if (untilMeteor <= 0f) {
            // Usually one at a time, now and then a small shower.
            repeat(if (Random.nextInt(5) == 0) 4 else 1) {
                val speed = 0.55f + Random.nextFloat() * 0.5f
                meteors += Meteor(
                    Random.nextFloat() * 0.8f - 0.05f, Random.nextFloat() * 0.3f - 0.05f,
                    speed, speed * (0.45f + Random.nextFloat() * 0.25f), 0.6f + Random.nextFloat() * 0.7f, -Random.nextFloat() * 0.5f,
                )
            }
            untilMeteor = 2.5f + Random.nextFloat() * 5f
        }
        for (m in meteors) {
            m.age += dt
            if (m.age > 0f) {
                m.x += m.dx * dt
                m.y += m.dy * dt
            }
        }
        while (meteors.isNotEmpty() && meteors.first().age > METEOR_LIFE) meteors.removeFirst()
    }

    override fun onDraw(canvas: Canvas) {
        if (covered) return
        val w = width.toFloat()
        val h = height.toFloat()
        for (i in 0 until count()) {
            val px = x[i] * w
            val near = depth[i]
            paint.color = 0xFFFFFFFF.toInt()
            when (effect) {
                SkyEffect.METEORS -> {
                    // Twinkling stars, only where there is sky.
                    paint.alpha = (110 + 110 * sin(time * (1f + 2f * near) + phase[i])).toInt().coerceIn(0, 255)
                    canvas.drawCircle(px, y[i] * h * 0.6f, dp(0.5f + 0.9f * near), paint)
                }
                SkyEffect.SNOW -> {
                    paint.alpha = (90 + 150 * near).toInt()
                    canvas.drawCircle(px, y[i] * h, dp(1f + 2.2f * near), paint)
                }
                SkyEffect.RAIN -> {
                    paint.color = 0xFFBBD7FF.toInt()
                    paint.alpha = (40 + 90 * near).toInt()
                    paint.strokeWidth = dp(0.6f + 0.8f * near)
                    val length = dp(9f + 14f * near)
                    canvas.drawLine(px, y[i] * h, px + length * 0.12f, y[i] * h - length, paint)
                }
                SkyEffect.FIREFLIES -> {
                    val glow = (0.5f + 0.5f * sin(time * (0.9f + near) + phase[i])).let { it * it }
                    paint.color = 0xFFFFE28A.toInt()
                    paint.alpha = (50 * glow).toInt()
                    canvas.drawCircle(px, y[i] * h, dp(7f + 5f * near), paint)
                    paint.alpha = (230 * glow).toInt()
                    canvas.drawCircle(px, y[i] * h, dp(1.3f + 1.2f * near), paint)
                }
                SkyEffect.OFF -> Unit
            }
        }
        for (m in meteors) if (m.age > 0f) drawMeteor(canvas, m, w, h)
    }

    private fun drawMeteor(canvas: Canvas, m: Meteor, w: Float, h: Float) {
        val strength = sin(m.age / METEOR_LIFE * 3.1416f).coerceAtLeast(0f)
        paint.color = 0xFFDCEBFF.toInt()
        for (s in 0 until TAIL) {
            val from = s / TAIL.toFloat() * 0.16f
            val to = (s + 1) / TAIL.toFloat() * 0.16f
            val fade = 1f - s / TAIL.toFloat()
            paint.alpha = (255 * strength * fade * fade).toInt()
            paint.strokeWidth = dp(2.6f) * m.size * fade
            canvas.drawLine((m.x - m.dx * from) * w, (m.y - m.dy * from) * h, (m.x - m.dx * to) * w, (m.y - m.dy * to) * h, paint)
        }
        paint.alpha = (70 * strength).toInt()
        canvas.drawCircle(m.x * w, m.y * h, dp(6f) * m.size, paint)
    }

    private companion object {
        const val MAX = 130
        const val FRAME_MS = 33L // enough for weather, and half the work of 60 frames
        const val METEOR_LIFE = 1.1f
        const val TAIL = 14
    }
}
