package io.github.samaral79.perseid.shared

enum class Direction(val dx: Int, val dy: Int) {
    LEFT(-1, 0), RIGHT(1, 0), UP(0, -1), DOWN(0, 1);

    fun isOpposite(other: Direction) = dx == -other.dx && dy == -other.dy
}
