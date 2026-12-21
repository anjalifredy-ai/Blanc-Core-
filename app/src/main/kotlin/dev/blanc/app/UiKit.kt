package dev.blanc.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.TextView

/** Small helpers for the programmatic UI (sizes, colors, rounded buttons). */
class UiKit(private val ctx: Context) {
    fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    fun rounded(color: Int, radiusDp: Int, strokeColor: Int? = null): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.cornerRadius = dp(radiusDp).toFloat()
        if (strokeColor != null) d.setStroke(dp(1), strokeColor)
        return d
    }

    fun label(t: String): TextView {
        val v = TextView(ctx)
        v.text = t
        v.setTextColor(MUTED)
        return v
    }

    /** Transparent button with accent text. */
    fun flatButton(t: String, onClick: () -> Unit): Button {
        val b = Button(ctx)
        b.text = t
        b.setAllCaps(false)
        b.setTextColor(ACCENT)
        b.setBackgroundColor(Color.TRANSPARENT)
        b.setOnClickListener { onClick() }
        return b
    }

    /** Rounded filled button. */
    fun solidButton(t: String, fillColor: Int, textColor: Int, onClick: () -> Unit): Button {
        val b = Button(ctx)
        b.text = t
        b.setAllCaps(false)
        b.setTextColor(textColor)
        b.setTypeface(b.typeface, Typeface.BOLD)
        b.background = rounded(fillColor, 14)
        b.setOnClickListener { onClick() }
        return b
    }

    companion object {
        val BG = Color.parseColor("#0F1115")
        val SIDEBAR = Color.parseColor("#14171D")
        val CARD = Color.parseColor("#1A1D24")
        val CARD_LIGHT = Color.parseColor("#2A2F3A")
        val ACCENT = Color.parseColor("#3DDC84")
        val MUTED = Color.parseColor("#9AA3AF")
    }
}
