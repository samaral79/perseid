package io.github.samaral79.perseid

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock

/**
 * Remembers whether Perseid is on screen. An update closes it without telling it, which leaves
 * Amazon's home screen in its place; [HomeButtonService] then uses this to bring it back.
 */
class PerseidApp : Application(), Application.ActivityLifecycleCallbacks {
    private var visible = 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityStarted(activity: Activity) {
        if (visible++ == 0) Prefs(this).onScreenSince = installed(this)
    }

    override fun onActivityStopped(activity: Activity) {
        visible--
        // While the TV sleeps Perseid is still what it will wake up to.
        if (visible == 0 && getSystemService(PowerManager::class.java).isInteractive) Prefs(this).onScreenSince = 0
    }

    override fun onActivityResumed(activity: Activity) {
        resumedAt = SystemClock.elapsedRealtime()
    }

    override fun onActivityPaused(activity: Activity) {
        resumedAt = 0
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit

    companion object {
        private var resumedAt = 0L

        /** For how long Perseid has been in front, in milliseconds, or 0 if it is not. */
        fun shownFor() = if (resumedAt == 0L) 0 else (SystemClock.elapsedRealtime() - resumedAt).coerceAtLeast(1)

        /** True once after an update that closed Perseid while it was on screen. */
        fun closedByUpdate(context: Context): Boolean {
            val prefs = Prefs(context)
            val since = prefs.onScreenSince
            if (since == 0L || since == installed(context)) return false
            prefs.onScreenSince = 0
            return true
        }

        /** When this version was installed. */
        private fun installed(context: Context) =
            context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    }
}
