package io.github.samaral79.perseid

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import io.github.samaral79.perseid.shared.dp

/** A small centred menu. Drawn by us because Fire OS restyles the system dialogs. */
class MenuDialog(
    context: Context,
    private val title: String,
    private val actions: List<Pair<String, () -> Unit>>,
) : Dialog(context, R.style.Theme_Perseid_Menu) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val panel = LinearLayout(context)
        panel.orientation = LinearLayout.VERTICAL
        panel.setBackgroundResource(R.drawable.menu_background)
        panel.setPadding(panel.dp(16), panel.dp(16), panel.dp(16), panel.dp(16))

        panel.addView(TextView(context).apply {
            text = title
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(context.getColor(R.color.text_secondary))
        }, LinearLayout.LayoutParams(panel.dp(WIDTH), WRAP_CONTENT).apply { bottomMargin = panel.dp(8) })

        for ((label, action) in actions) {
            panel.addView(TextView(context).apply {
                text = label
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(context.getColor(R.color.text_primary))
                setBackgroundResource(R.drawable.menu_item)
                isFocusable = true
                defaultFocusHighlightEnabled = false
                setOnFocusChangeListener { _, focused ->
                    setTextColor(context.getColor(if (focused) R.color.ink_deep else R.color.text_primary))
                }
                setOnClickListener {
                    dismiss()
                    action()
                }
            }, LinearLayout.LayoutParams(panel.dp(WIDTH), panel.dp(44)).apply { topMargin = panel.dp(4) })
        }
        setContentView(panel)
        panel.getChildAt(1).requestFocus()
        if (Prefs(context).motion == Motion.FULL) {
            panel.popIn()
            for (i in 1 until panel.childCount) panel.getChildAt(i).slideIn(i * 45L, panel.dp(30f))
        }
    }

    private companion object {
        const val WIDTH = 240
    }
}
