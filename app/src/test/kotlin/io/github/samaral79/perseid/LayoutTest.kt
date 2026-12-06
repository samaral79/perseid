package io.github.samaral79.perseid

import io.github.samaral79.perseid.shared.Blur
import io.github.samaral79.perseid.shared.Direction
import io.github.samaral79.perseid.shared.cycle
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {
    // 8 apps in 6 columns: a full row and a row of two.
    private fun move(index: Int, direction: Direction) = GridNav.move(index, 8, 6, direction)

    @Test fun `stays inside the row`() {
        assertEquals(0, move(0, Direction.LEFT))
        assertEquals(5, move(5, Direction.RIGHT))
        assertEquals(6, move(6, Direction.LEFT))
        assertEquals(7, move(7, Direction.RIGHT))
        assertEquals(3, move(2, Direction.RIGHT))
    }

    @Test fun `moves between rows`() {
        assertEquals(7, move(1, Direction.DOWN))
        assertEquals(7, move(5, Direction.DOWN))
        assertEquals(7, move(7, Direction.DOWN))
        assertEquals(1, move(7, Direction.UP))
        assertEquals(GridNav.EXIT_TOP, move(3, Direction.UP))
    }

    @Test fun `first dock prefers streaming apps, then installed ones, up to its size`() {
        val installed = listOf("a", "b", "system", "com.netflix.ninja", "com.amazon.firebat", "c", "d", "e")
        val user = setOf("a", "b", "com.netflix.ninja", "c", "d", "e")
        assertEquals(
            listOf("com.netflix.ninja", "com.amazon.firebat", "a", "b", "c", "d"),
            Dock.initial(installed, user),
        )
        assertTrue(Dock.initial(emptyList(), emptySet()).isEmpty())
    }

    @Test fun `dock move swaps neighbours and stops at the outer ends`() {
        val docks = listOf(listOf("a", "b", "c"))
        assertEquals(listOf(listOf("b", "a", "c")), Dock.move(docks, "a", 1))
        assertEquals(docks, Dock.move(docks, "a", -1))
        assertEquals(docks, Dock.move(docks, "c", 1))
        assertEquals(docks, Dock.move(docks, "missing", 1))
    }

    @Test fun `dock move crosses into the next dock when it has room`() {
        val docks = listOf(listOf("a", "b"), listOf("c"), emptyList())
        assertEquals(listOf(listOf("a"), listOf("b", "c"), emptyList()), Dock.move(docks, "b", 1))
        assertEquals(listOf(listOf("a", "b", "c"), emptyList(), emptyList()), Dock.move(docks, "c", -1))
        assertEquals(listOf(listOf("a", "b"), emptyList(), listOf("c")), Dock.move(docks, "c", 1))
        val full = listOf(listOf("a"), List(Dock.SIZE) { "x$it" })
        assertEquals(full, Dock.move(full, "a", 1))
    }

    @Test fun `docks survive being saved, including empty ones and the old format`() {
        for (docks in listOf(listOf(listOf("a", "b"), emptyList(), listOf("c")), listOf(emptyList()), listOf(emptyList(), emptyList()))) {
            assertEquals(docks, Dock.decode(Dock.encode(docks)))
        }
        assertEquals(listOf(listOf("a", "b")), Dock.decode("a\nb"))
    }

    @Test fun `options wrap around in both directions`() {
        val options = listOf("a", "b", "c")
        assertEquals("b", options.cycle("a", 1))
        assertEquals("a", options.cycle("c", 1))
        assertEquals("c", options.cycle("a", -1))
        assertEquals("a", options.cycle("removed option", 1))
    }

    @Test fun `blur keeps flat colour and spreads a bright pixel`() {
        val flat = IntArray(25) { 0xFF336699.toInt() }
        assertArrayEquals(flat, Blur.box(flat, 5, 5, radius = 1, passes = 2))

        val dot = IntArray(25) { 0xFF000000.toInt() }.also { it[12] = 0xFFFFFFFF.toInt() }
        val soft = Blur.box(dot, 5, 5, radius = 1, passes = 1)
        assertEquals(0xFF1C1C1C.toInt(), soft[12])
        assertEquals(soft[12], soft[6])
        assertEquals(0xFF000000.toInt(), soft[0])
    }
}
