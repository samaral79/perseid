package io.github.samaral79.perseid

import android.content.Context
import android.content.SharedPreferences

enum class ClockStyle { TIME, DATE_AND_TIME, HIDDEN }
enum class NameStyle { FOCUSED, ALWAYS, NEVER }

/** Everything the user can change, kept on the device. */
class Prefs(context: Context) {
    val store: SharedPreferences = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    /** Dock apps in order, or null before the first change. */
    var dock: List<String>?
        get() = store.getString(DOCK, null)?.split('\n')?.filter { it.isNotEmpty() }
        set(value) = store.edit().putString(DOCK, value?.joinToString("\n")).apply()

    /** Apps left out of the grid. They can still be in the dock. */
    var hidden: Set<String>
        get() = store.getStringSet(HIDDEN, null)?.toSet() ?: emptySet()
        set(value) = store.edit().putStringSet(HIDDEN, value).apply()

    /** A file name in Pictures, or [BUNDLED]. */
    var wallpaper: String
        get() = store.getString(WALLPAPER, null) ?: "perseid.jpg"
        set(value) = store.edit().putString(WALLPAPER, value).apply()

    /** How much black to lay over the wallpaper, in percent. */
    var dim: Int
        get() = store.getInt(DIM, 0)
        set(value) = store.edit().putInt(DIM, value).apply()

    var dockGlass: Boolean
        get() = store.getBoolean(DOCK_GLASS, true)
        set(value) = store.edit().putBoolean(DOCK_GLASS, value).apply()

    var clock: ClockStyle
        get() = ClockStyle.entries.find { it.name == store.getString(CLOCK, null) } ?: ClockStyle.TIME
        set(value) = store.edit().putString(CLOCK, value.name).apply()

    var names: NameStyle
        get() = NameStyle.entries.find { it.name == store.getString(NAMES, null) } ?: NameStyle.FOCUSED
        set(value) = store.edit().putString(NAMES, value.name).apply()

    companion object {
        const val DOCK = "dock"
        const val HIDDEN = "hidden"
        const val WALLPAPER = "wallpaper"
        const val DIM = "dim"
        const val DOCK_GLASS = "dock_glass"
        const val CLOCK = "clock"
        const val NAMES = "names"

        const val BUNDLED = ""
        val DIM_LEVELS = listOf(0, 20, 40, 60)
    }
}

/** The option [step] places after [current], wrapping around. */
fun <T> List<T>.cycle(current: T, step: Int): T = this[(indexOf(current) + step).mod(size)]
