package io.github.samaral79.perseid.shared.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import io.github.samaral79.perseid.shared.Direction
import kotlin.math.max
import kotlin.math.sin

/** A comet that gets longer with every star it catches. */
@SuppressLint("ViewConstructor")
class SnakeGame(context: Context, texts: Texts, best: Int, onBest: (Int) -> Unit) : GameView(context, texts, best, onBest) {
    override val ratio = COLUMNS / ROWS.toFloat()
    private val cell get() = board.width() / COLUMNS
    private var game = Snake(COLUMNS, ROWS)
    private var before: List<Snake.Cell> = emptyList()
    private var waited = 0f

    override fun reset() {
        game = Snake(COLUMNS, ROWS)
        before = game.body.toList()
        waited = 0f
    }

    override fun steered(direction: Direction) = game.turn(direction)

    private fun stepTime() = max(0.07f, 0.15f - game.score * 0.002f)

    override fun update(dt: Float) {
        waited += dt
        if (waited < stepTime()) return
        waited -= stepTime()
        before = game.body.toList()
        val food = game.food
        game.step()
        if (game.score > score) {
            score = game.score
            if (food != null) sparks.burst(centerX(food.x.toFloat()), centerY(food.y.toFloat()), GOLD, 26, cell * 9, cell * 0.2f)
        }
        if (game.over) {
            before = game.body.toList()
            game.body.forEach { sparks.burst(centerX(it.x.toFloat()), centerY(it.y.toFloat()), ICE, 5, cell * 7, cell * 0.2f) }
            end()
        }
    }

    private fun centerX(x: Float) = board.left + (x + 0.5f) * cell
    private fun centerY(y: Float) = board.top + (y + 0.5f) * cell

    override fun drawGame(canvas: Canvas) {
        game.food?.let {
            val pulse = 1f + 0.18f * sin(time * 5f)
            fill.color = 0x40FFE9A8
            canvas.drawCircle(centerX(it.x.toFloat()), centerY(it.y.toFloat()), cell * 0.62f * pulse, fill)
            fill.color = GOLD
            canvas.drawCircle(centerX(it.x.toFloat()), centerY(it.y.toFloat()), cell * 0.3f, fill)
        }
        // Glide between cells instead of jumping.
        val t = (waited / stepTime()).coerceIn(0f, 1f)
        val last = max(1, game.body.size - 1)
        for (i in game.body.indices.reversed()) {
            val to = game.body[i]
            val from = before.getOrElse(i) { to }
            val x = centerX(from.x + (to.x - from.x) * t)
            val y = centerY(from.y + (to.y - from.y) * t)
            val head = 1f - i / last.toFloat()
            val half = cell * (0.3f + 0.2f * head)
            fill.color = mix(TAIL, ICE, head)
            box.set(x - half, y - half, x + half, y + half)
            canvas.drawRoundRect(box, half * 0.75f, half * 0.75f, fill)
        }
    }

    private companion object {
        const val COLUMNS = 30
        const val ROWS = 15
        const val TAIL = 0xFF4A3A9E.toInt()
    }
}
