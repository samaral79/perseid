package io.github.samaral79.perseid.shared.games

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** The physics of a brick breaker on a [WIDTH] x [HEIGHT] board, without any drawing. */
class Bricks(private val onBreak: (index: Int) -> Unit = {}, private val onBounce: () -> Unit = {}) {
    val alive = BooleanArray(COLUMNS * ROWS) { true }
    var paddle = WIDTH / 2
        private set
    var x = 0f
        private set
    var y = 0f
        private set
    var vx = 0f
        private set
    var vy = 0f
        private set
    var lives = 3
        private set
    var level = 1
        private set
    var score = 0
        private set

    /** The ball rests on the paddle until it is launched. */
    var resting = true
        private set
    val over get() = lives == 0

    /** -1, 0 or 1. */
    var steering = 0

    fun launch() {
        if (!resting || over) return
        resting = false
        val lean = if (steering == 0) 0.35f else 0.5f * steering
        vx = speed() * sin(lean)
        vy = -speed() * cos(lean)
    }

    fun step(dt: Float) {
        if (over) return
        paddle = (paddle + steering * PADDLE_SPEED * dt).coerceIn(PADDLE / 2, WIDTH - PADDLE / 2)
        if (resting) {
            x = paddle
            y = PADDLE_Y - RADIUS
            return
        }
        // Small steps, so a fast ball cannot pass through a brick.
        val steps = max(1, ceil(hypot(vx, vy) * dt).toInt())
        repeat(steps) { if (!resting && !over) advance(dt / steps) }
    }

    private fun advance(dt: Float) {
        val fromY = y
        x += vx * dt
        y += vy * dt
        if (x < RADIUS && vx < 0 || x > WIDTH - RADIUS && vx > 0) bounce { vx = -vx }
        if (y < RADIUS && vy < 0) bounce { vy = -vy }
        if (vy > 0 && y + RADIUS >= PADDLE_Y && fromY <= PADDLE_Y && abs(x - paddle) <= PADDLE / 2 + RADIUS) {
            // Where it lands decides where it goes: straight up from the middle, flat from the edges.
            val lean = ((x - paddle) / (PADDLE / 2)).coerceIn(-1f, 1f) * (PI / 3).toFloat()
            bounce {
                vx = speed() * sin(lean)
                vy = -speed() * cos(lean)
            }
        }
        val hit = brickAt(x, y)
        if (hit >= 0) {
            if (brickAt(x, fromY) == hit) vx = -vx else vy = -vy
            alive[hit] = false
            score += 10 * level
            onBreak(hit)
            if (alive.none { it }) {
                level++
                alive.fill(true)
                resting = true
            }
        }
        if (y > HEIGHT + RADIUS) {
            lives--
            resting = true
        }
    }

    private inline fun bounce(change: () -> Unit) {
        change()
        onBounce()
    }

    private fun speed() = 62f + 8f * level

    /** The standing brick at this point, or -1. */
    private fun brickAt(px: Float, py: Float): Int {
        val column = (px / BRICK_WIDTH).toInt()
        val row = ((py - TOP) / BRICK_HEIGHT).toInt()
        if (px < 0 || py < TOP || column !in 0 until COLUMNS || row !in 0 until ROWS) return -1
        val index = row * COLUMNS + column
        return if (alive[index]) index else -1
    }

    companion object {
        const val WIDTH = 160f
        const val HEIGHT = 84f
        const val COLUMNS = 10
        const val ROWS = 5
        const val TOP = 8f
        const val BRICK_WIDTH = WIDTH / COLUMNS
        const val BRICK_HEIGHT = 6f
        const val PADDLE = 26f
        const val PADDLE_Y = 77f
        const val RADIUS = 1.6f
        private const val PADDLE_SPEED = 125f
    }
}
