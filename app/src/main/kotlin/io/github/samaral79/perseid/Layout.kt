package io.github.samaral79.perseid

import io.github.samaral79.perseid.shared.Direction

/** Focus movement inside a grid filled row by row. */
object GridNav {
    const val EXIT_TOP = -1

    /** Next focused index, the same [index] when there is nowhere to go, or [EXIT_TOP]. */
    fun move(index: Int, count: Int, columns: Int, direction: Direction): Int = when (direction) {
        Direction.LEFT -> if (index % columns > 0) index - 1 else index
        Direction.RIGHT -> if (index % columns < columns - 1 && index + 1 < count) index + 1 else index
        Direction.UP -> if (index >= columns) index - columns else EXIT_TOP
        Direction.DOWN -> when {
            index + columns < count -> index + columns
            index / columns < (count - 1) / columns -> count - 1 // shorter last row
            else -> index
        }
    }
}

object Dock {
    const val SIZE = 6
    val COUNTS = listOf(1, 2, 3)

    private val preferred = listOf(
        "com.netflix.ninja",
        "com.disney.disneyplus",
        "com.amazon.firebat", // Prime Video on Fire TV
        "com.amazon.amazonvideo.livingroom",
        "com.amazon.firetv.youtube",
        "com.google.android.youtube.tv",
    )

    /** First-run dock: well-known streaming apps, then whatever else the user installed. */
    fun initial(installed: List<String>, userInstalled: Set<String>): List<String> =
        (preferred.filter { it in installed } + installed.filter { it in userInstalled })
            .distinct()
            .take(SIZE)

    /**
     * Moves [id] one place. Past either end of its dock it goes to the next one, if that has
     * room; otherwise nothing changes.
     */
    fun move(docks: List<List<String>>, id: String, step: Int): List<List<String>> {
        val at = docks.indexOfFirst { id in it }
        if (at < 0) return docks
        val from = docks[at].indexOf(id)
        val to = from + step
        val result = docks.map { it.toMutableList() }
        if (to in docks[at].indices) {
            result[at][from] = docks[at][to]
            result[at][to] = id
            return result
        }
        val next = at + step
        if (next !in docks.indices || docks[next].size >= SIZE) return docks
        result[at].removeAt(from)
        if (step > 0) result[next].add(0, id) else result[next].add(id)
        return result
    }

    /** One app per line and a blank line between docks, so a single dock reads as it always did. */
    fun encode(docks: List<List<String>>): String = docks.joinToString("\n\n") { it.joinToString("\n") }

    fun decode(text: String): List<List<String>> =
        text.split("\n\n").map { dock -> dock.split('\n').filter { it.isNotEmpty() } }
}
