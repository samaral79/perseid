package io.github.samaral79.perseid.shared.games

import kotlin.math.max
import kotlin.random.Random

/** A comet dodging asteroids on a [WIDTH] x [HEIGHT] board, without any drawing. */
class Flyby(private val random: Random = Random.Default) {
    class Rock(var x: Float, val y: Float, val radius: Float, val spin: Float, var passed: Boolean = false)
    class Star(var x: Float, val y: Float)

    var y = HEIGHT / 2
        private set
    var speedY = 0f
        private set
    val rocks = ArrayDeque<Rock>()
    val stars = ArrayDeque<Star>()
    var score = 0
        private set
    var over = false
        private set

    /** Rise while true, sink while false. */
    var rising = false

    /** The star caught in the last step, if any. */
    var caught: Star? = null
        private set

    private var untilRock = 0.8f
    private var untilStar = 3f
    private var elapsed = 0f

    val speed get() = 48f + minOf(52f, elapsed * 1.1f)

    fun step(dt: Float) {
        caught = null
        if (over) return
        elapsed += dt
        speedY = (speedY + (if (rising) -LIFT else GRAVITY) * dt).coerceIn(-MAX_SPEED, MAX_SPEED)
        y += speedY * dt
        if (y < RADIUS || y > HEIGHT - RADIUS) {
            y = y.coerceIn(RADIUS, HEIGHT - RADIUS)
            speedY = 0f
        }

        untilRock -= dt
        if (untilRock <= 0f) {
            val radius = 4f + random.nextFloat() * 6f
            // Some come straight at the comet, so hiding in a corner does not work.
            val height = if (random.nextInt(100) < AIMED_PERCENT) y else random.nextFloat() * HEIGHT
            rocks += Rock(WIDTH + radius, height, radius, random.nextFloat() * 4f - 2f)
            // The same distance between rocks at any speed, slowly getting tighter.
            untilRock = max(20f, 34f - elapsed * 0.15f) / speed
        }
        untilStar -= dt
        if (untilStar <= 0f) {
            stars += Star(WIDTH + 3f, 8f + random.nextFloat() * (HEIGHT - 16f))
            untilStar = 2.5f + random.nextFloat() * 2f
        }

        for (rock in rocks) {
            rock.x -= speed * dt
            if (!rock.passed && rock.x + rock.radius < X) {
                rock.passed = true
                score++
            }
            if (near(rock.x, rock.y, rock.radius * 0.9f + RADIUS * 0.8f)) over = true
        }
        for (star in stars) {
            star.x -= speed * dt
            if (near(star.x, star.y, 4f + RADIUS)) caught = star
        }
        caught?.let {
            stars.remove(it)
            score += STAR_POINTS
        }
        if (rocks.isNotEmpty() && rocks.first().x < -15f) rocks.removeFirst()
        if (stars.isNotEmpty() && stars.first().x < -5f) stars.removeFirst()
    }

    private fun near(x: Float, y: Float, distance: Float): Boolean {
        val dx = x - X
        val dy = y - this.y
        return dx * dx + dy * dy < distance * distance
    }

    companion object {
        const val WIDTH = 160f
        const val HEIGHT = 84f
        const val X = 34f
        const val RADIUS = 3f
        const val STAR_POINTS = 5
        private const val AIMED_PERCENT = 35
        private const val LIFT = 165f
        private const val GRAVITY = 125f
        private const val MAX_SPEED = 62f
    }
}
