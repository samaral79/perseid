package io.github.samaral79.perseid

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import io.github.samaral79.perseid.shared.Direction
import io.github.samaral79.perseid.shared.games.BricksGame
import io.github.samaral79.perseid.shared.games.FlybyGame
import io.github.samaral79.perseid.shared.games.GameView
import io.github.samaral79.perseid.shared.games.MergeGame
import io.github.samaral79.perseid.shared.games.SnakeGame
import io.github.samaral79.perseid.shared.games.SwarmGame
import kotlin.concurrent.thread

/** [id] also names the card and the saved best score, so it must not change. */
enum class Game(val id: String, val title: Int, val start: Int, val icon: Int) {
    SNAKE("snake", R.string.snake, R.string.start_arrow, R.drawable.ic_snake),
    MERGE("2048", R.string.merge, R.string.start_arrow, R.drawable.ic_merge),
    BRICKS("bricks", R.string.bricks, R.string.start_bricks, R.drawable.ic_bricks),
    FLYBY("flyby", R.string.flyby, R.string.start_flyby, R.drawable.ic_flyby),
    SWARM("swarm", R.string.swarm, R.string.start_swarm, R.drawable.ic_swarm),
}

class GameActivity : Activity() {
    private lateinit var game: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val which = Game.entries.find { it.id == intent.getStringExtra(EXTRA_GAME) } ?: Game.SNAKE
        val prefs = Prefs(this)
        val texts = GameView.Texts(
            start = getString(which.start),
            paused = getString(R.string.game_paused),
            over = getString(R.string.game_over),
            newBest = getString(R.string.game_new_best),
            score = getString(R.string.game_score),
            best = getString(R.string.game_best),
        )
        val best = prefs.best(which)
        val save = { score: Int -> prefs.saveBest(which, score) }
        game = when (which) {
            Game.SNAKE -> SnakeGame(this, texts, best, save)
            Game.MERGE -> MergeGame(this, texts, best, save)
            Game.BRICKS -> BricksGame(this, texts, best, save)
            Game.FLYBY -> FlybyGame(this, texts, best, save)
            Game.SWARM -> SwarmGame(this, texts, best, save)
        }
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

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val first = down && event.repeatCount == 0
        val direction = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> Direction.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> Direction.RIGHT
            KeyEvent.KEYCODE_DPAD_UP -> Direction.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> Direction.DOWN
            else -> null
        }
        when {
            direction != null -> {
                if (first) game.steer(direction)
                if (first || !down) game.hold(direction, down)
            }
            event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER ->
                if (first) game.ok() else if (!down) game.okReleased()
            event.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> if (first) game.togglePause()
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    companion object {
        private const val EXTRA_GAME = "game"

        fun intent(context: Context, game: Game): Intent =
            Intent(context, GameActivity::class.java).putExtra(EXTRA_GAME, game.id)
    }
}
