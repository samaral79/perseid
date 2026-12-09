package io.github.samaral79.perseid

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Makes the Home button lead to Perseid. Fire OS gives its own launcher a priority no other app
 * can have, and never shows the Home key to apps, so we react as soon as Amazon's home screen
 * appears. Off until the user enables it over ADB (see README).
 */
class HomeButtonService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val openHome = Runnable { open(showApps = false) }
    private val check = Runnable { stayOnScreen() }
    private var showApps = false
    private var retries = 0

    override fun onServiceConnected() {
        enabled = true
        // At boot, and when an update closes Perseid, Amazon's home screen appears before we are
        // connected. Any other reconnect must not interrupt whatever is playing.
        val updated = PerseidApp.closedByUpdate(this)
        if (updated || SystemClock.elapsedRealtime() < BOOT_WINDOW_MS) openHome.run()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean = when (event.keyCode) {
        // The Apps button would open Amazon's app list.
        KeyEvent.KEYCODE_ALL_APPS -> {
            if (event.action == KeyEvent.ACTION_UP) open(showApps = true)
            true
        }
        KeyEvent.KEYCODE_SETTINGS, KeyEvent.KEYCODE_ASSIST, KeyEvent.KEYCODE_VOICE_ASSIST, KeyEvent.KEYCODE_SEARCH -> {
            expectSettings()
            false
        }
        else -> {
            // The remote's own buttons for Netflix and others. Only Fire OS has these codes.
            if (KeyEvent.keyCodeToString(event.keyCode).startsWith("KEYCODE_APP_")) expectApp()
            false
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val screen = event.className ?: return
        if (!screen.contains("Activity")) return
        handler.removeCallbacks(openHome)
        handler.removeCallbacks(check)
        if (screen.contains("HomeActivity")) {
            // Fire TV settings live in Amazon's launcher, which shows its home screen for a
            // moment before opening them. Give them time when we know they are coming.
            val settingsComing = SystemClock.elapsedRealtime() < settingsExpectedUntil
            if (settingsComing) handler.postDelayed(openHome, SETTINGS_SETTLE_MS) else openHome.run()
        } else {
            settingsExpectedUntil = 0
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        enabled = false
        handler.removeCallbacks(openHome)
        handler.removeCallbacks(check)
        return super.onUnbind(intent)
    }

    private fun open(showApps: Boolean) {
        this.showApps = showApps
        retries = 0
        leaving = false
        start()
    }

    private fun start() {
        startActivity(
            Intent(this, HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(HomeActivity.EXTRA_SHOW_APPS, showApps)
        )
        handler.removeCallbacks(check)
        handler.postDelayed(check, CHECK_MS)
    }

    /**
     * Pressing Home again while Perseid is still opening brings Amazon's home screen back before
     * it has really left. Android then reports no new window, now or on any later press, so open
     * Perseid again until it stays.
     */
    private fun stayOnScreen() {
        val shown = PerseidApp.shownFor()
        when {
            leaving || shown >= STAYED_MS -> Unit
            shown > 0 -> handler.postDelayed(check, STAYED_MS)
            !getSystemService(PowerManager::class.java).isInteractive -> Unit
            retries++ < MAX_RETRIES -> start()
        }
    }

    companion object {
        private const val BOOT_WINDOW_MS = 3 * 60_000L
        private const val SETTINGS_SETTLE_MS = 2_000L
        private const val SETTINGS_WAIT_MS = 6_000L
        private const val CHECK_MS = 500L
        private const val STAYED_MS = 300L
        private const val MAX_RETRIES = 20

        private var settingsExpectedUntil = 0L
        private var leaving = false

        /** True while the Home button leads to Perseid. */
        var enabled = false
            private set

        /** Call before opening Fire TV settings. */
        fun expectSettings() {
            settingsExpectedUntil = SystemClock.elapsedRealtime() + SETTINGS_WAIT_MS
            leaving = true
        }

        /** Call before opening an app, so that Perseid does not come back over it. */
        fun expectApp() {
            leaving = true
        }
    }
}
