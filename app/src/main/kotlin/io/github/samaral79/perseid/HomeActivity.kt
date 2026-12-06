package io.github.samaral79.perseid

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Bundle
import android.text.format.DateFormat
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import io.github.samaral79.perseid.shared.GlassLayout
import io.github.samaral79.perseid.shared.dp
import java.util.concurrent.Executors

class HomeActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val prefs by lazy { Prefs(this) }

    private lateinit var blur: ImageView
    private lateinit var dock: GlassLayout
    private lateinit var gridScroll: ScrollView
    private lateinit var grid: GridLayout
    private lateinit var hint: TextView

    private var apps: List<AppEntry> = emptyList()
    private var dockIds: List<String> = emptyList()
    private var gridOpen = false
    private var wallpaperLoaded = false // only touched on the worker
    private var moving: TileView? = null

    /** Applies changes while the settings panel is still open on top of us. */
    private val prefChanges = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            Prefs.WALLPAPER -> loadWallpaper()
            Prefs.HIDDEN, Prefs.NAMES -> render()
            Prefs.DIM, Prefs.DOCK_GLASS, Prefs.CLOCK -> applyLook()
        }
    }

    private val packageChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // An update removes and re-adds the app; only react once it is back.
            if (!intent.getBooleanExtra(Intent.EXTRA_REPLACING, false) ||
                intent.action == Intent.ACTION_PACKAGE_ADDED
            ) loadApps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)
        blur = findViewById(R.id.wallpaper_blur)
        dock = findViewById(R.id.dock)
        gridScroll = findViewById(R.id.grid_scroll)
        grid = findViewById(R.id.grid)
        hint = findViewById(R.id.hint)
        grid.columnCount = COLUMNS
        dock.visibility = View.INVISIBLE
        showHint()
        applyLook()
        prefs.store.registerOnSharedPreferenceChangeListener(prefChanges)

        registerReceiver(packageChanges, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        loadApps()
    }

    override fun onStart() {
        super.onStart()
        loadWallpaper()
    }

    override fun onDestroy() {
        unregisterReceiver(packageChanges)
        prefs.store.unregisterOnSharedPreferenceChangeListener(prefChanges)
        worker.shutdownNow()
        super.onDestroy()
    }

    /** Home was pressed while we are already showing. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        stopMoving()
        closeGrid()
    }

    // Loading

    private fun loadWallpaper() {
        val size = resources.displayMetrics
        worker.execute {
            if (!Wallpaper.refresh(applicationContext) && wallpaperLoaded) return@execute
            wallpaperLoaded = true
            val wallpaper = Wallpaper.load(applicationContext, size.widthPixels, size.heightPixels)
            runOnUiThread {
                findViewById<ImageView>(R.id.wallpaper).setImageBitmap(wallpaper.sharp)
                blur.setImageBitmap(wallpaper.blurred)
                dock.backdrop = wallpaper.blurred
            }
        }
    }

    private fun loadApps() {
        worker.execute {
            val loaded = Apps.load(applicationContext)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                apps = loaded
                dockIds = prefs.dock ?: Dock.initial(
                    loaded.map { it.id },
                    loaded.filter { it.userInstalled }.map { it.id }.toSet(),
                )
                render()
            }
        }
    }

    private fun saveDock(ids: List<String>) {
        dockIds = ids
        prefs.dock = ids
    }

    // Showing

    private fun applyLook() {
        findViewById<View>(R.id.dim).alpha = prefs.dim / 100f
        dock.glass = prefs.dockGlass
        val clock = findViewById<TextClock>(R.id.clock)
        clock.visibility = if (prefs.clock == ClockStyle.HIDDEN) View.GONE else View.VISIBLE
        val locale = resources.configuration.locales[0]
        val date = if (prefs.clock == ClockStyle.DATE_AND_TIME) "EEEdMMM" else ""
        clock.format24Hour = DateFormat.getBestDateTimePattern(locale, date + "Hm")
        clock.format12Hour = DateFormat.getBestDateTimePattern(locale, date + "hm")
    }

    private fun render(focusId: String? = focusedTile()?.app?.id) {
        moving = null
        showHint()
        val byId = apps.associateBy { it.id }
        dock.removeAllViews()
        dockIds.mapNotNull { byId[it] }.take(Dock.SIZE).forEach { app ->
            dock.addView(tile(app), LinearLayout.LayoutParams(WRAP, WRAP).apply {
                marginStart = dock.dp(GAP / 2)
                marginEnd = dock.dp(GAP / 2)
            })
        }
        grid.removeAllViews()
        val hidden = prefs.hidden
        apps.filter { it.id !in hidden }.forEach { app ->
            grid.addView(tile(app), GridLayout.LayoutParams().apply {
                setMargins(grid.dp(GAP / 2), 0, grid.dp(GAP / 2), grid.dp(GAP / 2))
            })
        }
        dock.visibility = if (dock.childCount == 0) View.INVISIBLE else View.VISIBLE

        if (dock.childCount == 0) gridOpen = true
        // Wait for layout: the grid is placed below the dock's final height.
        dock.post { if (gridOpen) openGrid(focusId) else closeGrid(focusId) }
    }

    private fun tile(app: AppEntry) = TileView(this, app, prefs.names).apply {
        setOnClickListener { launch(app) }
        setOnLongClickListener { showMenu(this); true }
    }

    private fun openGrid(focusId: String? = null, column: Int = 0) {
        if (grid.childCount == 0) return
        gridOpen = true
        val top = dock.dp(GRID_DOCK_TOP)
        gridScroll.layoutParams = (gridScroll.layoutParams as FrameLayout.LayoutParams).apply {
            topMargin = if (dock.childCount == 0) top else top + dock.height
        }
        gridScroll.visibility = View.VISIBLE
        animate(blur, alpha = 1f)
        animate(gridScroll, alpha = 1f)
        animate(hint, alpha = 0f)
        slideDock((top - dock.top).toFloat())
        focus(grid.tiles().find { it.app.id == focusId } ?: grid.tiles()[column.coerceAtMost(grid.childCount - 1)])
    }

    private fun closeGrid(focusId: String? = null) {
        if (dock.childCount == 0) return
        gridOpen = false
        focus(dock.tiles().find { it.app.id == focusId } ?: dock.tiles().first())
        animate(blur, alpha = 0f)
        animate(hint, alpha = 1f)
        gridScroll.animate().alpha(0f).setDuration(DURATION)
            .withEndAction { if (!gridOpen) gridScroll.visibility = View.INVISIBLE }.start()
        slideDock(0f)
    }

    private fun slideDock(offset: Float) {
        dock.animate().translationY(offset).setDuration(DURATION)
            .setInterpolator(DecelerateInterpolator(1.6f))
            .setUpdateListener { dock.invalidate() } // keep the glass aligned with the wallpaper
            .start()
    }

    private fun animate(view: View, alpha: Float) {
        view.animate().alpha(alpha).setDuration(DURATION).withEndAction(null).start()
    }

    private fun focus(tile: TileView) {
        tile.requestFocus()
        if (tile.parent === grid) {
            gridScroll.post { gridScroll.smoothScrollTo(0, tile.top - (gridScroll.height - tile.height) / 2) }
        }
    }

    private fun showHint() {
        hint.text = if (moving != null) getString(R.string.move_hint) else getString(R.string.all_apps) + "  ▾"
    }

    // Remote control

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val direction = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> Direction.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> Direction.RIGHT
            KeyEvent.KEYCODE_DPAD_UP -> Direction.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> Direction.DOWN
            else -> null
        }
        if (moving != null) {
            if (event.action == KeyEvent.ACTION_DOWN) when {
                direction == Direction.LEFT -> moveTile(-1)
                direction == Direction.RIGHT -> moveTile(1)
            }
            val finish = event.keyCode in FINISH_KEYS
            if (finish && event.action == KeyEvent.ACTION_UP) stopMoving()
            if (direction != null || finish) return true
        }
        if (direction != null) {
            if (event.action == KeyEvent.ACTION_DOWN) navigate(direction)
            return true
        }
        if (event.keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_UP) focusedTile()?.let(::showMenu)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun navigate(direction: Direction) {
        val tile = focusedTile()
        if (tile == null) {
            (if (gridOpen) grid else dock).tiles().firstOrNull()?.let(::focus)
            return
        }
        if (tile.parent === dock) {
            val index = dock.indexOfChild(tile)
            when (direction) {
                Direction.LEFT -> dock.tiles().getOrNull(index - 1)?.let(::focus)
                Direction.RIGHT -> dock.tiles().getOrNull(index + 1)?.let(::focus)
                Direction.DOWN -> openGrid(column = index)
                Direction.UP -> Unit
            }
            return
        }
        val index = grid.indexOfChild(tile)
        when (val next = GridNav.move(index, grid.childCount, COLUMNS, direction)) {
            GridNav.EXIT_TOP -> closeGrid(dock.tiles().getOrNull(index)?.app?.id)
            index -> Unit
            else -> focus(grid.tiles()[next])
        }
    }

    @Deprecated("Enough for a TV remote; predictive back is a touch gesture")
    override fun onBackPressed() {
        when {
            gridOpen && dock.childCount > 0 -> closeGrid()
            !isHome() -> finish()
        }
    }

    private fun isHome(): Boolean {
        if (HomeButtonService.enabled) return true
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, 0)?.activityInfo?.packageName == packageName
    }

    // Actions

    private fun launch(app: AppEntry) {
        // Show the sharp wallpaper behind the settings panel, so changes to it are visible.
        if (app.id == Apps.SETTINGS_ID) closeGrid()
        try {
            startActivity(app.intent)
        } catch (e: ActivityNotFoundException) {
            toast(getString(R.string.cannot_open, app.label))
        } catch (e: SecurityException) {
            toast(getString(R.string.cannot_open, app.label))
        }
    }

    private fun showMenu(tile: TileView) {
        val id = tile.app.id
        val inDock = dock.tiles().any { it.app.id == id }
        val actions = buildList {
            if (tile.parent === dock) add(R.string.move to { startMoving(tile) })
            if (inDock) add(R.string.remove_from_dock to { saveDock(dockIds - id); render() })
            else add(R.string.add_to_dock to { addToDock(id) })
            if (tile.parent === grid && id != Apps.SETTINGS_ID) add(R.string.hide to { prefs.hidden += id })
        }
        MenuDialog(this, tile.app.label, actions).show()
    }

    private fun addToDock(id: String) {
        val visible = dock.tiles().map { it.app.id }
        if (visible.size >= Dock.SIZE) {
            toast(getString(R.string.dock_full))
            return
        }
        saveDock(visible + id)
        render()
    }

    private fun startMoving(tile: TileView) {
        moving = tile
        tile.moving = true
        tile.requestFocus()
        showHint()
    }

    private fun moveTile(step: Int) {
        val tile = moving ?: return
        val before = dock.tiles().map { it.app.id }
        val after = Dock.move(before, tile.app.id, step)
        if (after == before) return
        saveDock(after)
        // Move the neighbour instead, so the focused tile never leaves the window.
        val index = dock.indexOfChild(tile)
        val neighbour = dock.getChildAt(index + step)
        dock.removeView(neighbour)
        dock.addView(neighbour, index)
    }

    private fun stopMoving() {
        moving?.moving = false
        moving = null
        showHint()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun focusedTile() = currentFocus as? TileView

    private fun ViewGroup.tiles(): List<TileView> = List(childCount) { getChildAt(it) as TileView }

    private companion object {
        const val COLUMNS = 6
        const val GAP = 16
        const val GRID_DOCK_TOP = 60
        const val DURATION = 320L
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        val FINISH_KEYS = setOf(
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
        )
    }
}
