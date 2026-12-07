package io.github.samaral79.perseid.phone

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Telephony
import android.telecom.TelecomManager
import android.util.Log
import android.widget.ImageView
import java.text.Collator
import java.util.concurrent.Executors

class App(val id: String, val label: String, val info: LauncherActivityInfo) {
    @Volatile var icon: Bitmap? = null
    val packageName: String get() = info.componentName.packageName
    val isSystem: Boolean get() = info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0
}

object Apps {
    const val DOCK_SIZE = 5

    /** What [load] last returned. */
    @Volatile var all: List<App> = emptyList()
        private set

    /** Every app of every profile, so work and cloned apps show up too. Icons come later. */
    fun load(context: Context): List<App> {
        val launcher = context.getSystemService(LauncherApps::class.java)
        val users = context.getSystemService(UserManager::class.java)
        val known = all.associateBy { it.id }
        val byName = Collator.getInstance()
        return launcher.profiles.flatMap { user ->
            val serial = users.getSerialNumberForUser(user)
            launcher.getActivityList(null, user).map { info ->
                App("$serial:${info.componentName.flattenToShortString()}", info.label.toString(), info)
            }
        }
            .filter { it.packageName != context.packageName }
            .onEach { app ->
                // Keep icons we already drew, unless the app was updated since.
                known[app.id]?.takeIf { it.info.applicationInfo.sourceDir == app.info.applicationInfo.sourceDir }
                    ?.let { app.icon = it.icon }
            }
            .sortedWith { a, b -> byName.compare(a.label, b.label) }
            .also { all = it }
    }

    /** First-run dock: phone, messages, browser and camera. */
    fun initialDock(context: Context, apps: List<App>): List<String> {
        val pm = context.packageManager
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
        val camera = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        return listOf(
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
            Telephony.Sms.getDefaultSmsPackage(context),
            pm.resolveActivity(web, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName,
            pm.queryIntentActivities(camera, PackageManager.MATCH_SYSTEM_ONLY).firstOrNull()?.activityInfo?.packageName,
        ).mapNotNull { wanted -> apps.find { it.packageName == wanted }?.id }.distinct()
    }
}

/** Draws icons in the background and fills in each view once its icon is ready. */
class Icons(context: Context) {
    private val workers = Executors.newFixedThreadPool(3)
    private val density = context.resources.displayMetrics.densityDpi
    private val fallback = context.packageManager.defaultActivityIcon
    private val size = (ICON_DP * context.resources.displayMetrics.density).toInt()

    fun show(app: App, view: ImageView) {
        view.tag = app
        view.setImageBitmap(app.icon)
        if (app.icon != null) return
        workers.execute {
            val icon = app.icon ?: draw(app).also { app.icon = it }
            view.post { if (view.tag === app) view.setImageBitmap(icon) }
        }
    }

    private fun draw(app: App): Bitmap {
        // Other people's drawables: one that fails must not take the home screen with it.
        return try {
            render(app.info.getBadgedIcon(density))
        } catch (e: RuntimeException) {
            Log.w("Perseid", "Cannot draw the icon of ${app.packageName}", e)
            render(fallback)
        }
    }

    private fun render(drawable: Drawable): Bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(it))
    }

    fun close() {
        workers.shutdownNow()
    }

    companion object {
        const val ICON_DP = 56
    }
}
