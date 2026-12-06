package io.github.samaral79.perseid.phone

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import io.github.samaral79.perseid.shared.dp

/** A small centred menu in Perseid's own style. */
class MenuDialog(
    context: Context,
    private val title: String,
    private val actions: List<Pair<Int, () -> Unit>>,
) : Dialog(context, R.style.Theme_Perseid_Menu) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val panel = LinearLayout(context)
        panel.orientation = LinearLayout.VERTICAL
        panel.setBackgroundResource(R.drawable.menu_background)
        panel.setPadding(panel.dp(14), panel.dp(18), panel.dp(14), panel.dp(14))
        panel.addView(TextView(context).apply {
            text = title
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xB3FFFFFF.toInt())
        }, LinearLayout.LayoutParams(panel.dp(WIDTH), WRAP_CONTENT).apply { bottomMargin = panel.dp(12) })

        for ((label, action) in actions) {
            panel.addView(TextView(context).apply {
                setText(label)
                textSize = 16f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setBackgroundResource(R.drawable.row_background)
                setOnClickListener {
                    dismiss()
                    action()
                }
            }, LinearLayout.LayoutParams(panel.dp(WIDTH), panel.dp(50)).apply { topMargin = panel.dp(4) })
        }
        setContentView(panel)
    }

    private companion object {
        const val WIDTH = 260
    }
}
