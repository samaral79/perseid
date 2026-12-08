package io.github.samaral79.perseid.terminal

import android.os.Handler
import android.os.Looper
import android.os.Process
import java.io.File
import java.io.IOException
import java.util.concurrent.Semaphore
import kotlin.concurrent.thread

/**
 * The system's own shell, kept open so that folders and variables last between commands.
 * It has exactly the permissions Perseid has. Everything here is called on the main thread.
 */
class Shell(
    private val home: File,
    private val variables: Map<String, String>,
    private val profile: String,
    private val onOutput: (String) -> Unit,
    private val onExit: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var process: java.lang.Process? = null
    private var pid = 0

    /** Throws an IOException if there is no shell to start. */
    fun start(directory: String = home.path) {
        home.mkdirs()
        val started = ProcessBuilder("/system/bin/sh", "-i")
            .directory(File(directory).takeIf { it.canExecute() } ?: home)
            .redirectErrorStream(true)
            .apply {
                environment()["HOME"] = home.path
                environment()["TERM"] = "xterm"
                environment()["TMPDIR"] = home.path
                environment().putAll(variables)
            }
            .start()
        process = started
        thread(name = "shell output") { read(started) }
        send("PS1=; PS2=\n$profile\nprintf '\\033]$READY;%s\\007' \"\$\$\"\n$REPORT")
    }

    /** A shell that has started says who it is. */
    fun ready(signal: String): Boolean {
        pid = signal.removePrefix("$READY;").takeIf { it != signal }?.toIntOrNull() ?: return false
        return true
    }

    fun run(command: String) = send("${wrap(command)}\n$REPORT")

    /** Like Ctrl+C. */
    fun interrupt() = signal(SIGINT)

    /** Ends the shell and whatever it is still running. */
    fun close() {
        val closing = process ?: return
        process = null
        signal(Process.SIGNAL_KILL)
        closing.destroyForcibly()
        pid = 0
    }

    private fun signal(number: Int) {
        if (pid == 0) return
        (descendants(pid, parents()) + pid).forEach { Process.sendSignal(it, number) }
    }

    /** Every process we are allowed to see, with its parent. */
    private fun parents(): Map<Int, Int> = File("/proc").list().orEmpty().mapNotNull { name ->
        val id = name.toIntOrNull() ?: return@mapNotNull null
        try {
            parent(File("/proc/$name/stat").readText())?.let { id to it }
        } catch (_: IOException) {
            null // it ended meanwhile, or belongs to someone else
        }
    }.toMap()

    private fun send(text: String) {
        try {
            process?.outputStream?.run {
                write(text.toByteArray())
                flush()
            }
        } catch (_: IOException) {
            // The shell has ended; its reader reports that.
        }
    }

    private fun read(from: java.lang.Process) {
        val turn = Semaphore(1)
        try {
            val reader = from.inputStream.reader()
            val buffer = CharArray(4096)
            while (true) {
                // One piece at a time: a program that prints for ever has to wait for the screen.
                turn.acquire()
                val count = reader.read(buffer)
                if (count < 0) break
                val output = String(buffer, 0, count)
                main.post {
                    if (process === from) onOutput(output)
                    turn.release()
                }
                if (count == buffer.size) Thread.sleep(8)
            }
        } catch (_: IOException) {
            // Closed while reading.
        }
        main.post {
            if (process === from) {
                process = null
                pid = 0
                onExit()
            }
        }
    }

    companion object {
        private const val READY = "perseid-ready"
        private const val DONE = "perseid-done"
        private const val SIGINT = 2

        /** Printed after each command: its result and the folder it left us in. */
        private const val REPORT = "printf '\\033]$DONE;%s;%s\\007' \"\$?\" \"\$PWD\"\n"

        /** The result and folder in a signal from [REPORT], or null if it is something else. */
        fun done(signal: String): Pair<Int, String>? {
            val parts = signal.split(';', limit = 3)
            if (parts.size != 3 || parts[0] != DONE) return null
            return parts[1].toIntOrNull()?.let { it to parts[2] }
        }

        /**
         * As one quoted word, an unfinished command is an error instead of waiting for the rest.
         * Without input, a program that asks for some ends instead of eating the next command.
         */
        fun wrap(command: String) = "eval '${command.replace("'", "'\\''")}' </dev/null"

        /** The parent in a line from /proc/PID/stat. The name before it can contain anything. */
        fun parent(stat: String): Int? = stat.substringAfterLast(')').trim().split(' ').getOrNull(1)?.toIntOrNull()

        fun descendants(of: Int, parents: Map<Int, Int>): Set<Int> {
            val found = LinkedHashSet<Int>()
            var last = setOf(of)
            while (last.isNotEmpty()) {
                last = parents.filter { it.value in last && it.key !in found }.keys
                found += last
            }
            return found
        }
    }
}
