package io.github.samaral79.perseid

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Outline
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.samaral79.perseid.shared.SkyEffect
import io.github.samaral79.perseid.shared.cycle
import io.github.samaral79.perseid.shared.dp
import kotlin.concurrent.thread

/** A side panel over the home screen, so changes can be seen as they are made. */
class SettingsActivity : Activity() {
    private enum class Page(val title: Int) {
        MAIN(R.string.settings),
        WALLPAPER(R.string.wallpaper_and_sky),
        CARDS(R.string.cards),
        DOCKS(R.string.docks),
        CLOCK(R.string.clock),
        APPS(R.string.apps_in_grid),
    }

    /** [act] gets -1 for left, 1 for right or OK. Rows that only open something ignore left and right. */
    private class Row(
        val label: String,
        val value: () -> String = { "" },
        val steps: Boolean = false,
        /** Shown after the value: where the row leads, or that it is the one in use. */
        val icon: () -> Int = { 0 },
        /** A wallpaper to show in small before the label. */
        val picture: String? = null,
        val act: (Int) -> Unit,
    )

    private val prefs by lazy { Prefs(this) }
    private lateinit var title: TextView
    private lateinit var list: LinearLayout
    private var page = Page.MAIN
    private var mainFocus = 0
    private var apps: List<AppEntry> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.menu_background)
            setPadding(dp(16), dp(20), dp(16), dp(16))
        }
        title = TextView(this).apply {
            textSize = 20f
            setTextColor(getColor(R.color.text_primary))
            setPadding(dp(12), 0, 0, dp(12))
        }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            isFocusable = false
            isVerticalScrollBarEnabled = false
            addView(list)
        }
        panel.addView(title)
        panel.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        root.addView(panel, FrameLayout.LayoutParams(root.dp(380), MATCH_PARENT, Gravity.END).apply {
            setMargins(0, root.dp(24), root.dp(24), root.dp(24))
        })
        setContentView(root)
        show(Page.MAIN)
        if (prefs.motion != Motion.OFF) panel.slideIn(0, root.dp(400f))

        thread {
            val loaded = Apps.cached ?: Apps.load(applicationContext)
            runOnUiThread { apps = loaded.filter { it.id != Apps.SETTINGS_ID } }
        }
    }

    @Deprecated("Enough for a TV remote; predictive back is a touch gesture")
    override fun onBackPressed() {
        if (page == Page.MAIN) finish() else show(Page.MAIN, mainFocus)
    }

    private fun show(next: Page, focus: Int = 0) {
        if (page == Page.MAIN) mainFocus = list.indexOfChild(currentFocus).coerceAtLeast(0)
        page = next
        title.setText(next.title)
        val rows = when (next) {
            Page.MAIN -> mainRows()
            Page.WALLPAPER -> wallpaperRows()
            Page.CARDS -> cardRows()
            Page.DOCKS -> dockRows()
            Page.CLOCK -> clockRows()
            Page.APPS -> appRows()
        }
        list.removeAllViews()
        rows.forEach { list.addView(view(it), LinearLayout.LayoutParams(MATCH_PARENT, list.dp(48)).apply {
            bottomMargin = list.dp(4)
        }) }
        list.getChildAt(focus.coerceIn(0, list.childCount - 1)).requestFocus()
        if (prefs.motion == Motion.FULL) {
            for (i in 0 until list.childCount) list.getChildAt(i).slideIn(minOf(i, 9) * 35L, list.dp(70f))
        }
    }

    private fun mainRows() = listOf(
        Row(getString(R.string.wallpaper_and_sky), { wallpaperName(prefs.wallpaper) }, icon = MORE) { show(Page.WALLPAPER) },
        Row(getString(R.string.cards), icon = MORE) { show(Page.CARDS) },
        Row(getString(R.string.docks), { prefs.dockCount.toString() }, icon = MORE) { show(Page.DOCKS) },
        Row(getString(R.string.clock), { getString(name(prefs.clock)) }, icon = MORE) { show(Page.CLOCK) },
        choice(R.string.motion, { prefs.motion }, { prefs.motion = it }, ::name),
        Row(getString(R.string.apps_in_grid), {
            prefs.hidden.size.let { if (it == 0) "" else getString(R.string.hidden_count, it) }
        }, icon = MORE) { if (apps.isNotEmpty()) show(Page.APPS) },
        Row(getString(R.string.reset_look)) { prefs.resetLook() },
        Row(getString(if (isFireTv) R.string.fire_tv_settings else R.string.device_settings), icon = { R.drawable.ic_open }) {
            openDeviceSettings()
        },
    )

    private fun cardRows() = listOf(
        choice(R.string.card_size, { prefs.cardSize }, { prefs.cardSize = it }, ::name),
        choice(R.string.card_shape, { prefs.cardShape }, { prefs.cardShape = it }, ::name),
        choice(R.string.accent, { prefs.accent }, { prefs.accent = it }, ::name),
        choice(R.string.app_names, { prefs.names }, { prefs.names = it }, ::name),
    )

    private fun dockRows() = listOf(
        Row(getString(R.string.dock_count), { prefs.dockCount.toString() }, steps = true) {
            prefs.dockCount = Dock.COUNTS.cycle(prefs.dockCount, it)
        },
        Row(getString(R.string.dock_background), {
            getString(if (prefs.dockGlass) R.string.glass else R.string.none)
        }, steps = true) { prefs.dockGlass = !prefs.dockGlass },
    )

    private fun clockRows() = listOf(
        choice(R.string.clock_shows, { prefs.clock }, { prefs.clock = it }, ::name),
        choice(R.string.clock_place, { prefs.clockPlace }, { prefs.clockPlace = it }, ::name),
        Row(getString(R.string.clock_size), {
            getString(if (prefs.largeClock) R.string.large else R.string.small)
        }, steps = true) { prefs.largeClock = !prefs.largeClock },
    )

    /** A row that steps through all values of an enum. */
    private inline fun <reified T : Enum<T>> choice(
        label: Int, crossinline get: () -> T, crossinline set: (T) -> Unit, crossinline name: (T) -> Int,
    ) = Row(getString(label), { getString(name(get())) }, steps = true) { set(enumValues<T>().toList().cycle(get(), it)) }

    private fun name(value: Motion) = when (value) {
        Motion.FULL -> R.string.motion_full
        Motion.CALM -> R.string.motion_calm
        Motion.OFF -> R.string.off
    }

    private fun name(value: SkyEffect) = when (value) {
        SkyEffect.METEORS -> R.string.sky_meteors
        SkyEffect.SNOW -> R.string.sky_snow
        SkyEffect.RAIN -> R.string.sky_rain
        SkyEffect.FIREFLIES -> R.string.sky_fireflies
        SkyEffect.OFF -> R.string.off
    }

    private fun name(value: CardSize) = when (value) {
        CardSize.SMALL -> R.string.small
        CardSize.MEDIUM -> R.string.medium
        CardSize.LARGE -> R.string.large
    }

    private fun name(value: CardShape) = when (value) {
        CardShape.ROUNDED -> R.string.shape_rounded
        CardShape.ROUND -> R.string.shape_round
        CardShape.SQUARE -> R.string.shape_square
    }

    private fun name(value: Accent) = when (value) {
        Accent.CARD -> R.string.accent_card
        Accent.WHITE -> R.string.accent_white
        Accent.BLUE -> R.string.accent_blue
        Accent.PURPLE -> R.string.accent_purple
        Accent.PINK -> R.string.accent_pink
        Accent.ORANGE -> R.string.accent_orange
        Accent.GREEN -> R.string.accent_green
    }

    private fun name(value: NameStyle) = when (value) {
        NameStyle.FOCUSED -> R.string.names_focused
        NameStyle.ALWAYS -> R.string.names_always
        NameStyle.NEVER -> R.string.names_never
    }

    private fun name(value: ClockStyle) = when (value) {
        ClockStyle.TIME -> R.string.clock_time
        ClockStyle.DATE_AND_TIME -> R.string.clock_date
        ClockStyle.HIDDEN -> R.string.off
    }

    private fun name(value: ClockPlace) = when (value) {
        ClockPlace.RIGHT -> R.string.place_right
        ClockPlace.CENTER -> R.string.place_center
        ClockPlace.LEFT -> R.string.place_left
    }

    private fun wallpaperRows(): List<Row> = listOf(
        choice(R.string.sky, { prefs.sky }, { prefs.sky = it }, ::name),
        Row(getString(R.string.dim), {
            if (prefs.dim == 0) getString(R.string.off) else "${prefs.dim}%"
        }, steps = true) { prefs.dim = Prefs.DIM_LEVELS.cycle(prefs.dim, it) },
        wallpaperRow(Prefs.BUNDLED),
    ) + pictureRows()

    private fun pictureRows(): List<Row> {
        if (checkSelfPermission(picturesPermission) != PackageManager.PERMISSION_GRANTED) {
            return listOf(Row(getString(R.string.allow_pictures)) { requestPermissions(arrayOf(picturesPermission), 0) })
        }
        return Wallpaper.available().map(::wallpaperRow)
            .ifEmpty { listOf(Row(getString(R.string.no_pictures)) { show(Page.WALLPAPER, PICTURES_FROM) }) }
    }

    private fun wallpaperRow(name: String) =
        Row(
            wallpaperName(name),
            icon = { if (name == currentWallpaper()) R.drawable.ic_check else 0 },
            picture = name,
        ) { prefs.wallpaper = name }

    /** The chosen picture may be missing, in which case the bundled one is showing. */
    private fun currentWallpaper() =
        prefs.wallpaper.takeIf { it in Wallpaper.available() } ?: Prefs.BUNDLED

    private fun wallpaperName(name: String) =
        if (name == Prefs.BUNDLED || name !in Wallpaper.available()) getString(R.string.bundled_wallpaper)
        else name.substringBeforeLast('.').replace(Regex("[-_]+"), " ").trim().replaceFirstChar(Char::uppercase)

    private fun appRows() = apps.map { app ->
        Row(app.label, {
            getString(if (app.id in prefs.hidden) R.string.hidden else R.string.shown)
        }, steps = true) {
            prefs.hidden = if (app.id in prefs.hidden) prefs.hidden - app.id else prefs.hidden + app.id
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        if (page == Page.WALLPAPER) show(Page.WALLPAPER, PICTURES_FROM)
    }

    private fun openDeviceSettings() {
        HomeButtonService.expectSettings()
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, getString(R.string.cannot_open, getString(R.string.device_settings)), Toast.LENGTH_SHORT).show()
        }
    }

    private fun view(row: Row) = LinearLayout(this).apply {
        val label = text(row.label, R.color.text_primary)
        val value = text(row.value(), R.color.text_secondary)
        val icon = ImageView(context)
        fun showIcon() {
            val drawable = row.icon()
            icon.setImageResource(drawable)
            icon.visibility = if (drawable == 0) View.GONE else View.VISIBLE
            // The star marks the one in use; everything else is quiet.
            val quiet = if (isFocused) R.color.text_on_light else R.color.text_secondary
            icon.setColorFilter(getColor(if (drawable == R.drawable.ic_check && !isFocused) R.color.star else quiet))
        }
        showIcon()
        tag = {
            showIcon()
            val now = row.value()
            if (now != value.text.toString()) {
                value.text = now
                if (prefs.motion == Motion.FULL) value.bump()
            }
        }
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        defaultFocusHighlightEnabled = false
        setBackgroundResource(R.drawable.menu_item)
        setPadding(dp(12), 0, dp(12), 0)
        if (row.picture != null) addView(thumbnail(row.picture), LinearLayout.LayoutParams(dp(56), dp(32)).apply { marginEnd = dp(12) })
        addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(value)
        addView(icon, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(8) })
        setOnFocusChangeListener { _, focused ->
            label.setTextColor(getColor(if (focused) R.color.ink_deep else R.color.text_primary))
            value.setTextColor(getColor(if (focused) R.color.text_on_light else R.color.text_secondary))
            showIcon()
        }
        fun act(step: Int) {
            row.act(step)
            refreshValues()
        }
        setOnClickListener { act(1) }
        setOnKeyListener { _, key, event ->
            val step = when (key) {
                KeyEvent.KEYCODE_DPAD_LEFT -> -1
                KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                else -> return@setOnKeyListener false
            }
            if (row.steps && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) act(step)
            true
        }
    }

    private fun thumbnail(name: String) = ImageView(this).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, dp(4f))
        }
        thread {
            val small = Wallpaper.thumbnail(applicationContext, name, dp(56), dp(32))
            runOnUiThread { setImageBitmap(small) }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun refreshValues() {
        for (i in 0 until list.childCount) (list.getChildAt(i).tag as () -> Unit)()
    }

    private fun View.text(content: String, color: Int) = TextView(context).apply {
        text = content
        textSize = 15f
        isSingleLine = true
        setTextColor(getColor(color))
    }

    private companion object {
        /** Where the pictures start on the wallpaper page. */
        const val PICTURES_FROM = 3
        val MORE = { R.drawable.ic_chevron_right }
        val isFireTv = Build.MANUFACTURER == "Amazon"
        val picturesPermission =
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
            else Manifest.permission.READ_EXTERNAL_STORAGE
    }
}
