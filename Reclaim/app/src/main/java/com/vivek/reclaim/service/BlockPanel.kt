package com.vivek.reclaim.service

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Date

/**
 * The plain full-screen "this app is paused" panel that covers a blocked app. Both blockers use it: the accessibility
 * service and the backup blocker.
 */
object BlockPanel {

    /**
     * @param focusUntilMillis set during a focus session (then there is no reading list button), null for the daily limit.
     */
    fun build(
        context: Context,
        blockedPackage: String?,
        focusUntilMillis: Long?,
        onReadingList: () -> Unit,
        onHome: () -> Unit,
    ): View {
        val resources = context.resources
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val panelColor = if (dark) 0xFF0B1215.toInt() else 0xFFF8FAFC.toInt()
        val text = if (dark) 0xFFE6EEF2.toInt() else 0xFF0F172A.toInt()
        val muted = if (dark) 0xFF9FB3BF.toInt() else 0xFF475569.toInt()
        val teal = if (dark) 0xFF2DD4BF.toInt() else 0xFF0F766E.toInt()
        val onTeal = if (dark) 0xFF042F2B.toInt() else 0xFFFFFFFF.toInt()
        val soft = if (dark) 0xFF1B2A33.toInt() else 0xFFE8F1FB.toInt()
        val density = resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()

        val packageManager = context.packageManager
        val appName = blockedPackage?.let {
            runCatching { packageManager.getApplicationInfo(it, 0).loadLabel(packageManager).toString() }.getOrNull()
        } ?: "This app"

        fun label(content: String, sizeSp: Float, color: Int, bold: Boolean) = TextView(context).apply {
            this.text = content
            textSize = sizeSp
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

        fun pill(content: String, fill: Int, color: Int, onClick: () -> Unit) = Button(context).apply {
            this.text = content
            isAllCaps = false
            textSize = 17f
            setTextColor(color)
            setTypeface(typeface, Typeface.BOLD)
            background = GradientDrawable().apply { cornerRadius = px(32).toFloat(); setColor(fill) }
            stateListAnimator = null
            setOnClickListener { onClick() }
        }

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(panelColor)
            setPadding(px(28), px(48), px(28), px(48))
        }
        fun textParams() =
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(14) }
        fun buttonParams() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(58)).apply { topMargin = px(14) }

        column.addView(label("Reclaim shield", 14f, teal, true))
        if (focusUntilMillis != null) {
            val until = DateFormat.getTimeFormat(context).format(Date(focusUntilMillis))
            column.addView(label("Focus time until $until", 28f, text, true), textParams())
            column.addView(
                label("$appName is closed during your focus session. Stay with it. You set this time for yourself.", 17f, muted, false),
                textParams(),
            )
        } else {
            column.addView(label("You've reached today's limit", 28f, text, true), textParams())
            column.addView(
                label("$appName is paused until tomorrow. Take a breath, or read something worth your time instead.", 17f, muted, false),
                textParams(),
            )
            column.addView(pill("See reading list", teal, onTeal, onReadingList), buttonParams().apply { topMargin = px(32) })
        }
        column.addView(pill("Go to home screen", soft, text, onHome), buttonParams())
        return column
    }
}
