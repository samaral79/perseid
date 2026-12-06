package io.github.samaral79.perseid

enum class Direction { LEFT, RIGHT, UP, DOWN }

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

    /** Swaps [id] with its neighbour; returns the list unchanged at either end. */
    fun move(dock: List<String>, id: String, step: Int): List<String> {
        val from = dock.indexOf(id)
        val to = from + step
        if (from < 0 || to !in dock.indices) return dock
        return dock.toMutableList().apply { this[from] = this[to]; this[to] = id }
    }
}
