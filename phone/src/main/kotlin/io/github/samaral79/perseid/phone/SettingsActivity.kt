package io.github.samaral79.perseid.phone

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import io.github.samaral79.perseid.shared.cycle
import io.github.samaral79.perseid.shared.dp
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

/** A sheet over the home screen, so changes can be seen as they are made. */
class SettingsActivity : Activity() {
    private enum class Page(val title: Int) {
        MAIN(R.string.app_name), WALLPAPER(R.string.wallpaper), APPS(R.string.app_list)
    }

    private class Row(val label: String, val value: () -> String = { "" }, val act: () -> Unit)

    private val prefs by lazy { Prefs(this) }
    private lateinit var title: TextView
    private lateinit var list: ListView
    private var page = Page.MAIN
    private var rows: List<Row> = emptyList()
    private val adapter = RowAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        val root = FrameLayout(this)
        root.setOnClickListener { finish() }
        title = TextView(this).apply {
            textSize = 20f
            setTextColor(Color.WHITE)
            setPadding(dp(16), 0, 0, dp(12))
        }
        list = ListView(this).apply {
            divider = null
            dividerHeight = dp(4)
            isVerticalScrollBarEnabled = false
            setSelector(android.R.color.transparent)
        }
        list.adapter = adapter
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true // taps on the panel must not close it
            setBackgroundResource(R.drawable.menu_background)
            setPadding(dp(14), dp(20), dp(14), dp(14))
            addView(title)
            addView(list, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        val place = FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM)
        root.addView(panel, place)
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            place.setMargins(root.dp(10), bars.top + root.dp(40), root.dp(10), bars.bottom + root.dp(6))
            panel.layoutParams = place
            insets
        }
        setContentView(root)
        show(Page.MAIN)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
            if (page == Page.MAIN) finish() else show(Page.MAIN)
        }
    }

    private fun show(next: Page) {
        page = next
        title.setText(next.title)
        rows = when (next) {
            Page.MAIN -> mainRows()
            Page.WALLPAPER -> wallpaperRows()
            Page.APPS -> appRows()
        }
        adapter.notifyDataSetChanged()
        list.setSelection(0)
    }

    private fun mainRows() = listOf(
        Row(getString(R.string.wallpaper), { getString(name(prefs.wallpaper)) }) { show(Page.WALLPAPER) },
        Row(getString(R.string.dim), { if (prefs.dim == 0) getString(R.string.off) else "${prefs.dim}%" }) {
            prefs.dim = Prefs.DIM_LEVELS.cycle(prefs.dim, 1)
        },
        Row(getString(R.string.dock_background), {
            getString(if (prefs.dockGlass) R.string.glass else R.string.none)
        }) { prefs.dockGlass = !prefs.dockGlass },
        Row(getString(R.string.app_names), { getString(if (prefs.names) R.string.shown else R.string.off) }) {
            prefs.names = !prefs.names
        },
        Row(getString(R.string.clock), {
            getString(
                when (prefs.clock) {
                    ClockStyle.DATE_AND_TIME -> R.string.clock_date
                    ClockStyle.TIME -> R.string.clock_time
                    ClockStyle.HIDDEN -> R.string.off
                }
            )
        }) { prefs.clock = ClockStyle.entries.cycle(prefs.clock, 1) },
        Row(getString(R.string.app_list), { "›" }) { show(Page.APPS) },
        Row(getString(R.string.default_home), { "↗" }) { open(Settings.ACTION_HOME_SETTINGS) },
        Row(getString(R.string.android_settings), { "↗" }) { open(Settings.ACTION_SETTINGS) },
    )

    private fun name(source: WallpaperSource) = when (source) {
        WallpaperSource.BUNDLED -> R.string.wallpaper_bundled
        WallpaperSource.PHOTO -> R.string.wallpaper_photo
        WallpaperSource.SYSTEM -> R.string.wallpaper_system
    }

    private fun wallpaperRows() = WallpaperSource.entries
        .filter { it != WallpaperSource.PHOTO || prefs.photo.exists() }
        .map { source ->
            Row(getString(name(source)), { if (prefs.wallpaper == source) "✓" else "" }) { prefs.setWallpaper(source) }
        } + Row(getString(R.string.choose_photo)) {
        // Android's photo picker: we only ever see the one photo that is chosen.
        startActivityForResult(Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), PICK_PHOTO)
    }

    private fun appRows() = Apps.all.map { app ->
        Row(app.label, { getString(if (app.id in prefs.hidden) R.string.hidden else R.string.shown) }) {
            prefs.hidden = if (app.id in prefs.hidden) prefs.hidden - app.id else prefs.hidden + app.id
        }
    }

    @Deprecated("The replacement needs a library")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val photo = data?.data
        if (request == PICK_PHOTO && result == RESULT_OK && photo != null) thread { save(photo) }
    }

    private fun save(photo: Uri) {
        val partial = File(prefs.photo.path + ".tmp")
        val saved = try {
            contentResolver.openInputStream(photo)?.use { input -> partial.outputStream().use(input::copyTo) }
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(partial)) { decoder, _, _ ->
                decoder.setTargetSampleSize(16) // just enough to know that it is a working image
            }
            partial.renameTo(prefs.photo)
        } catch (e: IOException) {
            Log.w("Perseid", "Could not copy the photo", e)
            false
        }
        runOnUiThread {
            if (saved) prefs.setWallpaper(WallpaperSource.PHOTO)
            else Toast.makeText(this, R.string.photo_failed, Toast.LENGTH_SHORT).show()
            if (page == Page.WALLPAPER) show(Page.WALLPAPER)
        }
    }

    private fun open(action: String) {
        try {
            startActivity(Intent(action))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, getString(R.string.cannot_open, getString(R.string.android_settings)), Toast.LENGTH_SHORT).show()
        }
    }

    private inner class RowAdapter : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(position: Int) = rows[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, recycled: View?, parent: ViewGroup): View {
            val view = recycled as? LinearLayout ?: newRow()
            val row = rows[position]
            (view.getChildAt(0) as TextView).text = row.label
            (view.getChildAt(1) as TextView).text = row.value()
            view.setOnClickListener {
                row.act()
                notifyDataSetChanged()
            }
            return view
        }

        private fun newRow() = LinearLayout(this@SettingsActivity).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(54)
            setBackgroundResource(R.drawable.row_background)
            setPadding(dp(16), 0, dp(16), 0)
            addView(text(Color.WHITE), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(text(0x99FFFFFF.toInt()))
        }

        private fun text(color: Int) = TextView(this@SettingsActivity).apply {
            textSize = 16f
            isSingleLine = true
            setTextColor(color)
        }
    }

    private companion object {
        const val PICK_PHOTO = 1
    }
}
