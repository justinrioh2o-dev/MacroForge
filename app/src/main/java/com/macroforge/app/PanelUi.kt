package com.macroforge.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout

object PanelUi {
    fun bg(
        color: Int,
        radius: Int,
        oval: Boolean = false,
        strokeColor: Int = 0,
        strokeWidth: Int = 0
    ): GradientDrawable {
        return GradientDrawable().apply {
            if (oval) {
                shape = GradientDrawable.OVAL
            } else {
                cornerRadius = radius.toFloat()
            }
            setColor(color)
            if (strokeWidth > 0) setStroke(strokeWidth, strokeColor)
        }
    }

    fun button(context: Context, label: String, color: Int, onClick: () -> Unit): Button {
        val d = context.resources.displayMetrics.density
        return Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            background = bg(color, (14 * d).toInt())
            stateListAnimator = null
            minWidth = 0
            minHeight = 0
            minimumWidth = 0
            minimumHeight = 0
            setPadding((8 * d).toInt(), (9 * d).toInt(), (8 * d).toInt(), (9 * d).toInt())
            setOnClickListener { onClick() }
        }
    }

    fun row(context: Context, views: List<View>): LinearLayout {
        val d = context.resources.displayMetrics.density
        val r = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (6 * d).toInt(), 0, 0)
        }
        views.forEachIndexed { i, v ->
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            if (i < views.size - 1) lp.rightMargin = (6 * d).toInt()
            r.addView(v, lp)
        }
        return r
    }
}
