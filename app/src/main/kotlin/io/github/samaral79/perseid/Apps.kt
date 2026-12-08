package io.github.samaral79.perseid

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.util.Log
import kotlin.math.max
import kotlin.math.roundToInt

class AppEntry(
    val id: String,
    val label: String,
    val image: Bitmap,
    val intent: Intent,
    val userInstalled: Boolean,
    /** For the glow. */
    val color: Int = vividColor(image),
)

/** The most colourful tone of a card. Averages the saturated pixels; plain cards get a soft white. */
private fun vividColor(image: Bitmap): Int {
    val small = Bitmap.createScaledBitmap(image, 32, 18, true)
    val pixels = IntArray(32 * 18)
    small.getPixels(pixels, 0, 32, 0, 0, 32, 18)
    val hsv = FloatArray(3)
    val vivid = pixels.filter {
        Color.colorToHSV(it, hsv)
        hsv[1] > 0.45f && hsv[2] > 0.3f
    }
    if (vivid.size < pixels.size / 40) return Color.rgb(226, 234, 255)
    fun mean(pick: (Int) -> Int) = vivid.sumOf(pick) / vivid.size
    Color.colorToHSV(Color.rgb(mean(Color::red), mean(Color::green), mean(Color::blue)), hsv)
    hsv[2] = max(hsv[2], 0.9f) // a glow has to be bright
    return Color.HSVToColor(hsv)
}

object Apps {
    const val SETTINGS_ID = "settings"
    const val ADD_ID = "add"
    private const val TERMINAL_ID = "terminal"

    private const val CARD_WIDTH = 320
    private const val CARD_HEIGHT = 180
    private const val ICON_SIZE = 108
    private const val OWN_ICON_SIZE = 100

    /** System apps without a TV entry that are still worth showing. */
    private val usefulSystemApps = setOf("com.amazon.venezia", "com.amazon.cloud9")

    /** Amazon's diagnostics stub: a blank card that is of no use on a home screen. */
    private const val DIAGNOSTICS = "com.amazon.firetv.troubleshooting"

    /** What [load] last returned, so the settings panel does not have to load it again. */
    @Volatile var cached: List<AppEntry>? = null
        private set

    /** Every app worth showing, sorted by name, with Settings last. Slow: call off the main thread. */
    fun load(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val tv = query(pm, Intent.CATEGORY_LEANBACK_LAUNCHER)
        val regular = query(pm, Intent.CATEGORY_LAUNCHER).filter {
            isUserInstalled(it) || it.activityInfo.packageName in usefulSystemApps
        }
        val apps = (tv + regular)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName !in setOf(context.packageName, DIAGNOSTICS) }
            .map { entry(pm, it) }
            .plus(Game.entries.map { own(context, it.id, it.title, it.icon, GameActivity.intent(context, it)) })
            .plus(own(context, TERMINAL_ID, R.string.terminal, R.drawable.ic_terminal, Intent(context, TerminalActivity::class.java)))
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        val settings = own(
            context, SETTINGS_ID, R.string.settings, R.drawable.ic_settings, Intent(context, SettingsActivity::class.java),
        )
        return (apps + settings).also { cached = it }
    }

    /** Stands in an empty dock; opens the grid to choose from. */
    fun addCard(context: Context): AppEntry =
        own(context, ADD_ID, R.string.add_apps, R.drawable.ic_add, Intent(context, HomeActivity::class.java))

    /** A card for one of Perseid's own screens. */
    private fun own(context: Context, id: String, label: Int, icon: Int, intent: Intent) = AppEntry(
        id = id,
        label = context.getString(label),
        image = iconCard(context.getDrawable(icon)!!, context.getColor(R.color.ink_raised), OWN_ICON_SIZE),
        intent = intent,
        userInstalled = false,
        color = context.getColor(R.color.star),
    )

    private fun query(pm: PackageManager, category: String): List<ResolveInfo> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)

    private fun isUserInstalled(info: ResolveInfo) =
        info.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0

    private fun entry(pm: PackageManager, info: ResolveInfo): AppEntry {
        val activity = info.activityInfo
        // Other people's drawables: one that fails must not take the home screen with it.
        val image = try {
            activity.loadBanner(pm)?.let(::bannerCard) ?: iconCard(activity.loadIcon(pm), null)
        } catch (e: RuntimeException) {
            Log.w("Perseid", "Cannot draw the card of ${activity.packageName}", e)
            iconCard(pm.defaultActivityIcon, null)
        }
        return AppEntry(
            id = activity.packageName,
            label = activity.applicationInfo.loadLabel(pm).toString(),
            image = image,
            intent = Intent(Intent.ACTION_MAIN)
                .setComponent(ComponentName(activity.packageName, activity.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            userInstalled = isUserInstalled(info),
        )
    }

    private fun bannerCard(banner: Drawable): Bitmap = card { canvas ->
        val w = banner.intrinsicWidth.takeIf { it > 0 } ?: CARD_WIDTH
        val h = banner.intrinsicHeight.takeIf { it > 0 } ?: CARD_HEIGHT
        val scale = max(CARD_WIDTH / w.toFloat(), CARD_HEIGHT / h.toFloat())
        drawCentered(canvas, banner, (w * scale).roundToInt(), (h * scale).roundToInt())
    }

    private fun iconCard(icon: Drawable, background: Int?, size: Int = ICON_SIZE): Bitmap = card { canvas ->
        canvas.drawColor(background ?: darkAverage(icon))
        drawCentered(canvas, icon, size, size)
    }

    private fun card(draw: (Canvas) -> Unit): Bitmap =
        Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            canvas.drawColor(Color.rgb(24, 26, 38))
            draw(canvas)
        }

    private fun drawCentered(canvas: Canvas, drawable: Drawable, width: Int, height: Int) {
        val left = (CARD_WIDTH - width) / 2
        val top = (CARD_HEIGHT - height) / 2
        drawable.setBounds(left, top, left + width, top + height)
        drawable.draw(canvas)
    }

    /** The icon's average colour, darkened so the icon stands out against it. */
    private fun darkAverage(icon: Drawable): Int {
        val size = 24
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, size, size)
        icon.draw(Canvas(bitmap))
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        bitmap.recycle()
        val solid = pixels.filter { Color.alpha(it) > 128 }
        if (solid.isEmpty()) return Color.rgb(40, 44, 60)
        fun channel(pick: (Int) -> Int) = (solid.sumOf(pick) / solid.size * 0.45f).roundToInt()
        return Color.rgb(channel(Color::red), channel(Color::green), channel(Color::blue))
    }
}
