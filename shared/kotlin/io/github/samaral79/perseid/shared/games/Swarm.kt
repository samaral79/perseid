package io.github.samaral79.perseid.shared.games

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** A ship under a marching swarm on a [WIDTH] x [HEIGHT] board, without any drawing. */
class Swarm(private val random: Random = Random.Default, private val events: Events = object : Events {}) {
    interface Events {
        fun alienHit(x: Float, y: Float, row: Int) = Unit
        fun shieldHit(x: Float, y: Float) = Unit
        fun cometHit(x: Float, y: Float) = Unit
        fun shipHit() = Unit
    }

    class Shot(val x: Float, var y: Float)

    val alive = BooleanArray(COLUMNS * ROWS) { true }
    val shields = BooleanArray(SHIELDS * SHIELD_COLUMNS * SHIELD_ROWS) { true }
    val shots = ArrayList<Shot>()
    val bombs = ArrayList<Shot>()
    var ship = WIDTH / 2
        private set
    var lives = 3
        private set
    var wave = 1
        private set
    var score = 0
        private set

    /** Seconds left in which nothing can hurt the ship, after it was hit. */
    var safe = 0f
        private set

    /** The bonus comet's position, or null while there is none. */
    var comet: Float? = null
        private set

    /** How far the swarm has marched, for its steps. */
    var marched = 0f
        private set
    val over get() = lives == 0

    /** -1, 0 or 1. */
    var steering = 0
    var firing = false

    private var left = 0f
    private var top = 0f
    private var heading = 1
    private var reload = 0f
    private var untilBomb = 2f
    private var untilComet = 12f

    init {
        line()
    }

    private fun line() {
        left = (WIDTH - (COLUMNS - 1) * STEP_X) / 2
        top = 14f + 3f * min(wave - 1, 4)
        heading = 1
    }

    fun alienX(index: Int) = left + index % COLUMNS * STEP_X
    fun alienY(index: Int) = top + index / COLUMNS * STEP_Y

    fun step(dt: Float) {
        if (over) return
        // Small steps, so a shot cannot pass through anything.
        val steps = max(1, ceil(SHOT_SPEED * dt).toInt())
        repeat(steps) { if (!over) advance(dt / steps) }
    }

    private fun advance(dt: Float) {
        ship = (ship + steering * SHIP_SPEED * dt).coerceIn(SHIP / 2, WIDTH - SHIP / 2)
        safe = max(0f, safe - dt)
        reload = max(0f, reload - dt)
        if (firing && reload == 0f && shots.size < MAX_SHOTS) {
            shots += Shot(ship, SHIP_Y - 3f)
            reload = 0.35f
        }
        march(dt)
        bomb(dt)
        fly(dt)
        shots.removeAll { it.y -= SHOT_SPEED * dt; it.y < 0f || hitsShield(it) || hitsComet(it) || hitsAlien(it) }
        bombs.removeAll { it.y += (32f + 3f * min(wave, 8)) * dt; it.y > HEIGHT || hitsShield(it) }
        if (safe == 0f && bombs.any { abs(it.x - ship) < SHIP / 2 && it.y in SHIP_Y - 1.5f..SHIP_Y + 3f }) {
            lives--
            safe = 1.8f
            bombs.clear()
            events.shipHit()
        }
        if (alive.none { it }) nextWave()
    }

    /** Faster with every alien that is gone. */
    private fun march(dt: Float) {
        val gone = 1f - alive.count { it } / alive.size.toFloat()
        val distance = (5f + 1.5f * min(wave, 8) + 34f * gone * gone) * dt
        left += heading * distance
        marched += distance
        var low = 0f
        var turn = false
        for (i in alive.indices) {
            if (!alive[i]) continue
            val x = alienX(i)
            if (heading > 0 && x > WIDTH - ALIEN || heading < 0 && x < ALIEN) turn = true
            low = max(low, alienY(i) + ALIEN_HEIGHT / 2)
        }
        if (turn) {
            heading = -heading
            top += 3f
        }
        if (low > SHIELD_Y) shields.fill(false)
        if (low > SHIP_Y - 2f) {
            lives = 0
            events.shipHit()
        }
    }

    private fun bomb(dt: Float) {
        untilBomb -= dt
        if (untilBomb > 0f) return
        untilBomb = max(0.45f, 1.5f - 0.12f * wave) * (0.6f + 0.8f * random.nextFloat())
        // Only the lowest alien of a column can see the ship.
        val lowest = (0 until COLUMNS).mapNotNull { column -> (ROWS - 1 downTo 0).map { it * COLUMNS + column }.find { alive[it] } }
        if (lowest.isEmpty()) return
        val from = if (random.nextInt(100) < AIMED_PERCENT) lowest.minBy { abs(alienX(it) - ship) } else lowest.random(random)
        bombs += Shot(alienX(from), alienY(from) + ALIEN_HEIGHT / 2)
    }

    private fun fly(dt: Float) {
        val now = comet
        if (now != null) {
            comet = (now + 34f * dt).takeIf { it < WIDTH + 6f }
        } else {
            untilComet -= dt
            if (untilComet <= 0f) {
                comet = -6f
                untilComet = 14f + 8f * random.nextFloat()
            }
        }
    }

    private fun hitsAlien(shot: Shot): Boolean {
        val hit = alive.indices.find {
            alive[it] && abs(alienX(it) - shot.x) < ALIEN / 2 && abs(alienY(it) - shot.y) < ALIEN_HEIGHT / 2
        } ?: return false
        alive[hit] = false
        val row = hit / COLUMNS
        score += POINTS[row]
        events.alienHit(alienX(hit), alienY(hit), row)
        return true
    }

    private fun hitsComet(shot: Shot): Boolean {
        val x = comet ?: return false
        if (abs(x - shot.x) > 4f || abs(COMET_Y - shot.y) > 2.5f) return false
        comet = null
        score += COMET_POINTS
        events.cometHit(x, COMET_Y)
        return true
    }

    private fun hitsShield(shot: Shot): Boolean {
        val hit = shields.indices.find {
            shields[it] && shot.x - shieldX(it) in 0f..BLOCK && shot.y - shieldY(it) in 0f..BLOCK
        } ?: return false
        shields[hit] = false
        events.shieldHit(shot.x, shot.y)
        return true
    }

    private fun nextWave() {
        wave++
        alive.fill(true)
        shields.fill(true)
        shots.clear()
        bombs.clear()
        untilBomb = 2f
        line()
    }

    companion object {
        const val WIDTH = 160f
        const val HEIGHT = 84f
        const val COLUMNS = 9
        const val ROWS = 4
        const val STEP_X = 12f
        const val STEP_Y = 8f
        const val ALIEN = 8.25f
        const val ALIEN_HEIGHT = 6f
        const val SHIP = 10f
        const val SHIP_Y = 76f
        const val COMET_Y = 5f
        const val COMET_POINTS = 100
        const val SHIELDS = 4
        const val SHIELD_COLUMNS = 7
        const val SHIELD_ROWS = 3
        const val SHIELD_Y = 64f
        const val BLOCK = 2f
        private val POINTS = intArrayOf(30, 20, 10, 10)
        private const val MAX_SHOTS = 2
        private const val SHOT_SPEED = 105f
        private const val SHIP_SPEED = 72f
        private const val AIMED_PERCENT = 40

        /** The left edge of a shield's block. */
        fun shieldX(index: Int): Float {
            val column = index % (SHIELDS * SHIELD_COLUMNS)
            val middle = WIDTH / SHIELDS * (column / SHIELD_COLUMNS + 0.5f)
            return middle + (column % SHIELD_COLUMNS - SHIELD_COLUMNS / 2f) * BLOCK
        }

        fun shieldY(index: Int) = SHIELD_Y + index / (SHIELDS * SHIELD_COLUMNS) * BLOCK
    }
}
