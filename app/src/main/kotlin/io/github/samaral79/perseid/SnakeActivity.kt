package io.github.samaral79.perseid

import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import io.github.samaral79.perseid.shared.Direction
import io.github.samaral79.perseid.shared.SnakeView
import kotlin.concurrent.thread

class SnakeActivity : Activity() {
    private lateinit var game: SnakeView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        val texts = SnakeView.Texts(
            start = getString(R.string.snake_start),
            paused = getString(R.string.snake_paused),
            over = getString(R.string.snake_over),
            score = getString(R.string.snake_score),
            best = getString(R.string.snake_best),
        )
        game = SnakeView(this, texts, prefs.snakeBest) { prefs.snakeBest = it }
        setContentView(game)
        val size = resources.displayMetrics
        thread {
            val blurred = Wallpaper.load(applicationContext, size.widthPixels, size.heightPixels).blurred
            runOnUiThread { game.backdrop = blurred }
        }
    }

    override fun onPause() {
        game.pause()
        super.onPause()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> game.turn(Direction.LEFT)
            KeyEvent.KEYCODE_DPAD_RIGHT -> game.turn(Direction.RIGHT)
            KeyEvent.KEYCODE_DPAD_UP -> game.turn(Direction.UP)
            KeyEvent.KEYCODE_DPAD_DOWN -> game.turn(Direction.DOWN)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ->
                if (event.repeatCount == 0) game.press()
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }
}
