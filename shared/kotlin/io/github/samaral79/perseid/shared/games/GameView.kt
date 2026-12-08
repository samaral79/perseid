package io.github.samaral79.perseid.shared.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import io.github.samaral79.perseid.shared.Direction
import io.github.samaral79.perseid.shared.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** What every game shares: the board, score, messages, pausing, effects and the frame loop. */
@SuppressLint("ViewConstructor")
abstract class GameView(
    context: Context,
    private val texts: Texts,
    private var best: Int,
    private val onBest: (Int) -> Unit,
) : View(context) {
    class Texts(
        val start: String,
        val paused: String,
        val over: String,
        val newBest: String,
        val score: String,
        val best: String,
    )

    private enum class State { READY, PLAYING, PAUSED, OVER }

    protected val board = RectF()
    protected val box = RectF()
    protected val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    protected val sparks = Sparks()

    /** Seconds since the game opened, for effects. */
    protected var time = 0f
        private set
    protected var score = 0
        set(value) {
            if (value > field) scorePop = 1f
            field = value
        }

    private var state = State.READY
    private var endedAt = 0f
    private var beaten = false
    private var bestBefore = best
    private var scorePop = 0f
    private var shake = 0f
    private var lastFrame = 0L
    private var running = false
    private val clip = Path()
    private val image = Paint(Paint.FILTER_BITMAP_FLAG)

    /** Drawn behind the board, if set. */
    var backdrop: Bitmap? = null

    /** Width of the board divided by its height. */
    protected abstract val ratio: Float

    /** How far down the board messages are shown, from 0 to 1. */
    protected open val messageAt = 0.3f

    /** Starts over. [board] already has its final size. */
    protected abstract fun reset()
    protected abstract fun update(dt: Float)
    protected abstract fun drawGame(canvas: Canvas)

    protected open fun steered(direction: Direction) = Unit

    /** An arrow went down or up. */
    open fun hold(direction: Direction, down: Boolean) = Unit

    /** OK during play. Returns false to let it pause the game. */
    protected open fun okPressed(): Boolean = false
    open fun okReleased() = Unit

    protected fun shakeBoard(strength: Float) {
        shake = max(shake, strength)
    }

    protected fun end() {
        state = State.OVER
        endedAt = time
        shakeBoard(1f)
        beaten = score > bestBefore
        saveBest()
        if (beaten) {
            val colors = intArrayOf(GOLD, ICE, 0xFFFF7AB6.toInt(), 0xFF8C7BFF.toInt())
            repeat(8) {
                sparks.burst(
                    board.left + board.width() * (0.1f + 0.1f * it), board.top + board.height() * 0.3f,
                    colors[it % colors.size], 22, board.width() * 0.35f, dp(5f),
                )
            }
        }
    }

    fun steer(direction: Direction) {
        if (state == State.READY || state == State.PAUSED) state = State.PLAYING
        if (state == State.PLAYING) steered(direction)
    }

    fun ok() {
        when (state) {
            State.PLAYING -> if (!okPressed()) pause()
            // A moment's rest, so that the last press of a lost game does not skip the result.
            State.OVER -> if (time - endedAt > 0.7f) {
                restart()
                play()
            }
            State.READY, State.PAUSED -> play()
        }
    }

    /** The press that starts a game counts in it too. */
    private fun play() {
        state = State.PLAYING
        okPressed()
    }

    fun pause() {
        saveBest()
        letGo()
        if (state == State.PLAYING) state = State.PAUSED
    }

    fun togglePause() {
        if (state == State.PLAYING) {
            pause()
        } else {
            ok()
            letGo() // Play/Pause is not a button that games react to
        }
    }

    /** Forgets held buttons, because their release may go to another app. */
    protected open fun letGo() = Unit

    private fun saveBest() {
        if (score <= best) return
        best = score
        onBest(best)
    }

    private fun restart() {
        sparks.clear()
        score = 0
        beaten = false
        bestBefore = best
        reset()
        state = State.READY
    }

    private val frame = object : Runnable {
        override fun run() {
            if (!running) return
            val now = System.nanoTime()
            val dt = min(0.05f, (now - lastFrame) / 1e9f)
            lastFrame = now
            time += dt
            if (state == State.PLAYING) update(dt)
            sparks.update(dt)
            scorePop = max(0f, scorePop - dt * 4f)
            shake = max(0f, shake - dt * 3f)
            invalidate()
            postOnAnimation(this)
        }
    }

    override fun onVisibilityAggregated(visible: Boolean) {
        super.onVisibilityAggregated(visible)
        removeCallbacks(frame)
        running = visible
        if (visible) {
            lastFrame = System.nanoTime()
            postOnAnimation(frame)
        } else {
            pause()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val top = dp(62f)
        val room = RectF(dp(40f), top, w - dp(40f), h - dp(28f))
        val height = min(room.height(), room.width() / ratio)
        val width = height * ratio
        board.set(room.centerX() - width / 2, room.centerY() - height / 2, room.centerX() + width / 2, room.centerY() + height / 2)
        clip.reset()
        clip.addRoundRect(board, dp(16f), dp(16f), Path.Direction.CW)
        restart()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xFF060812.toInt())
        backdrop?.let {
            box.set(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawBitmap(it, null, box, image)
        }
        canvas.save()
        val wobble = shake * shake * dp(9f)
        canvas.translate(sin(time * 71f) * wobble, sin(time * 93f) * wobble)
        fill.color = 0xB3060812.toInt()
        canvas.drawRoundRect(board, dp(16f), dp(16f), fill)
        canvas.save()
        canvas.clipPath(clip)
        drawGame(canvas)
        sparks.draw(canvas, fill)
        canvas.restore()
        drawHud(canvas)
        drawMessage(canvas)
        canvas.restore()
    }

    private fun drawHud(canvas: Canvas) {
        val line = board.top - dp(16f)
        text.color = mix(Color.WHITE, GOLD, scorePop)
        text.textSize = dp(18f) * (1f + 0.45f * scorePop)
        text.textAlign = Paint.Align.LEFT
        canvas.drawText("${texts.score}  $score", board.left, line, text)
        text.color = Color.WHITE
        text.textSize = dp(18f)
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText("${texts.best}  ${max(best, score)}", board.right, line, text)
        text.textAlign = Paint.Align.CENTER
    }

    private fun drawMessage(canvas: Canvas) {
        val message = when (state) {
            State.PLAYING -> return
            State.READY -> texts.start
            State.PAUSED -> texts.paused
            State.OVER -> texts.over
        }
        fill.color = 0x8C060812.toInt()
        canvas.drawRoundRect(board, dp(16f), dp(16f), fill)
        val y = board.top + board.height() * messageAt
        text.textSize = dp(24f) * (1f + 0.03f * sin(time * 3f))
        text.color = Color.WHITE
        canvas.drawText(message, board.centerX(), y, text)
        if (state == State.OVER && beaten) {
            text.color = GOLD
            text.textSize = dp(30f) * (1f + 0.08f * abs(sin(time * 4f)))
            canvas.drawText(texts.newBest, board.centerX(), y - dp(44f), text)
        }
    }

    companion object {
        const val GOLD = 0xFFFFE9A8.toInt()
        const val ICE = 0xFFD6ECFF.toInt()

        fun mix(from: Int, to: Int, amount: Float): Int {
            fun channel(pick: (Int) -> Int) = (pick(from) + (pick(to) - pick(from)) * amount.coerceIn(0f, 1f)).toInt()
            return Color.rgb(channel(Color::red), channel(Color::green), channel(Color::blue))
        }
    }
}
