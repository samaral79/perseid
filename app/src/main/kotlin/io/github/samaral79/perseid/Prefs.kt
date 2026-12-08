package io.github.samaral79.perseid

import android.content.Context
import android.content.SharedPreferences
import io.github.samaral79.perseid.shared.SkyEffect

enum class ClockStyle { TIME, DATE_AND_TIME, HIDDEN }
enum class ClockPlace { RIGHT, CENTER, LEFT }
enum class NameStyle { FOCUSED, ALWAYS, NEVER }
enum class CardSize(val width: Int, val height: Int) { SMALL(104, 60), MEDIUM(124, 70), LARGE(136, 76) }
enum class CardShape(val radius: Float) { ROUNDED(12f), ROUND(24f), SQUARE(4f) }

/** CALM moves only when you do something, FULL all the time, OFF never. The sky is separate. */
enum class Motion { CALM, FULL, OFF }

/** The colour around the selected card; null takes it from the card itself. */
enum class Accent(val color: Int?) {
    CARD(null),
    WHITE(0xFFFFFFFF.toInt()),
    BLUE(0xFF4C9DFF.toInt()),
    PURPLE(0xFF9A6BFF.toInt()),
    PINK(0xFFFF5FA8.toInt()),
    ORANGE(0xFFFF9D42.toInt()),
    GREEN(0xFF3FD68C.toInt()),
}

/** Everything the user can change, kept on the device. */
class Prefs(context: Context) {
    val store: SharedPreferences = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    /** The apps of each dock in order, or null before the first change. */
    var docks: List<List<String>>?
        get() = store.getString(DOCK, null)?.let(Dock::decode)
        set(value) = store.edit().putString(DOCK, value?.let(Dock::encode)).apply()

    /** How many docks to show. Apps in docks beyond that are kept for later. */
    var dockCount: Int
        get() = store.getInt(DOCK_COUNT, 1)
        set(value) = store.edit().putInt(DOCK_COUNT, value).apply()

    var introSeen: Boolean
        get() = store.getBoolean(INTRO_SEEN, false)
        set(value) = store.edit().putBoolean(INTRO_SEEN, value).apply()

    /** The install time of the version that is on screen, or 0 while none is. See [PerseidApp]. */
    var onScreenSince: Long
        get() = store.getLong(ON_SCREEN_SINCE, 0)
        set(value) = store.edit().putLong(ON_SCREEN_SINCE, value).apply()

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

    var largeClock: Boolean
        get() = store.getBoolean(LARGE_CLOCK, false)
        set(value) = store.edit().putBoolean(LARGE_CLOCK, value).apply()

    var clock: ClockStyle
        get() = read(CLOCK, ClockStyle.TIME)
        set(value) = write(CLOCK, value)

    var clockPlace: ClockPlace
        get() = read(CLOCK_PLACE, ClockPlace.RIGHT)
        set(value) = write(CLOCK_PLACE, value)

    var names: NameStyle
        get() = read(NAMES, NameStyle.FOCUSED)
        set(value) = write(NAMES, value)

    var cardSize: CardSize
        get() = read(CARD_SIZE, CardSize.MEDIUM)
        set(value) = write(CARD_SIZE, value)

    var cardShape: CardShape
        get() = read(CARD_SHAPE, CardShape.ROUNDED)
        set(value) = write(CARD_SHAPE, value)

    var accent: Accent
        get() = read(ACCENT, Accent.CARD)
        set(value) = write(ACCENT, value)

    var motion: Motion
        get() = read(MOTION, Motion.CALM)
        set(value) = write(MOTION, value)

    var sky: SkyEffect
        get() = read(SKY, SkyEffect.METEORS)
        set(value) = write(SKY, value)

    fun best(game: Game): Int = store.getInt(bestKey(game), 0)

    fun saveBest(game: Game, score: Int) = store.edit().putInt(bestKey(game), score).apply()

    private fun bestKey(game: Game) = "${game.id}_best"

    /** Back to the original look. Docks, hidden apps and best scores stay. */
    fun resetLook() = store.edit().apply { LOOK.forEach(::remove) }.apply()

    private inline fun <reified T : Enum<T>> read(key: String, default: T): T {
        val name = store.getString(key, null)
        return enumValues<T>().find { it.name == name } ?: default
    }

    private fun write(key: String, value: Enum<*>) = store.edit().putString(key, value.name).apply()

    companion object {
        const val DOCK = "dock"
        const val DOCK_COUNT = "dock_count"
        const val INTRO_SEEN = "intro_seen"
        const val ON_SCREEN_SINCE = "on_screen_since"
        const val HIDDEN = "hidden"
        const val WALLPAPER = "wallpaper"
        const val DIM = "dim"
        const val DOCK_GLASS = "dock_glass"
        const val CLOCK = "clock"
        const val CLOCK_PLACE = "clock_place"
        const val LARGE_CLOCK = "large_clock"
        const val NAMES = "names"
        const val CARD_SIZE = "card_size"
        const val CARD_SHAPE = "card_shape"
        const val ACCENT = "accent"
        const val MOTION = "motion"
        const val SKY = "sky"
        private val LOOK = listOf(
            DIM, DOCK_GLASS, CLOCK, CLOCK_PLACE, LARGE_CLOCK, NAMES, CARD_SIZE, CARD_SHAPE, ACCENT, MOTION, SKY,
        )

        const val BUNDLED = ""
        val DIM_LEVELS = listOf(0, 20, 40, 60)
    }
}
