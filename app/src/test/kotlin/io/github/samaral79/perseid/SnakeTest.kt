package io.github.samaral79.perseid

import io.github.samaral79.perseid.shared.Direction
import io.github.samaral79.perseid.shared.games.Snake
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SnakeTest {
    private fun Snake.go(vararg directions: Direction) = directions.forEach { turn(it); step() }

    @Test fun `hits the wall`() {
        val game = Snake(12, 10, Random(1))
        repeat(12) { game.step() }
        assertTrue(game.over)
        assertEquals(11, game.body.first().x)
    }

    @Test fun `cannot turn back on itself`() {
        val game = Snake(12, 10, Random(1))
        game.go(Direction.LEFT)
        assertFalse(game.over)
        assertEquals(Snake.Cell(5, 5), game.body.first())
    }

    @Test fun `may follow its own tail, but not bite a longer body`() {
        val game = Snake(12, 10, Random(1))
        // Four long: a tight square steps into the cell the tail is leaving.
        game.go(Direction.UP, Direction.LEFT, Direction.DOWN, Direction.RIGHT, Direction.UP)
        assertFalse(game.over)
    }

    @Test fun `keeps two quick turns`() {
        val game = Snake(12, 10, Random(1))
        game.turn(Direction.UP)
        game.turn(Direction.LEFT)
        game.step()
        game.step()
        assertEquals(Snake.Cell(3, 4), game.body.first())
    }

    @Test fun `grows and scores by eating, and food never lands on the snake`() {
        val game = Snake(10, 4, Random(7))
        // Walk every cell in a loop that never crosses itself: a perfect player.
        fun next(at: Snake.Cell): Direction = when {
            at.x == 0 -> if (at.y == 0) Direction.RIGHT else Direction.UP
            at.y % 2 == 0 -> if (at.x < 9) Direction.RIGHT else Direction.DOWN
            at.y == 3 -> Direction.LEFT
            else -> if (at.x > 1) Direction.LEFT else Direction.DOWN
        }
        var steps = 0
        while (!game.over && steps++ < 5000) {
            assertEquals(Snake.START_LENGTH + game.score, game.body.size)
            assertFalse(game.food in game.body)
            game.turn(next(game.body.first()))
            game.step()
        }
        // It fills the whole board: a perfect game.
        assertEquals(40 - Snake.START_LENGTH, game.score)
    }
}
