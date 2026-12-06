package io.github.samaral79.perseid.phone

import android.content.Context
import android.content.SharedPreferences
import java.io.File

enum class ClockStyle { DATE_AND_TIME, TIME, HIDDEN }
enum class WallpaperSource { BUNDLED, PHOTO, SYSTEM }

/** Everything the user can change, kept on the device. */
class Prefs(context: Context) {
    val store: SharedPreferences = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    /** Our own copy of the chosen photo. */
    val photo = File(context.filesDir, "photo")

    /** Dock apps in order, or null before the first change. */
    var dock: List<String>?
        get() = store.getString(DOCK, null)?.split('\n')?.filter { it.isNotEmpty() }
        set(value) = store.edit().putString(DOCK, value?.joinToString("\n")).apply()

    /** Apps left out of the list. They can still be in the dock. */
    var hidden: Set<String>
        get() = store.getStringSet(HIDDEN, null)?.toSet() ?: emptySet()
        set(value) = store.edit().putStringSet(HIDDEN, value).apply()

    val wallpaper: WallpaperSource
        get() = WallpaperSource.entries.find { it.name == store.getString(WALLPAPER, null)?.substringBefore(' ') }
            ?: WallpaperSource.BUNDLED

    /** The time makes choosing a second photo count as a change. */
    fun setWallpaper(source: WallpaperSource) =
        store.edit().putString(WALLPAPER, "${source.name} ${System.currentTimeMillis()}").apply()

    /** How much black to lay over the wallpaper, in percent. */
    var dim: Int
        get() = store.getInt(DIM, 0)
        set(value) = store.edit().putInt(DIM, value).apply()

    var dockGlass: Boolean
        get() = store.getBoolean(DOCK_GLASS, true)
        set(value) = store.edit().putBoolean(DOCK_GLASS, value).apply()

    var names: Boolean
        get() = store.getBoolean(NAMES, true)
        set(value) = store.edit().putBoolean(NAMES, value).apply()

    var clock: ClockStyle
        get() = ClockStyle.entries.find { it.name == store.getString(CLOCK, null) } ?: ClockStyle.DATE_AND_TIME
        set(value) = store.edit().putString(CLOCK, value.name).apply()

    companion object {
        const val DOCK = "dock"
        const val HIDDEN = "hidden"
        const val WALLPAPER = "wallpaper"
        const val DIM = "dim"
        const val DOCK_GLASS = "dock_glass"
        const val NAMES = "names"
        const val CLOCK = "clock"
        val DIM_LEVELS = listOf(0, 20, 40, 60)
    }
}
