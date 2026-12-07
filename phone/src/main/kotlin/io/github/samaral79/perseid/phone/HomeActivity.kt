package io.github.samaral79.perseid.phone

import android.app.Activity
import android.app.ActivityOptions
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.LauncherApps
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.PixelFormat
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.UserHandle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.text.format.DateFormat
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import io.github.samaral79.perseid.shared.Backdrop
import io.github.samaral79.perseid.shared.GlassLayout
import io.github.samaral79.perseid.shared.dp
import java.io.IOException
import java.util.concurrent.Executors

class HomeActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val prefs by lazy { Prefs(this) }
    private val launcher by lazy { getSystemService(LauncherApps::class.java) }
    private lateinit var icons: Icons

    private lateinit var root: HomeLayout
    private lateinit var blur: ImageView
    private lateinit var clock: View
    private lateinit var dock: GlassLayout
    private lateinit var drawer: View
    private lateinit var search: EditText
    private lateinit var grid: GridView

    private var apps: List<App> = emptyList()
    private var dockIds: List<String> = emptyList()
    private var listed: List<App> = emptyList()
    private val adapter = AppAdapter()

    private val closeOnBack = OnBackInvokedCallback { root.settle(open = false) }
    private var backRegistered = false

    /** Applies changes while the settings panel is still open on top of us. */
    private val prefChanges = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            Prefs.WALLPAPER -> loadWallpaper()
            Prefs.HIDDEN, Prefs.NAMES -> showList()
            Prefs.DIM, Prefs.DOCK_GLASS, Prefs.CLOCK -> applyLook()
        }
    }

    private val packageChanges = object : LauncherApps.Callback() {
        override fun onPackageAdded(name: String, user: UserHandle) = loadApps()
        override fun onPackageRemoved(name: String, user: UserHandle) = loadApps()
        override fun onPackageChanged(name: String, user: UserHandle) = loadApps()
        override fun onPackagesAvailable(names: Array<String>, user: UserHandle, replacing: Boolean) = loadApps()
        override fun onPackagesUnavailable(names: Array<String>, user: UserHandle, replacing: Boolean) = loadApps()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFormat(PixelFormat.TRANSLUCENT) // the phone's own wallpaper can show through
        window.setDecorFitsSystemWindows(false)
        setContentView(R.layout.activity_home)
        icons = Icons(this)
        root = findViewById(R.id.root)
        blur = findViewById(R.id.blur)
        clock = findViewById(R.id.clock)
        dock = findViewById(R.id.dock)
        drawer = findViewById(R.id.drawer)
        search = findViewById(R.id.search)
        grid = findViewById(R.id.grid)

        root.onProgress = ::showProgress
        root.listAtTop = { !grid.canScrollVertically(-1) }
        root.setOnLongClickListener {
            if (root.progress == 0f) openSettings()
            true
        }
        root.setOnApplyWindowInsetsListener { _, insets -> applyInsets(insets); insets }
        findViewById<View>(R.id.settings).setOnClickListener { openSettings() }

        grid.adapter = adapter
        grid.setOnItemClickListener { _, view, i, _ -> launch(listed[i], view) }
        grid.setOnItemLongClickListener { _, _, i, _ -> showMenu(listed[i], fromDock = false); true }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                showList()
                grid.setSelection(0)
            }
        })
        search.setOnEditorActionListener { _, _, _ ->
            if (search.text.isNotBlank()) listed.firstOrNull()?.let { launch(it, grid.getChildAt(0) ?: grid) }
            true
        }

        applyLook()
        prefs.store.registerOnSharedPreferenceChangeListener(prefChanges)
        launcher.registerCallback(packageChanges)
        loadWallpaper()
        loadApps()
    }

    override fun onResume() {
        super.onResume()
        updateBack()
    }

    override fun onStop() {
        super.onStop()
        root.settle(open = false, animate = false)
    }

    override fun onDestroy() {
        launcher.unregisterCallback(packageChanges)
        prefs.store.unregisterOnSharedPreferenceChangeListener(prefChanges)
        worker.shutdownNow()
        icons.close()
        super.onDestroy()
    }

    /** Home was pressed while we are already showing. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        root.settle(open = false)
    }

    // Loading

    private fun loadWallpaper() {
        val source = prefs.wallpaper
        if (source == WallpaperSource.SYSTEM) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            root.setBackgroundColor(Color.TRANSPARENT)
            show(null)
            return
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        root.setBackgroundColor(Color.BLACK)
        val size = windowManager.currentWindowMetrics.bounds
        worker.execute {
            val bundled = ImageDecoder.createSource(resources, R.drawable.wallpaper)
            val backdrop = try {
                val chosen = if (source == WallpaperSource.PHOTO) ImageDecoder.createSource(prefs.photo) else bundled
                Backdrop.decode(chosen, size.width(), size.height())
            } catch (e: IOException) {
                Log.w("Perseid", "Ignoring unreadable photo", e)
                Backdrop.decode(bundled, size.width(), size.height())
            }
            runOnUiThread { if (prefs.wallpaper == source) show(backdrop) }
        }
    }

    private fun show(backdrop: Backdrop?) {
        findViewById<ImageView>(R.id.wallpaper).setImageBitmap(backdrop?.sharp)
        blur.setImageBitmap(backdrop?.blurred)
        // We cannot blur the phone's own wallpaper, so darken it more behind the list.
        blur.setBackgroundColor(if (backdrop == null) 0xB3060812.toInt() else Color.TRANSPARENT)
        dock.backdrop = backdrop?.blurred
    }

    private fun loadApps() {
        worker.execute {
            val loaded = Apps.load(applicationContext)
            val ids = prefs.dock ?: Apps.initialDock(applicationContext, loaded).also { if (it.isNotEmpty()) prefs.dock = it }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                apps = loaded
                dockIds = ids
                showDock()
                showList()
            }
        }
    }

    // Showing

    private fun applyInsets(insets: WindowInsets) {
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val keyboard = insets.getInsets(WindowInsets.Type.ime())
        (clock.layoutParams as ViewGroup.MarginLayoutParams).topMargin = bars.top + root.dp(64)
        (dock.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin = bars.bottom + root.dp(18)
        drawer.setPadding(0, bars.top + root.dp(12), 0, 0)
        grid.setPadding(grid.paddingLeft, grid.paddingTop, grid.paddingRight, maxOf(bars.bottom, keyboard.bottom) + root.dp(12))
        root.requestLayout()
    }

    private fun applyLook() {
        findViewById<View>(R.id.dim).alpha = prefs.dim / 100f
        dock.glass = prefs.dockGlass
        val style = prefs.clock
        clock.visibility = if (style == ClockStyle.HIDDEN) View.GONE else View.VISIBLE
        val locale = resources.configuration.locales[0]
        findViewById<TextClock>(R.id.date).apply {
            visibility = if (style == ClockStyle.DATE_AND_TIME) View.VISIBLE else View.GONE
            val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
            format24Hour = pattern
            format12Hour = pattern
        }
        findViewById<TextClock>(R.id.time).apply {
            format24Hour = "HH:mm"
            format12Hour = "h:mm"
        }
    }

    private fun showProgress(progress: Float) {
        blur.alpha = progress
        val home = (1f - progress * 2f).coerceAtLeast(0f)
        clock.alpha = home
        clock.translationY = -progress * root.dp(60f)
        dock.alpha = home
        dock.translationY = -progress * root.dp(120f)
        dock.invalidate() // keep the glass aligned with the wallpaper
        drawer.alpha = ((progress - 0.25f) / 0.75f).coerceAtLeast(0f)
        drawer.translationY = (1f - progress) * root.dp(140f)
        drawer.visibility = if (progress == 0f) View.INVISIBLE else View.VISIBLE
        // Otherwise an invisible dock would still take touches meant for the list.
        dock.visibility = if (home == 0f || dock.childCount == 0) View.INVISIBLE else View.VISIBLE
        if (progress == 0f) resetList()
        updateBack()
    }

    private fun resetList() {
        if (search.hasFocus()) {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(search.windowToken, 0)
            search.clearFocus()
        }
        if (search.text.isNotEmpty()) search.setText("")
        grid.setSelection(0)
    }

    private fun showDock() {
        val byId = apps.associateBy { it.id }
        dock.removeAllViews()
        dockIds.mapNotNull { byId[it] }.take(Apps.DOCK_SIZE).forEach { app ->
            val icon = ImageView(this).apply {
                contentDescription = app.label
                setOnClickListener { launch(app, this) }
                setOnLongClickListener { showMenu(app, fromDock = true); true }
            }
            icons.show(app, icon)
            dock.addView(icon, LinearLayout.LayoutParams(0, dock.dp(Icons.ICON_DP), 1f))
        }
        dock.visibility = if (dock.childCount == 0) View.INVISIBLE else View.VISIBLE
    }

    private fun showList() {
        val hidden = prefs.hidden
        listed = search(apps.filter { it.id !in hidden }, search.text.toString()) { it.label }
        adapter.names = prefs.names
        adapter.notifyDataSetChanged()
    }

    // Actions

    private fun launch(app: App, from: View) {
        val options = ActivityOptions.makeClipRevealAnimation(from, 0, 0, from.width, from.height)
        val bounds = Rect().also(from::getGlobalVisibleRect)
        try {
            launcher.startMainActivity(app.info.componentName, app.info.user, bounds, options.toBundle())
        } catch (e: ActivityNotFoundException) {
            cannotOpen(app)
        } catch (e: SecurityException) {
            cannotOpen(app)
        }
    }

    private fun cannotOpen(app: App) = toast(getString(R.string.cannot_open, app.label))

    private fun showMenu(app: App, fromDock: Boolean) {
        val shown = dockIds.filter { id -> apps.any { it.id == id } }
        val actions = buildList<Pair<Int, () -> Unit>> {
            if (fromDock) {
                if (app.id != shown.first()) add(R.string.move_left to { saveDock(moved(shown, app.id, -1)) })
                if (app.id != shown.last()) add(R.string.move_right to { saveDock(moved(shown, app.id, 1)) })
            }
            if (app.id in shown) add(R.string.remove_from_dock to { saveDock(shown - app.id) })
            else add(R.string.add_to_dock to {
                if (shown.size >= Apps.DOCK_SIZE) toast(getString(R.string.dock_full)) else saveDock(shown + app.id)
            })
            if (!fromDock) add(R.string.hide to { prefs.hidden += app.id })
            add(R.string.app_info to {
                launcher.startAppDetailsActivity(app.info.componentName, app.info.user, null, null)
            })
            if (!app.isSystem) add(R.string.uninstall to {
                startActivity(
                    Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
                        .putExtra(Intent.EXTRA_USER, app.info.user)
                )
            })
        }
        MenuDialog(this, app.label, actions).show()
    }

    private fun saveDock(ids: List<String>) {
        dockIds = ids
        prefs.dock = ids
        showDock()
    }

    private fun openSettings() {
        root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        root.settle(open = false)
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    /** Back closes the list. On the home screen it does nothing, unless we were opened like any app. */
    private fun updateBack() {
        val wanted = root.progress > 0f || getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        if (wanted == backRegistered) return
        backRegistered = wanted
        if (wanted) onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, closeOnBack)
        else onBackInvokedDispatcher.unregisterOnBackInvokedCallback(closeOnBack)
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private inner class AppAdapter : BaseAdapter() {
        var names = true

        override fun getCount() = listed.size
        override fun getItem(position: Int) = listed[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, recycled: View?, parent: ViewGroup): View {
            val cell = recycled as? LinearLayout ?: newCell()
            val app = listed[position]
            icons.show(app, cell.getChildAt(0) as ImageView)
            (cell.getChildAt(1) as TextView).apply {
                text = app.label
                visibility = if (names) View.VISIBLE else View.GONE
            }
            return cell
        }

        private fun newCell() = LinearLayout(this@HomeActivity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(10), dp(4), dp(10))
            addView(ImageView(context), LinearLayout.LayoutParams(dp(Icons.ICON_DP), dp(Icons.ICON_DP)))
            addView(TextView(context).apply {
                textSize = 12f
                gravity = Gravity.CENTER
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(0xE6FFFFFF.toInt())
                setPadding(0, dp(6), 0, 0)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }
}
