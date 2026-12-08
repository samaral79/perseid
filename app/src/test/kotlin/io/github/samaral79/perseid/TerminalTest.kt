package io.github.samaral79.perseid

import io.github.samaral79.perseid.terminal.History
import io.github.samaral79.perseid.terminal.Screen
import io.github.samaral79.perseid.terminal.Shell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalTest {
    private fun Screen.text() = lines.map { String(it.text, 0, it.length) }
    private fun shown(output: String, columns: Int = 20) = Screen(columns).apply { write(output) }.text()

    @Test fun `text wraps, and lines end where they should`() {
        assertEquals(listOf("one", "two", ""), shown("one\r\ntwo\n"))
        assertEquals(listOf("abcde", "fg"), shown("abcdefg", 5))
        assertEquals(listOf("abcde", "fg"), shown("abcde\nfg", 5))
        assertEquals(listOf("a       b"), shown("a\tb"))
    }

    @Test fun `progress bars overwrite themselves`() {
        assertEquals(listOf("100%"), shown(" 10%\r 50%\r100%"))
        assertEquals(listOf("ok"), shown("working\r\u001B[Kok"))
    }

    @Test fun `colours are kept and other escapes are dropped`() {
        val screen = Screen(20).apply { write("\u001B[31mred\u001B[0m \u001B[1;34mblue\u001B[m\u001B[?25l!") }
        assertEquals(listOf("red blue!"), screen.text())
        assertEquals(listOf<Byte>(2, 2, 2, 0, 13, 13, 13, 13, 0), screen.lines.last().colors.take(9))
    }

    @Test fun `clear empties the screen and old lines are forgotten`() {
        assertEquals(listOf("new"), shown("old\nold\u001B[2J\u001B[Hnew"))
        val screen = Screen(20, maxLines = 3).apply { write("1\n2\n3\n4\n5") }
        assertEquals(listOf("3", "4", "5"), screen.text())
    }

    @Test fun `signals survive being cut in pieces and are not shown`() {
        val signals = ArrayList<String>()
        val screen = Screen(20) { signals += it }
        "hi\u001B]perseid-done;0;/a;b\u0007!".forEach { screen.write(it.toString()) }
        assertEquals(listOf("hi!"), screen.text())
        assertEquals(0 to "/a;b", Shell.done(signals.single()))
        assertNull(Shell.done("0;window title"))
    }

    @Test fun `an endless escape does not swallow the rest`() {
        assertTrue(shown("\u001B]" + "x".repeat(6000) + "\nhere").last() == "here")
    }

    @Test fun `commands reach the shell as they were typed`() {
        val command = "echo 'it'\\''s' \"\$HOME\" | cat; echo \"open"
        val echoed = ProcessBuilder("sh", "-c", Shell.wrap("printf %s 'a '\\''b'\\'' c'")).start().inputStream.reader().readText()
        assertEquals("a 'b' c", echoed)
        val broken = ProcessBuilder("sh", "-c", Shell.wrap(command)).start()
        assertTrue(broken.waitFor() != 0)
    }

    @Test fun `finds every process a command started`() {
        assertEquals(7, Shell.parent("42 (a) b (c) S 7 42 1 0"))
        assertEquals(setOf(2, 3, 4), Shell.descendants(1, mapOf(2 to 1, 3 to 2, 4 to 1, 5 to 9, 1 to 0)))
    }

    @Test fun `history goes back, forward and to what was being typed`() {
        val history = History(listOf("ls", "df"))
        assertEquals("df", history.older("dra"))
        assertEquals("ls", history.older("df"))
        assertNull(history.older("ls"))
        assertEquals("df", history.newer())
        assertEquals("dra", history.newer())
        assertNull(history.newer())
        history.add("ls")
        assertEquals(listOf("df", "ls"), history.all)
    }
}
