package io.github.samaral79.perseid.shared.games

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A fixed pool of fading particles, so bursts never allocate while a game is running. */
class Sparks(private val capacity: Int = 260) {
    private val x = FloatArray(capacity)
    private val y = FloatArray(capacity)
    private val vx = FloatArray(capacity)
    private val vy = FloatArray(capacity)
    private val life = FloatArray(capacity)
    private val span = FloatArray(capacity)
    private val size = FloatArray(capacity)
    private val color = IntArray(capacity)
    private var next = 0

    fun burst(cx: Float, cy: Float, tint: Int, count: Int, speed: Float, radius: Float) = repeat(count) {
        val angle = Random.nextFloat() * 6.283f
        val push = speed * (0.25f + Random.nextFloat() * 0.75f)
        add(cx, cy, cos(angle) * push, sin(angle) * push, tint, 0.35f + Random.nextFloat() * 0.5f, radius * (0.4f + Random.nextFloat() * 0.6f))
    }

    fun add(cx: Float, cy: Float, dx: Float, dy: Float, tint: Int, seconds: Float, radius: Float) {
        val i = next
        next = (next + 1) % capacity
        x[i] = cx; y[i] = cy; vx[i] = dx; vy[i] = dy
        color[i] = tint; life[i] = seconds; span[i] = seconds; size[i] = radius
    }

    fun update(dt: Float) {
        for (i in 0 until capacity) {
            if (life[i] <= 0f) continue
            life[i] -= dt
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            vx[i] *= 1f - 2.2f * dt
            vy[i] *= 1f - 2.2f * dt
        }
    }

    fun draw(canvas: Canvas, paint: Paint) {
        for (i in 0 until capacity) {
            if (life[i] <= 0f) continue
            val left = life[i] / span[i]
            paint.color = color[i]
            paint.alpha = (left * 255).toInt()
            canvas.drawCircle(x[i], y[i], size[i] * (0.4f + 0.6f * left), paint)
        }
        paint.alpha = 255
    }

    fun clear() = life.fill(0f)
}
