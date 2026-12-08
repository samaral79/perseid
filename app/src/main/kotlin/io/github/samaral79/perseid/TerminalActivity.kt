package io.github.samaral79.perseid

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.TextView
import io.github.samaral79.perseid.shared.dp
import io.github.samaral79.perseid.terminal.History
import io.github.samaral79.perseid.terminal.Screen
import io.github.samaral79.perseid.terminal.ScreenView
import io.github.samaral79.perseid.terminal.Shell
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

/** The device's own shell, made to be used with a remote. */
class TerminalActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var view: ScreenView
    private lateinit var prompt: TextView
    private lateinit var input: EditText
    private lateinit var hint: TextView
    private lateinit var commands: LinearLayout
    private lateinit var history: History
    private var screen: Screen? = null
    private var shell: Shell? = null
    /** Resolved, to compare it with the folders the shell reports. */
    private val home by lazy { File(filesDir.canonicalFile, "home") }
    private val historyFile by lazy { File(noBackupFilesDir, "history") }
    private var directory = ""

    /** Waiting for the shell, so nothing new can be run yet. */
    private var busy = true
        set(value) {
            field = value
            hint.setText(if (value) R.string.terminal_hint_running else R.string.terminal_hint)
        }
    private var interrupted = 0L

    /** Run as soon as the shell is free. */
    private var next: String? = "neofetch"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        directory = home.path
        history = History(readHistory())
        setContentView(build())
        input.requestFocus()
        val size = resources.displayMetrics
        thread {
            val blurred = Wallpaper.load(applicationContext, size.widthPixels, size.heightPixels).blurred
            runOnUiThread {
                window.setBackgroundDrawable(LayerDrawable(arrayOf(BitmapDrawable(resources, blurred), ColorDrawable(0xD90B0D14.toInt()))))
            }
        }
    }

    private fun build(): View {
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        // The keyboard covers part of the screen; what is being typed has to stay above it.
        root.setOnApplyWindowInsetsListener { _, insets ->
            @Suppress("DEPRECATION") // the replacement needs Android 11
            root.setPadding(root.dp(48), root.dp(24), root.dp(48), root.dp(20) + insets.systemWindowInsetBottom)
            insets
        }
        root.setPadding(root.dp(48), root.dp(24), root.dp(48), root.dp(20))

        hint = label(12f, R.color.text_secondary)
        hint.setText(R.string.terminal_hint_running)
        root.addView(hint, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = root.dp(8) })

        view = ScreenView(this, ::open)
        root.addView(view, LayoutParams(MATCH_PARENT, 0, 1f))

        prompt = label(14f, R.color.star).apply { typeface = Typeface.MONOSPACE }
        input = EditText(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 14f
            background = null
            setPadding(dp(8), 0, 0, 0)
            setTextColor(getColor(R.color.text_primary))
            // Commands are not prose: no capitals, corrections or suggestions.
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
            contentDescription = getString(R.string.terminal_input)
            setOnEditorActionListener { _, _, event ->
                if (event == null || event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) submit()
                true
            }
        }
        val line = LinearLayout(this)
        line.gravity = Gravity.CENTER_VERTICAL
        line.setBackgroundResource(R.drawable.terminal_input)
        line.isActivated = true
        line.setPadding(line.dp(12), 0, line.dp(12), 0)
        line.addView(prompt)
        line.addView(input, LayoutParams(0, MATCH_PARENT, 1f))
        input.setOnFocusChangeListener { _, focused -> line.isActivated = focused }
        root.addView(line, LayoutParams(MATCH_PARENT, root.dp(38)).apply { topMargin = root.dp(8) })

        commands = LinearLayout(this)
        for (command in READY_MADE) {
            commands.addView(label(12f, R.color.text_primary).apply {
                text = command
                typeface = Typeface.MONOSPACE
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setBackgroundResource(R.drawable.menu_item)
                isFocusable = true
                defaultFocusHighlightEnabled = false
                setOnFocusChangeListener { _, focused ->
                    setTextColor(getColor(if (focused) R.color.ink_deep else R.color.text_primary))
                }
                setOnClickListener { run(command) }
            }, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = root.dp(8) })
        }
        root.addView(commands, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = root.dp(10) })
        showPrompt()
        return root
    }

    private fun label(size: Float, color: Int) = TextView(this).apply {
        textSize = size
        setTextColor(getColor(color))
    }

    /** Programs need to know how wide the screen is before they start. */
    private fun open(columns: Int) {
        val screen = Screen(columns, onSignal = ::signalled)
        this.screen = screen
        view.screen = screen
        val boot = (System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 1000
        shell = Shell(
            home = home,
            variables = mapOf(
                "COLUMNS" to "$columns",
                "PERSEID_BOOT" to "$boot",
                "PERSEID_HELP" to getString(R.string.terminal_help),
                "PERSEID_VERSION" to packageManager.getPackageInfo(packageName, 0).versionName.orEmpty(),
            ),
            profile = resources.openRawResource(R.raw.profile).reader().use { it.readText() },
            onOutput = {
                screen.write(it)
                view.refresh()
            },
            // Either the user typed exit, or Back had to end a program that would not stop.
            onExit = ::finish,
        )
        startShell()
    }

    private fun startShell() {
        busy = true
        try {
            shell?.start(directory)
        } catch (e: IOException) {
            Log.w("Perseid", "No shell", e)
            screen?.write(getString(R.string.cannot_open, "/system/bin/sh"))
            view.refresh()
        }
    }

    private fun signalled(signal: String) {
        if (shell?.ready(signal) == true) {
            screen?.clear() // whatever the shell said while starting
            return
        }
        val (_, folder) = Shell.done(signal) ?: return
        directory = folder
        busy = false
        screen?.freshLine()
        showPrompt()
        // Not from here: the screen is still in the middle of writing.
        root.post {
            next?.let(::run)
            next = null
        }
    }

    private fun showPrompt() {
        prompt.text = getString(R.string.terminal_prompt, if (directory == home.path) "~" else directory.replace("${home.path}/", "~/"))
    }

    private fun submit() {
        val command = input.text.toString().trim()
        if (busy || command.isEmpty()) return
        // It covers the result on Fire TV.
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(input.windowToken, 0)
        input.text.clear()
        history.add(command)
        saveHistory()
        run(command)
    }

    private fun run(command: String) {
        if (busy) return
        val screen = screen ?: return
        busy = true
        interrupted = 0
        screen.freshLine()
        screen.write("\u001B[33m${prompt.text}\u001B[0m $command\n")
        view.refresh()
        shell?.run(command)
    }

    /** Asks nicely first. The second time, the shell starts over in the same folder. */
    private fun stop() {
        val now = SystemClock.uptimeMillis()
        if (interrupted == 0L || now - interrupted > 5000) {
            interrupted = now
            shell?.interrupt()
        } else {
            interrupted = 0
            shell?.close()
            startShell()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val first = down && event.repeatCount == 0
        when (event.keyCode) {
            KeyEvent.KEYCODE_BACK -> if (busy && shell != null) {
                if (first) stop()
                return true
            }
            KeyEvent.KEYCODE_C -> if (event.isCtrlPressed && busy) {
                if (first) stop()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_PAGE_UP -> {
                if (down) view.scroll(1)
                return true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_PAGE_DOWN -> {
                if (down) view.scroll(-1)
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (first) submit()
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> if (input.isFocused) {
                if (down) history.older(input.text.toString())?.let(::recall)
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> if (input.isFocused) {
                if (down && history.browsing) history.newer()?.let(::recall)
                else if (first) commands.getChildAt(0).requestFocus()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun recall(command: String) {
        input.setText(command)
        input.setSelection(command.length)
    }

    private fun readHistory(): List<String> = try {
        if (historyFile.exists()) historyFile.readLines() else emptyList()
    } catch (e: IOException) {
        Log.w("Perseid", "Cannot read the history", e)
        emptyList()
    }

    private fun saveHistory() = try {
        historyFile.writeText(history.all.joinToString("\n"))
    } catch (e: IOException) {
        Log.w("Perseid", "Cannot save the history", e)
        Unit
    }

    override fun onDestroy() {
        shell?.close()
        super.onDestroy()
    }

    private companion object {
        val READY_MADE = listOf("neofetch", "help", "ls -lh", "df -h", "free -h", "ps", "top -b -n 1 -m 10", "cal", "clear")
    }
}
