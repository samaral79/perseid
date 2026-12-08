package io.github.samaral79.perseid

import io.github.samaral79.perseid.shared.Direction
import io.github.samaral79.perseid.shared.games.Bricks
import io.github.samaral79.perseid.shared.games.Flyby
import io.github.samaral79.perseid.shared.games.Merge
import io.github.samaral79.perseid.shared.games.Swarm
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GamesTest {
    private fun row(vararg cells: Int) = cells + IntArray(12)

    private fun slid(direction: Direction, vararg cells: Int) =
        Merge(start = row(*cells)).apply { slide(direction) }.cells.take(4)

    @Test fun `2048 merges each tile once, starting from the wall`() {
        assertEquals(listOf(4, 4, 0, 0), slid(Direction.LEFT, 2, 2, 2, 2))
        assertEquals(listOf(4, 2, 0, 0), slid(Direction.LEFT, 2, 2, 2, 0))
        assertEquals(listOf(0, 0, 2, 4), slid(Direction.RIGHT, 2, 2, 2, 0))
        assertEquals(listOf(4, 4, 0, 0), slid(Direction.LEFT, 2, 0, 2, 4))
    }

    @Test fun `2048 scores merges and ignores moves that change nothing`() {
        val game = Merge(start = row(8, 8, 4, 0))
        assertTrue(game.slide(Direction.LEFT).any { it.merges })
        assertEquals(16, game.score)
        assertTrue(game.slide(Direction.LEFT).isEmpty())
        assertArrayEquals(row(16, 4, 0, 0), game.cells)
    }

    @Test fun `2048 moves columns too`() {
        val game = Merge(start = IntArray(16).also { it[1] = 2; it[13] = 2 })
        game.slide(Direction.DOWN)
        assertEquals(4, game.cells[13])
        assertEquals(4, game.cells.sum())
    }

    @Test fun `2048 is stuck only when nothing can merge`() {
        val checkers = IntArray(16) { if ((it / 4 + it % 4) % 2 == 0) 2 else 4 }
        assertTrue(Merge(start = checkers).stuck)
        assertFalse(Merge(start = checkers.copyOf().also { it[0] = 4 }).stuck)
        assertFalse(Merge(start = checkers.copyOf().also { it[5] = 0 }).stuck)
    }

    @Test fun `2048 always ends, and tiles only ever add up`() {
        val random = Random(3)
        val game = Merge(random)
        var moves = 0
        while (!game.stuck && moves < 20_000) {
            val before = game.cells.sum()
            if (game.slide(Direction.entries.random(random)).isEmpty()) continue
            assertEquals(before, game.cells.sum())
            game.spawn()
            moves++
        }
        assertTrue(game.stuck)
    }

    @Test fun `bricks is lost without moving, and the ball stays on the board`() {
        val game = Bricks()
        var steps = 0
        while (!game.over && steps++ < 200_000) {
            if (game.resting) game.launch()
            game.step(1 / 60f)
            assertTrue("x ${game.x}", game.x in -2f..Bricks.WIDTH + 2f)
            assertTrue("y ${game.y}", game.y > -2f)
        }
        assertTrue(game.over)
        assertTrue(game.score > 0)
    }

    @Test fun `bricks can be cleared by following the ball`() {
        val game = Bricks()
        var steps = 0
        while (game.level < 3 && !game.over && steps++ < 400_000) {
            if (game.resting) game.launch()
            // Aim off centre, so the ball does not repeat the same path for ever.
            val aim = game.x + if (steps / 900 % 2 == 0) 6f else -6f
            game.steering = if (aim > game.paddle + 1) 1 else if (aim < game.paddle - 1) -1 else 0
            game.step(1 / 60f)
        }
        assertEquals(3, game.level)
    }

    @Test fun `flyby stays on the board and ends in a crash`() {
        val game = Flyby(Random(5))
        var steps = 0
        while (!game.over && steps++ < 100_000) {
            game.rising = steps / 20 % 2 == 0
            game.step(1 / 60f)
            assertTrue(game.y in Flyby.RADIUS..Flyby.HEIGHT - Flyby.RADIUS)
            assertTrue(game.rocks.size < 20)
        }
        assertTrue(game.over)
    }

    @Test fun `flyby punishes hiding at the bottom`() {
        repeat(20) { seed ->
            val game = Flyby(Random(seed))
            var steps = 0
            while (!game.over && steps++ < 60 * 30) game.step(1 / 60f)
            assertTrue("seed $seed lasted ${steps / 60} s with ${game.score} points", game.over)
        }
    }

    @Test fun `flyby can be survived for a while by looking ahead`() {
        val scores = (1..10).map { seed ->
            val game = Flyby(Random(seed))
            var steps = 0
            while (!game.over && steps++ < 60 * 60) {
                val threat = game.rocks.filter { it.x + it.radius > Flyby.X - 4 && it.x < Flyby.X + 42 }
                // Of a few heights, head for the one furthest from any rock nearby.
                val goal = (1..13).map { it * 6f }.maxBy { y ->
                    val gap = threat.minOfOrNull { kotlin.math.abs(it.y - y) - it.radius } ?: 50f
                    minOf(gap, 14f) - kotlin.math.abs(y - game.y) * 0.1f
                }
                game.rising = game.y + game.speedY * 0.18f > goal
                game.step(1 / 60f)
            }
            game.score
        }.sorted()
        assertTrue("scores $scores", scores[5] >= 15)
    }

    @Test fun `swarm is lost without moving, and everything stays on the board`() {
        repeat(10) { seed ->
            val game = Swarm(Random(seed))
            var steps = 0
            while (!game.over && steps++ < 60 * 300) {
                game.step(1 / 60f)
                assertTrue(game.alive.indices.all { !game.alive[it] || game.alienX(it) in 4f..Swarm.WIDTH - 4f })
                assertTrue(game.bombs.size < 12)
            }
            assertTrue("seed $seed", game.over)
        }
    }

    @Test fun `swarm shots are limited and shields stop them`() {
        val game = Swarm(Random(1))
        game.steering = -1
        repeat(17) { game.step(1 / 60f) } // under the second shield
        game.steering = 0
        game.firing = true
        repeat(60) {
            game.step(1 / 60f)
            assertTrue(game.shots.size <= 2)
        }
        assertTrue(game.shields.count { !it } in 1..4)
        assertEquals(0, game.score)
    }

    @Test fun `swarm can be beaten by dodging and aiming`() {
        val waves = (1..10).map { seed ->
            val game = Swarm(Random(seed))
            var steps = 0
            while (!game.over && game.wave < 6 && steps++ < 60 * 600) {
                val danger = game.bombs.filter { it.y > 50 && kotlin.math.abs(it.x - game.ship) < 8 }.maxByOrNull { it.y }
                val target = game.alive.indices.filter { game.alive[it] }.minBy { kotlin.math.abs(game.alienX(it) - game.ship) - it / 9 }
                val aim = game.alienX(target)
                game.steering = when {
                    danger != null -> if (game.ship < 10) 1 else if (game.ship > 150) -1 else if (danger.x > game.ship) -1 else 1
                    aim > game.ship + 1.5f -> 1
                    aim < game.ship - 1.5f -> -1
                    else -> 0
                }
                game.firing = true
                game.step(1 / 60f)
            }
            game.wave
        }.sorted()
        assertTrue("waves $waves", waves[5] >= 3)
    }
}
