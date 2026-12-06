package io.github.samaral79.perseid.shared

import kotlin.random.Random

enum class Direction(val dx: Int, val dy: Int) {
    LEFT(-1, 0), RIGHT(1, 0), UP(0, -1), DOWN(0, 1);

    fun isOpposite(other: Direction) = dx == -other.dx && dy == -other.dy
}

/** The rules of Snake, without any drawing or timing. */
class Snake(val columns: Int, val rows: Int, private val random: Random = Random.Default) {
    data class Cell(val x: Int, val y: Int)

    private val cells = ArrayDeque<Cell>()
    private val turns = ArrayDeque<Direction>()
    private var direction = Direction.RIGHT

    /** Head first. */
    val body: List<Cell> get() = cells
    var food: Cell? = null
        private set
    var score = 0
        private set
    var over = false
        private set

    init {
        val head = maxOf(columns / 3, START_LENGTH - 1)
        repeat(START_LENGTH) { cells.add(Cell(head - it, rows / 2)) }
        placeFood()
    }

    /** Remembers up to two turns, so quick corners are not lost between steps. */
    fun turn(next: Direction) {
        val last = turns.lastOrNull() ?: direction
        if (next != last && !next.isOpposite(last) && turns.size < 2) turns.add(next)
    }

    fun step() {
        if (over) return
        direction = turns.removeFirstOrNull() ?: direction
        val next = Cell(cells.first().x + direction.dx, cells.first().y + direction.dy)
        val eats = next == food
        // The tail moves away in this step, unless the snake grows.
        val blocked = if (eats) cells else cells.dropLast(1)
        if (next.x !in 0 until columns || next.y !in 0 until rows || next in blocked) {
            over = true
            return
        }
        cells.addFirst(next)
        if (eats) {
            score++
            placeFood()
        } else {
            cells.removeLast()
        }
    }

    private fun placeFood() {
        val taken = cells.toHashSet()
        val free = (0 until columns * rows).map { Cell(it % columns, it / columns) }.filter { it !in taken }
        food = free.randomOrNull(random)
        if (food == null) over = true // the board is full: a perfect game
    }

    companion object {
        const val START_LENGTH = 4
    }
}
