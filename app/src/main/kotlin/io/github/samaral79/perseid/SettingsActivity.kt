package io.github.samaral79.perseid

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.samaral79.perseid.shared.cycle
import io.github.samaral79.perseid.shared.dp
import kotlin.concurrent.thread

/** A side panel over the home screen, so changes can be seen as they are made. */
class SettingsActivity : Activity() {
    private enum class Page { MAIN, WALLPAPER, APPS }

    /** [act] gets -1 for left, 1 for right or OK. Rows that only open something ignore left and right. */
    private class Row(
        val label: String,
        val value: () -> String = { "" },
        val steps: Boolean = false,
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
            setPadding(dp(16), dp(20), dp(16), dp(12))
        }
        title = TextView(this).apply {
            textSize = 20f
            setTextColor(Color.WHITE)
            setPadding(dp(14), 0, 0, dp(12))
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
        title.setText(
            when (next) {
                Page.MAIN -> R.string.app_name
                Page.WALLPAPER -> R.string.wallpaper
                Page.APPS -> R.string.apps_in_grid
            }
        )
        val rows = when (next) {
            Page.MAIN -> mainRows()
            Page.WALLPAPER -> wallpaperRows()
            Page.APPS -> appRows()
        }
        list.removeAllViews()
        rows.forEach { list.addView(view(it), LinearLayout.LayoutParams(MATCH_PARENT, list.dp(48)).apply {
            bottomMargin = list.dp(4)
        }) }
        list.getChildAt(focus.coerceIn(0, list.childCount - 1)).requestFocus()
    }

    private fun mainRows() = listOf(
        Row(getString(R.string.wallpaper), { wallpaperName(prefs.wallpaper) }) { show(Page.WALLPAPER) },
        Row(getString(R.string.dim), {
            if (prefs.dim == 0) getString(R.string.off) else "${prefs.dim}%"
        }, steps = true) { prefs.dim = Prefs.DIM_LEVELS.cycle(prefs.dim, it) },
        Row(getString(R.string.docks), { prefs.dockCount.toString() }, steps = true) {
            prefs.dockCount = Dock.COUNTS.cycle(prefs.dockCount, it)
        },
        Row(getString(R.string.dock_background), {
            getString(if (prefs.dockGlass) R.string.glass else R.string.none)
        }, steps = true) { prefs.dockGlass = !prefs.dockGlass },
        Row(getString(R.string.app_names), {
            getString(
                when (prefs.names) {
                    NameStyle.FOCUSED -> R.string.names_focused
                    NameStyle.ALWAYS -> R.string.names_always
                    NameStyle.NEVER -> R.string.names_never
                }
            )
        }, steps = true) { prefs.names = NameStyle.entries.cycle(prefs.names, it) },
        Row(getString(R.string.clock), {
            getString(
                when (prefs.clock) {
                    ClockStyle.TIME -> R.string.clock_time
                    ClockStyle.DATE_AND_TIME -> R.string.clock_date
                    ClockStyle.HIDDEN -> R.string.off
                }
            )
        }, steps = true) { prefs.clock = ClockStyle.entries.cycle(prefs.clock, it) },
        Row(getString(R.string.apps_in_grid), {
            prefs.hidden.size.let { if (it == 0) "" else getString(R.string.hidden_count, it) }
        }) { if (apps.isNotEmpty()) show(Page.APPS) },
        Row(getString(if (isFireTv) R.string.fire_tv_settings else R.string.device_settings), { "↗" }) {
            openDeviceSettings()
        },
    )

    private fun wallpaperRows(): List<Row> {
        val bundled = wallpaperRow(Prefs.BUNDLED)
        if (checkSelfPermission(picturesPermission) != PackageManager.PERMISSION_GRANTED) {
            return listOf(bundled, Row(getString(R.string.allow_pictures)) {
                requestPermissions(arrayOf(picturesPermission), 0)
            })
        }
        val pictures = Wallpaper.available()
        if (pictures.isEmpty()) {
            return listOf(bundled, Row(getString(R.string.no_pictures)) { show(Page.WALLPAPER, 1) })
        }
        return listOf(bundled) + pictures.map(::wallpaperRow)
    }

    private fun wallpaperRow(name: String) =
        Row(wallpaperName(name), { if (name == currentWallpaper()) "✓" else "" }) { prefs.wallpaper = name }

    /** The chosen picture may be missing, in which case the bundled one is showing. */
    private fun currentWallpaper() =
        prefs.wallpaper.takeIf { it in Wallpaper.available() } ?: Prefs.BUNDLED

    private fun wallpaperName(name: String) =
        if (name == Prefs.BUNDLED || name !in Wallpaper.available()) getString(R.string.bundled_wallpaper)
        else name.substringBeforeLast('.')

    private fun appRows() = apps.map { app ->
        Row(app.label, {
            getString(if (app.id in prefs.hidden) R.string.hidden else R.string.shown)
        }, steps = true) {
            prefs.hidden = if (app.id in prefs.hidden) prefs.hidden - app.id else prefs.hidden + app.id
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        if (page == Page.WALLPAPER) show(Page.WALLPAPER, 1)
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
        val label = text(row.label, Color.WHITE)
        val value = text(row.value(), SOFT_WHITE)
        tag = { value.text = row.value() }
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        defaultFocusHighlightEnabled = false
        setBackgroundResource(R.drawable.menu_item)
        setPadding(dp(14), 0, dp(14), 0)
        addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(value)
        setOnFocusChangeListener { _, focused ->
            label.setTextColor(if (focused) Color.BLACK else Color.WHITE)
            value.setTextColor(if (focused) SOFT_BLACK else SOFT_WHITE)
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

    @Suppress("UNCHECKED_CAST")
    private fun refreshValues() {
        for (i in 0 until list.childCount) (list.getChildAt(i).tag as () -> Unit)()
    }

    private fun View.text(content: String, color: Int) = TextView(context).apply {
        text = content
        textSize = 15f
        isSingleLine = true
        setTextColor(color)
    }

    private companion object {
        const val SOFT_WHITE = 0x99FFFFFF.toInt()
        const val SOFT_BLACK = 0x99000000.toInt()
        val isFireTv = Build.MANUFACTURER == "Amazon"
        val picturesPermission =
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
            else Manifest.permission.READ_EXTERNAL_STORAGE
    }
}
