package io.github.samaral79.perseid.terminal

/** Commands already used, newest last, and which of them the arrows are at. */
class History(saved: List<String> = emptyList()) {
    private val commands = ArrayList(saved.takeLast(MAX))
    private var at = commands.size
    private var draft = ""
    val all: List<String> get() = commands
    val browsing get() = at < commands.size

    fun add(command: String) {
        commands.remove(command)
        commands.add(command)
        if (commands.size > MAX) commands.removeAt(0)
        at = commands.size
    }

    /** The one before, or null at the oldest. [current] comes back after the newest. */
    fun older(current: String): String? {
        if (at == 0) return null
        if (!browsing) draft = current
        return commands[--at]
    }

    fun newer(): String? {
        if (!browsing) return null
        at++
        return if (browsing) commands[at] else draft
    }

    private companion object {
        const val MAX = 50
    }
}
