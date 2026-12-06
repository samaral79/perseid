package io.github.samaral79.perseid

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/**
 * Opens Perseid whenever Amazon's home screen appears. Fire OS gives its own launcher a
 * priority no other app can have, so being set as the default home app is not enough.
 * Off until the user enables it over ADB (see README).
 */
class HomeButtonService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val openHome = Runnable {
        startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onServiceConnected() {
        enabled = true
        // At boot Amazon's home screen can appear before we are connected. Later on, a
        // reconnect must not interrupt whatever is playing.
        if (SystemClock.elapsedRealtime() < BOOT_WINDOW_MS) openHome.run()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val screen = event.className ?: return
        if (screen.contains("HomeActivity")) {
            if (SystemClock.elapsedRealtime() < settingsExpectedUntil) return
            handler.removeCallbacks(openHome)
            handler.postDelayed(openHome, SETTLE_MS)
        } else if (screen.contains("Activity")) {
            // Fire TV settings live in Amazon's launcher, which shows its home screen for a
            // moment before opening them.
            handler.removeCallbacks(openHome)
            settingsExpectedUntil = 0
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        enabled = false
        handler.removeCallbacks(openHome)
        return super.onUnbind(intent)
    }

    companion object {
        private const val BOOT_WINDOW_MS = 3 * 60_000L
        private const val SETTLE_MS = 250L
        private const val SETTINGS_WAIT_MS = 4_000L

        private var settingsExpectedUntil = 0L

        /** True while the Home button leads to Perseid. */
        var enabled = false
            private set

        /** Call before opening Fire TV settings, which can be slow to replace Amazon's home screen. */
        fun expectSettings() {
            settingsExpectedUntil = SystemClock.elapsedRealtime() + SETTINGS_WAIT_MS
        }
    }
}
