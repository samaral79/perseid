package io.github.samaral79.perseid.shared.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import io.github.samaral79.perseid.shared.Direction
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@SuppressLint("ViewConstructor")
class FlybyGame(context: Context, texts: Texts, best: Int, onBest: (Int) -> Unit) : GameView(context, texts, best, onBest) {
    override val ratio = Flyby.WIDTH / Flyby.HEIGHT
    private val unit get() = board.width() / Flyby.WIDTH
    private var game = Flyby()

    // Background stars in three depths: x, y and depth for each.
    private val dust = FloatArray(90 * 3) { Random.nextFloat() }

    override fun reset() {
        game = Flyby()
    }

    override fun hold(direction: Direction, down: Boolean) {
        if (direction == Direction.UP) game.rising = down
    }

    override fun okPressed(): Boolean {
        game.rising = true
        return true
    }

    override fun okReleased() = letGo()

    override fun letGo() {
        game.rising = false
    }

    override fun update(dt: Float) {
        game.step(dt)
        score = game.score
        val x = px(Flyby.X)
        val y = py(game.y)
        repeat(2) {
            sparks.add(
                x - unit * 2, y + (Random.nextFloat() - 0.5f) * unit * 3, -unit * game.speed * 0.9f, -game.speedY * unit * 0.2f,
                if (game.rising) 0xFFFFC46B.toInt() else 0xFF7FB4FF.toInt(), 0.55f, unit * 1.7f,
            )
        }
        game.caught?.let { sparks.burst(px(it.x), py(it.y), GOLD, 24, unit * 40, unit) }
        if (game.over) {
            sparks.burst(x, y, ICE, 60, unit * 70, unit * 1.6f)
            sparks.burst(x, y, 0xFFF27C4E.toInt(), 40, unit * 45, unit * 2f)
            end()
        }
        for (i in dust.indices step 3) {
            dust[i] -= dt * game.speed / Flyby.WIDTH * (0.15f + 0.5f * dust[i + 2])
            if (dust[i] < 0f) dust[i] += 1f
        }
    }

    private fun px(x: Float) = board.left + x * unit
    private fun py(y: Float) = board.top + y * unit

    override fun drawGame(canvas: Canvas) {
        for (i in dust.indices step 3) {
            fill.color = 0xFFFFFFFF.toInt()
            fill.alpha = (40 + 130 * dust[i + 2]).toInt()
            canvas.drawCircle(board.left + dust[i] * board.width(), board.top + dust[i + 1] * board.height(), unit * (0.15f + 0.3f * dust[i + 2]), fill)
        }
        for (star in game.stars) {
            val glow = 1f + 0.2f * sin(time * 6f)
            fill.color = 0x40FFE9A8
            canvas.drawCircle(px(star.x), py(star.y), unit * 4f * glow, fill)
            fill.color = GOLD
            canvas.drawCircle(px(star.x), py(star.y), unit * 2f, fill)
        }
        for (rock in game.rocks) {
            val x = px(rock.x)
            val y = py(rock.y)
            fill.color = 0xFF565A78.toInt()
            canvas.drawCircle(x, y, rock.radius * unit, fill)
            // Craters that turn with the rock.
            fill.color = 0xFF3D405A.toInt()
            for (c in 0..2) {
                val angle = time * rock.spin + c * 2.1f
                canvas.drawCircle(
                    x + cos(angle) * rock.radius * unit * 0.5f, y + sin(angle) * rock.radius * unit * 0.5f,
                    rock.radius * unit * (0.14f + 0.07f * c), fill,
                )
            }
        }
        if (!game.over) {
            fill.color = 0x59D6ECFF
            canvas.drawCircle(px(Flyby.X), py(game.y), unit * Flyby.RADIUS * 1.6f, fill)
            fill.color = ICE
            canvas.drawCircle(px(Flyby.X), py(game.y), unit * Flyby.RADIUS, fill)
        }
    }
}
