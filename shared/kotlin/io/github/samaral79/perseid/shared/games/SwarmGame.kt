package io.github.samaral79.perseid.shared.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import io.github.samaral79.perseid.shared.Direction
import kotlin.math.ceil
import kotlin.math.sin
import kotlin.random.Random

@SuppressLint("ViewConstructor")
class SwarmGame(context: Context, texts: Texts, best: Int, onBest: (Int) -> Unit) : GameView(context, texts, best, onBest) {
    override val ratio = Swarm.WIDTH / Swarm.HEIGHT
    override val messageAt = 0.64f // between the swarm and the shields
    private val unit get() = board.width() / Swarm.WIDTH
    private var game: Swarm = newGame()
    private var wave = 1
    private var waveShown = 0f

    // Drawn once per size: two steps for each row.
    private var aliens = emptyList<Bitmap>()
    private val dust = FloatArray(60 * 3) { Random.nextFloat() }

    private fun newGame() = Swarm(events = object : Swarm.Events {
        override fun alienHit(x: Float, y: Float, row: Int) {
            sparks.burst(px(x), py(y), COLORS[row], 18, unit * 45, unit * 0.9f)
            shakeBoard(0.2f)
        }

        override fun shieldHit(x: Float, y: Float) = sparks.burst(px(x), py(y), SHIELD, 5, unit * 18, unit * 0.6f)

        override fun cometHit(x: Float, y: Float) {
            sparks.burst(px(x), py(y), GOLD, 40, unit * 60, unit)
            shakeBoard(0.4f)
        }

        override fun shipHit() {
            sparks.burst(px(game.ship), py(Swarm.SHIP_Y), ICE, 40, unit * 60, unit * 1.3f)
            sparks.burst(px(game.ship), py(Swarm.SHIP_Y), 0xFFF27C4E.toInt(), 30, unit * 40, unit * 1.6f)
            shakeBoard(0.9f)
        }
    })

    override fun reset() {
        game = newGame()
        wave = 1
        waveShown = 0f
        val pixel = unit * Swarm.ALIEN / SPRITE
        if (aliens.firstOrNull()?.width != ceil(pixel * SPRITE).toInt()) aliens = COLORS.indices.flatMap { row ->
            SPRITES[KINDS[row]].map { sprite(it, COLORS[row], pixel) }
        }
    }

    private fun sprite(rows: List<String>, color: Int, pixel: Float): Bitmap {
        val bitmap = Bitmap.createBitmap(ceil(pixel * SPRITE).toInt(), ceil(pixel * rows.size).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        fill.color = color
        // No smoothing, or thin lines would show between the pixels.
        fill.isAntiAlias = false
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, c -> if (c == '#') canvas.drawRect(x * pixel, y * pixel, (x + 1) * pixel, (y + 1) * pixel, fill) }
        }
        fill.isAntiAlias = true
        return bitmap
    }

    override fun hold(direction: Direction, down: Boolean) {
        val side = direction.dx
        if (side == 0) {
            if (direction == Direction.UP) game.firing = down
            return
        }
        if (down) game.steering = side else if (game.steering == side) game.steering = 0
    }

    override fun okPressed(): Boolean {
        game.firing = true
        return true
    }

    override fun okReleased() {
        game.firing = false
    }

    override fun letGo() {
        game.steering = 0
        game.firing = false
    }

    override fun update(dt: Float) {
        game.step(dt)
        score = game.score
        waveShown = maxOf(0f, waveShown - dt)
        if (game.wave != wave) {
            wave = game.wave
            waveShown = 1.6f
        }
        game.comet?.let {
            sparks.add(px(it) - unit * 2, py(Swarm.COMET_Y) + (Random.nextFloat() - 0.5f) * unit * 2, -unit * 14, 0f, GOLD, 0.6f, unit * 1.2f)
        }
        if (game.over) end()
    }

    private fun px(x: Float) = board.left + x * unit
    private fun py(y: Float) = board.top + y * unit

    override fun drawGame(canvas: Canvas) {
        for (i in dust.indices step 3) {
            fill.color = 0xFFFFFFFF.toInt()
            fill.alpha = (30 + 90 * dust[i + 2] * (0.7f + 0.3f * sin(time * 2f + i))).toInt()
            canvas.drawCircle(board.left + dust[i] * board.width(), board.top + dust[i + 1] * board.height(), unit * (0.15f + 0.25f * dust[i + 2]), fill)
        }
        fill.color = 0xFFFFFFFF.toInt()
        val step = (game.marched / 3f).toInt() % 2
        for (i in game.alive.indices) {
            if (!game.alive[i]) continue
            val image = aliens[i / Swarm.COLUMNS * 2 + step]
            canvas.drawBitmap(image, px(game.alienX(i)) - image.width / 2f, py(game.alienY(i)) - image.height / 2f, fill)
        }
        fill.color = SHIELD
        fill.isAntiAlias = false // or thin lines would show between the blocks
        for (i in game.shields.indices) {
            if (!game.shields[i]) continue
            val x = px(Swarm.shieldX(i))
            val y = py(Swarm.shieldY(i))
            canvas.drawRect(x, y, x + Swarm.BLOCK * unit, y + Swarm.BLOCK * unit, fill)
        }
        fill.isAntiAlias = true
        game.comet?.let {
            fill.color = 0x40FFE9A8
            canvas.drawCircle(px(it), py(Swarm.COMET_Y), unit * 3.4f, fill)
            fill.color = GOLD
            canvas.drawCircle(px(it), py(Swarm.COMET_Y), unit * 1.8f, fill)
        }
        for (shot in game.shots) bolt(canvas, shot, ICE)
        for (bomb in game.bombs) bolt(canvas, bomb, 0xFFFF7A6B.toInt())
        // Blinks while nothing can hurt it.
        if (!game.over && (game.safe == 0f || (game.safe * 8).toInt() % 2 == 0)) drawShip(canvas, px(game.ship), py(Swarm.SHIP_Y), 1f)
        repeat(game.lives) { drawShip(canvas, board.left + unit * (6f + it * 6f), board.bottom - unit * 2.2f, 0.4f) }
        if (waveShown > 0f) {
            text.color = GOLD
            text.alpha = (255 * minOf(1f, waveShown)).toInt()
            text.textSize = unit * 9f
            canvas.drawText("$wave", board.centerX(), py(56f), text)
        }
    }

    private fun bolt(canvas: Canvas, shot: Swarm.Shot, color: Int) {
        fill.color = color
        box.set(px(shot.x - 0.4f), py(shot.y - 1.6f), px(shot.x + 0.4f), py(shot.y + 1.6f))
        canvas.drawRoundRect(box, unit * 0.4f, unit * 0.4f, fill)
    }

    private fun drawShip(canvas: Canvas, x: Float, y: Float, scale: Float) {
        val u = unit * scale
        fill.color = ICE
        box.set(x - 5 * u, y, x + 5 * u, y + 3 * u)
        canvas.drawRoundRect(box, u, u, fill)
        box.set(x - 2.4f * u, y - 1.6f * u, x + 2.4f * u, y + u)
        canvas.drawRoundRect(box, u, u, fill)
        fill.color = GOLD
        box.set(x - 0.7f * u, y - 3.2f * u, x + 0.7f * u, y)
        canvas.drawRoundRect(box, 0.7f * u, 0.7f * u, fill)
    }

    private companion object {
        const val SPRITE = 11
        const val SHIELD = 0xFF6F7BA8.toInt()
        val COLORS = intArrayOf(0xFFEB5574.toInt(), 0xFFF0A93A.toInt(), 0xFF2FB58C.toInt(), 0xFF2FB58C.toInt())

        /** Which of [SPRITES] each row uses. */
        val KINDS = intArrayOf(0, 1, 2, 2)
        val SPRITES = listOf(
            listOf( // a jellyfish, its tentacles swaying
                listOf("....###....", "..#######..", ".#########.", "###########", "#.#.#.#.#.#", "..#..#..#..", ".#...#...#.", "..#..#..#.."),
                listOf("....###....", "..#######..", ".#########.", "###########", "#.#.#.#.#.#", ".#...#...#.", "..#..#..#..", ".#...#...#."),
            ),
            listOf( // a moth beating its wings
                listOf("#....#....#", "##..###..##", "###.###.###", "####.#.####", "####.#.####", "####.#.####", ".##..#..##.", "..#..#..#.."),
                listOf(".....#.....", "....###....", "##..###..##", "###..#..###", "####.#.####", "###..#..###", "##...#...##", ".....#....."),
            ),
            listOf( // a pulsing star
                listOf(".....#.....", ".....#.....", "..#.###.#..", "...#####...", "###########", "...#####...", "..#.###.#..", ".....#....."),
                listOf("...........", ".....#.....", "...#.#.#...", "....###....", "..#######..", "....###....", "...#.#.#...", ".....#....."),
            ),
        )
    }
}
