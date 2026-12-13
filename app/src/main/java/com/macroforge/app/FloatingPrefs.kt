package com.macroforge.app

import android.content.Context

object FloatingPrefs {
    private const val PREFS = "macroforge"
    private const val KEY = "floating_id"

    fun getId(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY, 0L)

    fun setId(context: Context, id: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY, id)
            .apply()
    }
}
