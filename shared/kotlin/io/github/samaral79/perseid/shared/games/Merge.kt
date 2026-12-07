package io.github.samaral79.perseid.shared.games

import io.github.samaral79.perseid.shared.Direction
import kotlin.random.Random

/** The rules of 2048, without any drawing. Empty cells are 0. */
class Merge(private val random: Random = Random.Default, start: IntArray? = null) {
    class Slide(val from: Int, val to: Int, val value: Int, val merges: Boolean)

    var cells = start?.copyOf() ?: IntArray(SIZE * SIZE)
        private set
    var score = 0
        private set

    init {
        if (start == null) repeat(2) { spawn() }
    }

    val stuck: Boolean
        get() = cells.none { it == 0 } && cells.indices.none { i ->
            i % SIZE < SIZE - 1 && cells[i] == cells[i + 1] || i + SIZE < cells.size && cells[i] == cells[i + SIZE]
        }

    /** Pushes everything towards [direction]. Returns how tiles moved, or nothing if none could. */
    fun slide(direction: Direction): List<Slide> {
        val result = IntArray(cells.size)
        val slides = mutableListOf<Slide>()
        var gained = 0
        for (i in 0 until SIZE) {
            var place = 0
            var open = 0 // value of the last tile placed, while it may still merge
            for (k in 0 until SIZE) {
                val from = at(direction, i, k)
                val value = cells[from]
                if (value == 0) continue
                if (value == open) {
                    val to = at(direction, i, place - 1)
                    result[to] = value * 2
                    gained += value * 2
                    slides += Slide(from, to, value, merges = true)
                    open = 0
                } else {
                    val to = at(direction, i, place++)
                    result[to] = value
                    slides += Slide(from, to, value, merges = false)
                    open = value
                }
            }
        }
        if (slides.none { it.from != it.to }) return emptyList()
        cells = result
        score += gained
        return slides
    }

    /** Adds a 2, or sometimes a 4, and returns where. */
    fun spawn(): Int {
        val free = cells.indices.filter { cells[it] == 0 }
        val at = free.random(random)
        cells[at] = if (random.nextInt(10) == 0) 4 else 2
        return at
    }

    /** The [k]th cell of line [i], counted from the edge that tiles move towards. */
    private fun at(direction: Direction, i: Int, k: Int) = when (direction) {
        Direction.LEFT -> i * SIZE + k
        Direction.RIGHT -> i * SIZE + SIZE - 1 - k
        Direction.UP -> k * SIZE + i
        Direction.DOWN -> (SIZE - 1 - k) * SIZE + i
    }

    companion object {
        const val SIZE = 4
    }
}
