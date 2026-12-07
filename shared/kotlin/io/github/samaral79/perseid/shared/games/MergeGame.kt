package io.github.samaral79.perseid.shared.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import io.github.samaral79.perseid.shared.Direction
import kotlin.math.min
import kotlin.math.sin

@SuppressLint("ViewConstructor")
class MergeGame(context: Context, texts: Texts, best: Int, onBest: (Int) -> Unit) : GameView(context, texts, best, onBest) {
    override val ratio = 1f
    private var game = Merge()
    private var slides: List<Merge.Slide> = emptyList()
    private var sliding = 1f // 0 when a move starts, 1 when tiles have arrived
    private var popping = 1f // then merged and new tiles pop
    private var born = -1
    private var waiting: Direction? = null

    private val cell get() = board.width() / Merge.SIZE

    override fun reset() {
        game = Merge()
        slides = emptyList()
        sliding = 1f
        popping = 0f
        born = -1
        waiting = null
    }

    override fun steered(direction: Direction) {
        // Keep one quick press until the tiles have arrived.
        if (sliding < 1f) waiting = direction else move(direction)
    }

    private fun move(direction: Direction) {
        val moved = game.slide(direction)
        if (moved.isEmpty()) {
            shakeBoard(0.25f)
            return
        }
        slides = moved
        sliding = 0f
        popping = 0f
        born = -1
    }

    override fun update(dt: Float) {
        if (sliding >= 1f) {
            popping = min(1f, popping + dt * 6f)
            return
        }
        sliding += dt * 9f
        if (sliding < 1f) return
        sliding = 1f
        score = game.score
        for (slide in slides) if (slide.merges) {
            val big = slide.value * 2
            sparks.burst(centerX(slide.to), centerY(slide.to), color(big), if (big >= 128) 40 else 14, cell * 1.8f, cell * 0.05f)
            if (big >= 256) shakeBoard(0.45f)
        }
        born = game.spawn()
        if (game.stuck) {
            popping = 1f // nothing grows any more once the game is over
            end()
        }
        waiting?.let { waiting = null; if (!game.stuck) move(it) }
    }

    private fun centerX(i: Int) = board.left + (i % Merge.SIZE + 0.5f) * cell
    private fun centerY(i: Int) = board.top + (i / Merge.SIZE + 0.5f) * cell

    override fun drawGame(canvas: Canvas) {
        for (i in 0 until Merge.SIZE * Merge.SIZE) tile(canvas, centerX(i), centerY(i), 0, 1f)
        if (sliding < 1f) {
            val t = 1f - (1f - sliding) * (1f - sliding)
            for (s in slides) {
                val x = centerX(s.from) + (centerX(s.to) - centerX(s.from)) * t
                val y = centerY(s.from) + (centerY(s.to) - centerY(s.from)) * t
                tile(canvas, x, y, s.value, 1f)
            }
            return
        }
        val merged = slides.filter { it.merges }.map { it.to }
        game.cells.forEachIndexed { i, value ->
            if (value == 0) return@forEachIndexed
            val scale = when {
                i == born -> popping
                i in merged -> 1f + 0.18f * sin(popping * 3.1416f)
                else -> 1f
            }
            tile(canvas, centerX(i), centerY(i), value, scale)
        }
    }

    private fun tile(canvas: Canvas, x: Float, y: Float, value: Int, scale: Float) {
        val half = cell * 0.46f * scale
        fill.color = if (value == 0) 0x14FFFFFF else color(value)
        box.set(x - half, y - half, x + half, y + half)
        canvas.drawRoundRect(box, half * 0.25f, half * 0.25f, fill)
        if (value == 0) return
        val label = value.toString()
        text.color = if (value <= 4) 0xFF171A2C.toInt() else Color.WHITE
        text.textSize = half * if (label.length <= 2) 0.9f else 1.9f / label.length + 0.08f
        canvas.drawText(label, x, y + text.textSize * 0.35f, text)
    }

    private fun color(value: Int): Int = COLORS[min(COLORS.size - 1, Integer.numberOfTrailingZeros(value) - 1)]

    private companion object {
        val COLORS = intArrayOf(
            0xFFD6ECFF.toInt(), 0xFFA9CFF7.toInt(), 0xFF5F9DF0.toInt(), 0xFF3F74E0.toInt(),
            0xFF5550D8.toInt(), 0xFF7A45CF.toInt(), 0xFFA83DC0.toInt(), 0xFFD13E9B.toInt(),
            0xFFEB5574.toInt(), 0xFFF27C4E.toInt(), 0xFFF0A93A.toInt(), 0xFF2FB58C.toInt(),
        )
    }
}
