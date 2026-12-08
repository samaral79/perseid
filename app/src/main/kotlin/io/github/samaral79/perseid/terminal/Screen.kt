package io.github.samaral79.perseid.terminal

/**
 * What the terminal shows: lines of coloured text, built from the raw output of programs.
 * It scrolls like paper, so programs that draw all over the screen, such as vi, do not work.
 */
class Screen(private val columns: Int, private val maxLines: Int = 2000, private val onSignal: (String) -> Unit = {}) {
    class Line(columns: Int) {
        val text = CharArray(columns) { ' ' }
        val colors = ByteArray(columns)
        var length = 0
    }

    private enum class Mode { TEXT, ESCAPE, CONTROL, SIGNAL }

    val lines = ArrayDeque<Line>().apply { add(Line(columns)) }
    private var column = 0
    private var color = DEFAULT
    private var bright = false
    private var mode = Mode.TEXT
    private val sequence = StringBuilder()

    /** Output can be cut anywhere, even in the middle of an escape sequence. */
    fun write(output: CharSequence) = output.forEach(::put)

    /** Starts a new line unless this one is still empty. */
    fun freshLine() {
        if (lines.last().length > 0) newLine()
        column = 0
        color = DEFAULT
        bright = false
    }

    fun clear() {
        lines.clear()
        newLine()
    }

    private fun put(c: Char) {
        when (mode) {
            Mode.TEXT -> when (c) {
                '\n' -> newLine()
                '\r' -> column = 0
                '\b' -> column = maxOf(0, column - 1)
                '\t' -> column = minOf(columns - 1, column / 8 * 8 + 8)
                ESCAPE -> mode = Mode.ESCAPE
                else -> if (c >= ' ') print(c)
            }
            Mode.ESCAPE -> {
                sequence.clear()
                mode = when (c) {
                    '[' -> Mode.CONTROL
                    ']' -> Mode.SIGNAL
                    else -> Mode.TEXT
                }
            }
            Mode.CONTROL -> if (c in '@'..'~') {
                mode = Mode.TEXT
                control(c, sequence.toString())
            } else {
                collect(c)
            }
            Mode.SIGNAL -> if (c == BELL) {
                mode = Mode.TEXT
                onSignal(sequence.toString())
            } else {
                collect(c)
            }
        }
    }

    /** Gives up on sequences that never end, or they would swallow everything after them. */
    private fun collect(c: Char) {
        sequence.append(c)
        if (sequence.length > MAX_SEQUENCE) mode = Mode.TEXT
    }

    private fun print(c: Char) {
        if (column == columns) newLine()
        val line = lines.last()
        line.text[column] = c
        line.colors[column] = (if (bright && color in 1..8) color + 8 else color).toByte()
        column++
        line.length = maxOf(line.length, column)
    }

    private fun newLine() {
        lines.add(Line(columns))
        if (lines.size > maxLines) lines.removeFirst()
        column = 0
    }

    private fun control(command: Char, parameters: String) {
        when (command) {
            'm' -> parameters.split(';').forEach { paint(it.toIntOrNull() ?: 0) }
            'H' -> clear()
            'J' -> if (parameters == "2" || parameters == "3") clear() else eraseRest()
            'K' -> eraseRest()
        }
    }

    private fun paint(code: Int) {
        when (code) {
            0 -> {
                color = DEFAULT
                bright = false
            }
            1 -> bright = true
            22 -> bright = false
            39 -> color = DEFAULT
            in 30..37 -> color = code - 29
            in 90..97 -> color = code - 81
        }
    }

    private fun eraseRest() {
        val line = lines.last()
        if (column >= line.length) return
        line.text.fill(' ', column, line.length)
        line.colors.fill(0, column, line.length)
        line.length = column
    }

    companion object {
        /** Colours are 0 for the default one, then the 8 normal and the 8 bright ones. */
        const val DEFAULT = 0
        private const val ESCAPE = '\u001B'
        private const val BELL = '\u0007'
        private const val MAX_SEQUENCE = 5000
    }
}
