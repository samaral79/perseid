package io.github.samaral79.perseid.shared.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import io.github.samaral79.perseid.shared.Direction

@SuppressLint("ViewConstructor")
class BricksGame(context: Context, texts: Texts, best: Int, onBest: (Int) -> Unit) : GameView(context, texts, best, onBest) {
    override val ratio = Bricks.WIDTH / Bricks.HEIGHT
    private val unit get() = board.width() / Bricks.WIDTH
    private var game = newGame()
    private var lives = 3
    private var squash = 0f

    private fun newGame() = Bricks(
        onBreak = { i ->
            val row = i / Bricks.COLUMNS
            sparks.burst(
                board.left + (i % Bricks.COLUMNS + 0.5f) * Bricks.BRICK_WIDTH * unit,
                board.top + (Bricks.TOP + (row + 0.5f) * Bricks.BRICK_HEIGHT) * unit,
                COLORS[row], 16, unit * 45, unit * 0.9f,
            )
            shakeBoard(0.22f)
        },
        onBounce = { squash = 1f },
    )

    override fun reset() {
        game = newGame()
        lives = game.lives
        game.step(0f)
    }

    override fun steered(direction: Direction) {
        if (direction == Direction.UP) game.launch()
    }

    override fun hold(direction: Direction, down: Boolean) {
        val side = direction.dx
        if (side == 0) return
        if (down) game.steering = side else if (game.steering == side) game.steering = 0
    }

    override fun letGo() {
        game.steering = 0
    }

    override fun okPressed(): Boolean {
        if (!game.resting) return false
        game.launch()
        return true
    }

    override fun update(dt: Float) {
        game.step(dt)
        squash = maxOf(0f, squash - dt * 6f)
        score = game.score
        if (!game.resting) sparks.add(px(game.x), py(game.y), 0f, 0f, 0xFF7FB4FF.toInt(), 0.3f, unit * 1.3f)
        if (game.lives < lives) {
            lives = game.lives
            shakeBoard(0.8f)
            if (game.over) end()
        }
    }

    private fun px(x: Float) = board.left + x * unit
    private fun py(y: Float) = board.top + y * unit

    override fun drawGame(canvas: Canvas) {
        for (i in game.alive.indices) {
            if (!game.alive[i]) continue
            val left = px(i % Bricks.COLUMNS * Bricks.BRICK_WIDTH)
            val top = py(Bricks.TOP + i / Bricks.COLUMNS * Bricks.BRICK_HEIGHT)
            fill.color = COLORS[i / Bricks.COLUMNS]
            box.set(left + unit * 0.5f, top + unit * 0.5f, left + (Bricks.BRICK_WIDTH - 0.5f) * unit, top + (Bricks.BRICK_HEIGHT - 0.5f) * unit)
            canvas.drawRoundRect(box, unit * 1.3f, unit * 1.3f, fill)
        }
        val wide = Bricks.PADDLE / 2 * unit * (1f + 0.06f * squash)
        fill.color = ICE
        box.set(px(game.paddle) - wide, py(Bricks.PADDLE_Y) + unit * squash, px(game.paddle) + wide, py(Bricks.PADDLE_Y + 2.6f))
        canvas.drawRoundRect(box, unit * 1.3f, unit * 1.3f, fill)
        fill.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(px(game.x), py(game.y), unit * Bricks.RADIUS, fill)
        fill.color = 0xFFEB5574.toInt()
        repeat(game.lives) { canvas.drawCircle(board.left + unit * (4f + it * 4f), board.bottom - unit * 2.4f, unit, fill) }
    }

    private companion object {
        val COLORS = intArrayOf(
            0xFFEB5574.toInt(), 0xFFF0A93A.toInt(), 0xFF2FB58C.toInt(), 0xFF3F74E0.toInt(), 0xFF8A55E0.toInt(),
        )
    }
}
