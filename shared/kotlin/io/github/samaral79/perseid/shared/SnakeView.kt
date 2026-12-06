package io.github.samaral79.perseid.shared

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.max
import kotlin.math.min

/** Draws a game of [Snake] as a comet chasing stars, and keeps it moving. */
@SuppressLint("ViewConstructor")
class SnakeView(
    context: Context,
    private val texts: Texts,
    private var best: Int,
    private val onBest: (Int) -> Unit,
) : View(context) {
    class Texts(val start: String, val paused: String, val over: String, val score: String, val best: String)

    private enum class State { READY, PLAYING, PAUSED, OVER }

    private var game: Snake? = null
    private var state = State.READY
    private var cell = 0f
    private val board = RectF()
    private val box = RectF()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val image = Paint(Paint.FILTER_BITMAP_FLAG)

    /** Drawn behind the board, if set. */
    var backdrop: Bitmap? = null
        set(value) {
            field = value
            invalidate()
        }

    private val tick = object : Runnable {
        override fun run() {
            val game = game ?: return
            if (state != State.PLAYING) return
            game.step()
            if (game.over) end(game) else postDelayed(this, delay(game.score))
            invalidate()
        }
    }

    fun turn(direction: Direction) {
        if (state == State.READY || state == State.PAUSED) play()
        if (state == State.PLAYING) game?.turn(direction)
    }

    /** OK or a tap: start, pause, resume or play again. */
    fun press() {
        when (state) {
            State.PLAYING -> pause()
            State.OVER -> {
                game = newGame()
                play()
            }
            else -> play()
        }
        invalidate()
    }

    fun pause() {
        if (state != State.PLAYING) return
        state = State.PAUSED
        removeCallbacks(tick)
        invalidate()
    }

    private fun play() {
        state = State.PLAYING
        removeCallbacks(tick)
        postDelayed(tick, delay(game?.score ?: 0))
    }

    private fun end(game: Snake) {
        state = State.OVER
        if (game.score > best) {
            best = game.score
            onBest(best)
        }
    }

    private fun delay(score: Int) = max(70L, 150L - score * 2L)

    private fun newGame() = Snake((board.width() / cell).toInt(), (board.height() / cell).toInt())

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val side = dp(40f)
        val top = dp(64f)
        cell = min(w - side * 2, h - top - side) / SHORT_SIDE_CELLS
        val columns = ((w - side * 2) / cell).toInt()
        val rows = ((h - top - side) / cell).toInt()
        val left = (w - columns * cell) / 2
        board.set(left, top, left + columns * cell, top + rows * cell)
        game = newGame()
        state = State.READY
    }

    override fun onDraw(canvas: Canvas) {
        val game = game ?: return
        canvas.drawColor(0xFF060812.toInt())
        backdrop?.let {
            box.set(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawBitmap(it, null, box, image)
        }
        fill.color = 0xA6060812.toInt()
        canvas.drawRoundRect(board, dp(14f), dp(14f), fill)

        game.food?.let { drawFood(canvas, it) }
        val last = max(1, game.body.size - 1)
        game.body.asReversed().forEachIndexed { i, part ->
            val head = i / last.toFloat() // 0 at the tail, 1 at the head
            fill.color = blend(TAIL, HEAD, head)
            val inset = cell * (0.22f - 0.16f * head)
            place(part, inset)
            canvas.drawRoundRect(box, cell * 0.35f, cell * 0.35f, fill)
        }

        text.textSize = dp(18f)
        val line = board.top - dp(18f)
        text.textAlign = Paint.Align.LEFT
        canvas.drawText("${texts.score}  ${game.score}", board.left, line, text)
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText("${texts.best}  $best", board.right, line, text)

        val message = when (state) {
            State.READY -> texts.start
            State.PAUSED -> texts.paused
            State.OVER -> texts.over
            State.PLAYING -> return
        }
        fill.color = 0x8C060812.toInt()
        canvas.drawRoundRect(board, dp(14f), dp(14f), fill)
        text.textAlign = Paint.Align.CENTER
        text.textSize = dp(24f)
        // Above the middle row, where the snake starts.
        canvas.drawText(message, board.centerX(), board.top + board.height() * 0.3f, text)
    }

    private fun drawFood(canvas: Canvas, food: Snake.Cell) {
        place(food, 0f)
        fill.color = 0x40FFE9A8
        canvas.drawCircle(box.centerX(), box.centerY(), cell * 0.62f, fill)
        fill.color = 0xFFFFE9A8.toInt()
        canvas.drawCircle(box.centerX(), box.centerY(), cell * 0.3f, fill)
    }

    private fun place(at: Snake.Cell, inset: Float) {
        val x = board.left + at.x * cell
        val y = board.top + at.y * cell
        box.set(x + inset, y + inset, x + cell - inset, y + cell - inset)
    }

    private fun blend(from: Int, to: Int, amount: Float): Int {
        fun channel(pick: (Int) -> Int) = (pick(from) + (pick(to) - pick(from)) * amount).toInt()
        return Color.rgb(channel(Color::red), channel(Color::green), channel(Color::blue))
    }

    private companion object {
        const val SHORT_SIDE_CELLS = 17f
        val TAIL = Color.rgb(74, 58, 158)
        val HEAD = Color.rgb(214, 236, 255)
    }
}
