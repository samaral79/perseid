package io.github.samaral79.perseid

import android.app.Activity
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import io.github.samaral79.perseid.shared.Direction
import io.github.samaral79.perseid.shared.GlassLayout
import io.github.samaral79.perseid.shared.SkyEffect
import io.github.samaral79.perseid.shared.SkyView
import io.github.samaral79.perseid.shared.cycle
import io.github.samaral79.perseid.shared.dp
import java.util.concurrent.Executors
import kotlin.math.sin

class HomeActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val prefs by lazy { Prefs(this) }

    private lateinit var wallpaper: ImageView
    private lateinit var sky: SkyView
    private lateinit var clock: TextClock
    private lateinit var blur: ImageView
    private lateinit var dock: GlassLayout
    private lateinit var gridScroll: ScrollView
    private lateinit var grid: GridLayout
    private lateinit var footer: View
    private lateinit var dots: DotsView
    private lateinit var hint: TextView
    private lateinit var trail: TrailView

    private var apps: List<AppEntry> = emptyList()
    private var docks: List<List<String>> = emptyList()
    private var page = 0
    private var gridOpen = false
    private var wallpaperLoaded = false // only touched on the worker
    private var moving: TileView? = null
    private var launched: TileView? = null
    private var entered = false
    private var intro: Intro? = null
    private var introView: IntroView? = null
    private var style = lazy { TileStyle(prefs) }

    /** Applies changes while the settings panel is still open on top of us. */
    private val prefChanges = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            Prefs.WALLPAPER -> loadWallpaper()
            Prefs.HIDDEN, Prefs.DOCK_COUNT -> render()
            Prefs.NAMES, Prefs.CARD_SIZE, Prefs.CARD_SHAPE, Prefs.ACCENT, Prefs.MOTION -> {
                style = lazy { TileStyle(prefs) }
                applyLook()
                render()
            }
            Prefs.DIM, Prefs.DOCK_GLASS, Prefs.SKY, Prefs.CLOCK, Prefs.CLOCK_PLACE, Prefs.LARGE_CLOCK -> applyLook()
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
        wallpaper = findViewById(R.id.wallpaper)
        sky = findViewById(R.id.sky)
        clock = findViewById(R.id.clock)
        blur = findViewById(R.id.wallpaper_blur)
        dock = findViewById(R.id.dock)
        gridScroll = findViewById(R.id.grid_scroll)
        grid = findViewById(R.id.grid)
        footer = findViewById(R.id.footer)
        dots = findViewById(R.id.dots)
        hint = findViewById(R.id.hint)
        trail = findViewById(R.id.trail)
        grid.columnCount = COLUMNS
        // Cards may glow past the sides of the grid, but not over the dock above it.
        gridScroll.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            gridScroll.clipBounds = Rect(0, 0, right - left, bottom - top)
        }
        dock.visibility = View.INVISIBLE
        gridOpen = intent.getBooleanExtra(EXTRA_SHOW_APPS, false)
        showHint()
        applyLook()
        if (Intro.isNew(this, prefs)) startIntro() else prefs.introSeen = true
        // The wallpaper breathes very slowly, in step with the sky.
        sky.onFrame = { time ->
            if (full()) {
                val scale = DEPTH_SCALE + 0.02f * sin(time * 0.25f)
                wallpaper.scaleX = scale
                wallpaper.scaleY = scale
            }
        }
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
        if (entered && !gridOpen && full()) enterDock()
    }

    /** Not in onStart: a translucent screen never stops us, and the card would stay hidden. */
    override fun onResume() {
        super.onResume()
        launched?.restore()
        launched = null
    }

    override fun onDestroy() {
        unregisterReceiver(packageChanges)
        prefs.store.unregisterOnSharedPreferenceChangeListener(prefChanges)
        worker.shutdownNow()
        super.onDestroy()
    }

    /** Home or Apps was pressed while we are already running. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (apps.isEmpty()) return // still loading
        if (intro != null) {
            if (gridOpen) closeGrid()
            if (intro?.step == IntroStep.RETURN) nextIntroStep()
            return
        }
        stopMoving()
        if (intent.getBooleanExtra(EXTRA_SHOW_APPS, false)) {
            openGrid()
        } else {
            val idle = !gridOpen && page == 0 && hasWindowFocus()
            if (page != 0) showPage(0, focusLast = false)
            closeGrid()
            if (idle) dock.tiles().forEachIndexed { i, tile -> tile.hop(i * 45L) }
        }
    }

    // Loading

    private fun loadWallpaper() {
        val size = resources.displayMetrics
        worker.execute {
            if (!Wallpaper.refresh(applicationContext) && wallpaperLoaded) return@execute
            wallpaperLoaded = true
            val wallpaper = Wallpaper.load(applicationContext, size.widthPixels, size.heightPixels)
            runOnUiThread {
                this.wallpaper.setImageBitmap(wallpaper.sharp)
                if (prefs.motion != Motion.OFF) {
                    this.wallpaper.alpha = 0f
                    this.wallpaper.animate().alpha(1f).setDuration(700).start()
                }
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
                docks = prefs.docks ?: listOf(
                    Dock.initial(
                        loaded.map { it.id },
                        loaded.filter { it.userInstalled }.map { it.id }.toSet(),
                    )
                ).also {
                    // Saved, or it would rearrange itself with every new app. While there is nothing
                    // to put in it, the first app installed should still find its way there.
                    if (it.first().isNotEmpty()) prefs.docks = it
                }
                render()
                if (!entered && !gridOpen && !onIntroTitle()) enterDock()
                entered = true
            }
        }
    }

    /** The docks on screen, with only the apps that are installed. */
    private fun shownDocks(): List<List<String>> {
        val installed = apps.map { it.id }.toSet()
        return List(prefs.dockCount) { i -> docks.getOrElse(i) { emptyList() }.filter { it in installed } }
    }

    private fun saveDocks(shown: List<List<String>>) {
        docks = shown + docks.drop(shown.size)
        prefs.docks = docks
    }

    // Showing

    private fun applyLook() {
        findViewById<View>(R.id.dim).alpha = prefs.dim / 100f
        dock.glass = prefs.dockGlass
        // The glass curves around the cards at an even distance.
        dock.radius = dock.dp(prefs.cardShape.radius + DOCK_PADDING)
        dock.setPadding(dock.dp(8), dock.dp(DOCK_PADDING).toInt(), dock.dp(8), dock.dp(if (prefs.names == NameStyle.NEVER) DOCK_PADDING else 4f).toInt())
        sky.effect = if (prefs.motion == Motion.OFF) SkyEffect.OFF else prefs.sky
        // Slightly larger than the screen, so it has room to move.
        val scale = if (full()) DEPTH_SCALE else 1f
        for (view in listOf(wallpaper, blur)) {
            view.scaleX = scale
            view.scaleY = scale
            if (!full()) {
                view.translationX = 0f
                view.translationY = 0f
            }
        }
        val large = prefs.largeClock
        clock.textSize = if (large) 68f else 20f
        clock.typeface = Typeface.create(if (large) "sans-serif-thin" else "sans-serif-medium", Typeface.NORMAL)
        clock.layoutParams = (clock.layoutParams as FrameLayout.LayoutParams).apply {
            gravity = Gravity.TOP or when (prefs.clockPlace) {
                ClockPlace.LEFT -> Gravity.START
                ClockPlace.CENTER -> Gravity.CENTER_HORIZONTAL
                ClockPlace.RIGHT -> Gravity.END
            }
        }
        clock.alpha = if (large && gridOpen) 0f else 1f
        clock.visibility = if (prefs.clock == ClockStyle.HIDDEN) View.GONE else View.VISIBLE
        val locale = resources.configuration.locales[0]
        val date = if (prefs.clock == ClockStyle.DATE_AND_TIME) "EEEdMMM" else ""
        clock.format24Hour = DateFormat.getBestDateTimePattern(locale, date + "Hm")
        clock.format12Hour = DateFormat.getBestDateTimePattern(locale, date + "hm")
    }

    private fun render(focusId: String? = focusedTile()?.app?.id) {
        renderDock()
        grid.removeAllViews()
        val hidden = prefs.hidden
        apps.filter { it.id !in hidden }.forEach { app ->
            grid.addView(tile(app), GridLayout.LayoutParams().apply {
                setMargins(grid.dp(GAP / 2), 0, grid.dp(GAP / 2), grid.dp(GAP / 2))
            })
        }
        dock.visibility = if (onIntroTitle()) View.INVISIBLE else View.VISIBLE
        // Wait for layout: the grid is placed below the dock's final height.
        dock.post { if (gridOpen) openGrid(focusId) else closeGrid(focusId) }
    }

    private fun renderDock() {
        page = page.coerceAtMost(prefs.dockCount - 1)
        moving = null
        showHint()
        val byId = apps.associateBy { it.id }
        val shown = shownDocks()[page].take(Dock.SIZE).mapNotNull { byId[it] }.ifEmpty { listOf(Apps.addCard(this)) }
        dock.removeAllViews()
        shown.forEach { app ->
            dock.addView(tile(app), LinearLayout.LayoutParams(WRAP, WRAP).apply {
                marginStart = dock.dp(GAP / 2)
                marginEnd = dock.dp(GAP / 2)
            })
        }
    }

    /** Slides another dock in, as if all of them were side by side. */
    private fun showPage(next: Int, focusLast: Boolean, then: () -> Unit = {}) {
        val from = if (next > page) 1 else -1
        page = next
        renderDock()
        dock.translationX = from * dock.dp(90f)
        dock.alpha = 0.2f
        dock.tiles().forEachIndexed { i, tile ->
            tile.enter((if (from > 0) i else dock.childCount - 1 - i) * 40L, from * dock.dp(260f))
        }
        dock.animate().translationX(0f).alpha(1f).setDuration(time())
            .setInterpolator(Ease)
            .setUpdateListener { dock.invalidate() }
            .start()
        // New views can only take focus once they have a size.
        dock.post {
            if (!gridOpen) focus(if (focusLast) dock.tiles().last() else dock.tiles().first())
            then()
        }
    }

    private fun tile(app: AppEntry) = TileView(this, app, style.value).apply {
        setOnClickListener { if (app.id == Apps.ADD_ID) openGrid() else launch(this) }
        setOnLongClickListener { showMenu(this); true }
    }

    private fun full() = prefs.motion == Motion.FULL

    private fun time() = if (prefs.motion == Motion.OFF) 0L else DURATION

    private fun enterDock() = dock.post { dock.tiles().forEachIndexed { i, tile -> tile.enter(i * if (full()) 55L else 40L) } }

    private fun openGrid(focusId: String? = null, column: Int = 0) {
        if (grid.childCount == 0) return
        if (!gridOpen && full()) {
            grid.tiles().forEachIndexed { i, tile -> tile.enter((i % COLUMNS + i / COLUMNS * 2) * 32L) }
        } else if (!gridOpen && prefs.motion == Motion.CALM) {
            gridScroll.translationY = dock.dp(12f)
            gridScroll.animate().translationY(0f).setInterpolator(Ease)
        }
        gridOpen = true
        if (prefs.largeClock) animate(clock, alpha = 0f)
        val top = dock.dp(GRID_DOCK_TOP)
        gridScroll.layoutParams = (gridScroll.layoutParams as FrameLayout.LayoutParams).apply {
            topMargin = top + dock.height
        }
        gridScroll.visibility = View.VISIBLE
        blur.animate().alpha(1f).setDuration(time()).withEndAction { sky.covered = gridOpen }.start()
        animate(gridScroll, alpha = 1f)
        animate(footer, alpha = 0f)
        slideDock((top - dock.top).toFloat())
        focus(grid.tiles().find { it.app.id == focusId } ?: grid.tiles()[column.coerceAtMost(grid.childCount - 1)])
    }

    private fun closeGrid(focusId: String? = null) {
        gridOpen = false
        sky.covered = false
        val visible = if (onIntroTitle()) 0f else 1f // nothing but the sky behind the title
        animate(clock, alpha = visible)
        focus(dock.tiles().find { it.app.id == focusId } ?: dock.tiles().first())
        animate(blur, alpha = 0f)
        animate(footer, alpha = visible)
        gridScroll.animate().alpha(0f).setDuration(time())
            .withEndAction { if (!gridOpen) gridScroll.visibility = View.INVISIBLE }.start()
        slideDock(0f)
    }

    private fun slideDock(offset: Float) {
        dock.animate().translationY(offset).translationX(0f).alpha(1f).setDuration(time())
            .setInterpolator(if (full()) OvershootInterpolator(0.9f) else Ease)
            .setUpdateListener { dock.invalidate() } // keep the glass aligned with the wallpaper
            .start()
    }

    private fun animate(view: View, alpha: Float) {
        view.animate().alpha(alpha).setDuration(time()).withEndAction(null).start()
    }

    private fun focus(tile: TileView) {
        val from = focusedTile()
        if (from != null && from !== tile && from.parent === tile.parent) {
            val parent = tile.parent as ViewGroup
            tile.pushedFrom = (parent.indexOfChild(tile) - parent.indexOfChild(from)).coerceIn(-1, 1)
            if (prefs.motion != Motion.OFF) flyTrail(from, tile)
        }
        tile.requestFocus()
        lookTowards(tile)
        if (tile.parent === grid) {
            gridScroll.post { gridScroll.smoothScrollTo(0, tile.top - (gridScroll.height - tile.height) / 2) }
        }
    }

    private fun flyTrail(from: View, to: View) {
        val a = IntArray(2).also(from::getLocationInWindow)
        val b = IntArray(2).also(to::getLocationInWindow)
        val lift = dock.dp(10f) // clear of the enlarged card
        trail.fly(a[0] + from.width / 2f, a[1] - lift, b[0] + to.width / 2f, b[1] - lift)
    }

    /** Shifts the wallpaper a little against the selection, which gives the screen depth. */
    private fun lookTowards(tile: TileView) {
        if (!full()) return
        val parent = tile.parent as ViewGroup
        val column = parent.indexOfChild(tile) % COLUMNS
        val side = (column + 0.5f) / minOf(COLUMNS, parent.childCount) - 0.5f + (page - (prefs.dockCount - 1) / 2f) * 0.3f
        for (view in listOf(wallpaper, blur)) {
            view.animate().translationX(-side * dock.dp(38f)).translationY(if (gridOpen) -dock.dp(14f) else 0f)
                .setDuration(900).setInterpolator(Ease).start()
        }
    }

    private fun showHint() {
        dots.show(prefs.dockCount, page)
        hint.setText(if (moving != null) R.string.move_hint else R.string.all_apps)
        val arrow = if (moving != null) null else getDrawable(R.drawable.ic_chevron_down)?.apply {
            setBounds(0, 0, hint.dp(16), hint.dp(16))
            setTint(getColor(R.color.text_secondary))
        }
        hint.setCompoundDrawables(null, null, arrow, null)
    }

    // Introduction, once after installing

    private fun startIntro() {
        gridOpen = false
        intro = Intro.create()
        introView = IntroView(this).also {
            findViewById<ViewGroup>(R.id.root).addView(it, FrameLayout.LayoutParams(MATCH, MATCH))
            it.showTitle()
        }
        clock.alpha = 0f
        footer.alpha = 0f
    }

    private fun onIntroTitle() = intro?.step == IntroStep.TITLE

    private fun nextIntroStep() {
        val intro = intro ?: return
        val wasTitle = onIntroTitle()
        intro.next()
        val step = intro.step
        if (wasTitle) {
            dock.visibility = View.VISIBLE
            animate(clock, alpha = 1f)
            animate(footer, alpha = 1f)
            enterDock()
            dock.post { closeGrid() }
        }
        if (step == null) endIntro() else introView?.show(step, intro, prefs.motion)
    }

    private fun endIntro() {
        prefs.introSeen = true
        intro = null
        introView?.let { view ->
            view.animate().alpha(0f).setDuration(300).withEndAction { (view.parent as? ViewGroup)?.removeView(view) }.start()
        }
        introView = null
        dock.visibility = View.VISIBLE
        closeGrid()
        dock.tiles().forEachIndexed { i, tile -> tile.hop(i * 45L) }
    }

    /** Lets through only what the current step asks for, so nobody opens an app by accident. */
    private fun introKey(step: IntroStep, event: KeyEvent, direction: Direction?) {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0 || apps.isEmpty()) return
        val ok = event.keyCode != KeyEvent.KEYCODE_BACK && event.keyCode in FINISH_KEYS
        val back = event.keyCode == KeyEvent.KEYCODE_BACK
        val sideways = direction == Direction.LEFT || direction == Direction.RIGHT
        when {
            step == IntroStep.RETURN -> {
                if (back) closeGrid() else if (direction != null) navigate(direction)
                if (!gridOpen) nextIntroStep()
            }
            back -> endIntro()
            step == IntroStep.TITLE -> if (ok) nextIntroStep()
            step == IntroStep.MOVE -> if (sideways) {
                navigate(direction!!)
                nextIntroStep()
            }
            step == IntroStep.APPS -> when {
                sideways -> navigate(direction!!)
                direction == Direction.DOWN -> {
                    navigate(direction)
                    nextIntroStep()
                }
            }
            step == IntroStep.MOTION -> when {
                sideways -> {
                    prefs.motion = Motion.entries.cycle(prefs.motion, direction!!.dx)
                    introView?.show(step, intro!!, prefs.motion)
                    dock.post { dock.tiles().forEachIndexed { i, tile -> tile.hop(i * 45L) } }
                }
                ok -> nextIntroStep()
            }
            step == IntroStep.HOME_BUTTON -> if (ok) nextIntroStep()
        }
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
        intro?.step?.let { step ->
            val ours = direction != null || event.keyCode in FINISH_KEYS || event.keyCode == KeyEvent.KEYCODE_MENU
            if (!ours) return super.dispatchKeyEvent(event)
            introKey(step, event, direction)
            return true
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
                Direction.LEFT ->
                    if (index > 0) focus(dock.tiles()[index - 1]) else if (page > 0) showPage(page - 1, focusLast = true)
                Direction.RIGHT ->
                    if (index < dock.childCount - 1) focus(dock.tiles()[index + 1])
                    else if (page < prefs.dockCount - 1) showPage(page + 1, focusLast = false)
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
            gridOpen -> closeGrid()
            page > 0 -> showPage(0, focusLast = false)
            !isHome() -> finish()
        }
    }

    private fun isHome(): Boolean {
        if (HomeButtonService.enabled) return true
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, 0)?.activityInfo?.packageName == packageName
    }

    // Actions

    private fun launch(tile: TileView) {
        val app = tile.app
        // Show the sharp wallpaper behind the settings panel, so changes to it are visible.
        if (app.id == Apps.SETTINGS_ID) closeGrid()
        HomeButtonService.expectApp()
        try {
            if (app.id == Apps.SETTINGS_ID || !full()) {
                startActivity(app.intent)
            } else {
                val grow = ActivityOptions.makeScaleUpAnimation(tile, 0, 0, tile.width, tile.height)
                startActivity(app.intent, grow.toBundle())
                tile.launch()
                launched = tile
            }
        } catch (e: ActivityNotFoundException) {
            toast(getString(R.string.cannot_open, app.label))
        } catch (e: SecurityException) {
            toast(getString(R.string.cannot_open, app.label))
        }
    }

    private fun showMenu(tile: TileView) {
        val id = tile.app.id
        if (id == Apps.ADD_ID) return
        val shown = shownDocks()
        val actions = buildList<Pair<String, () -> Unit>> {
            if (tile.parent === dock) add(getString(R.string.move) to {
                // The dock may have been rebuilt while the menu was open.
                dock.tiles().find { it.app.id == id }?.let(::startMoving)
            })
            if (shown.any { id in it }) {
                add(getString(R.string.remove_from_dock) to { saveDocks(shown.map { it - id }); render() })
            } else if (shown.size == 1) {
                add(getString(R.string.add_to_dock) to { addToDock(id, 0) })
            } else {
                shown.indices.forEach { add(getString(R.string.add_to_dock_number, it + 1) to { addToDock(id, it) }) }
            }
            if (tile.parent === grid && id != Apps.SETTINGS_ID) add(getString(R.string.hide) to { prefs.hidden += id })
        }
        MenuDialog(this, tile.app.label, actions).show()
    }

    private fun addToDock(id: String, number: Int) {
        val shown = shownDocks()
        if (shown[number].size >= Dock.SIZE) {
            toast(getString(R.string.dock_full))
            return
        }
        saveDocks(shown.mapIndexed { i, ids -> if (i == number) ids + id else ids })
        page = number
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
        val id = tile.app.id
        val before = shownDocks()
        val after = Dock.move(before, id, step)
        if (after == before) return
        saveDocks(after)
        if (id !in after[page]) {
            showPage(page + step, focusLast = step < 0) { dock.tiles().find { it.app.id == id }?.let(::startMoving) }
            return
        }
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

    companion object {
        const val EXTRA_SHOW_APPS = "show_apps"

        private const val COLUMNS = 6
        private const val GAP = 16
        private const val GRID_DOCK_TOP = 60
        private const val DURATION = 320L
        private const val DEPTH_SCALE = 1.08f
        private const val DOCK_PADDING = 16f
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private val FINISH_KEYS = setOf(
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
        )
    }
}
