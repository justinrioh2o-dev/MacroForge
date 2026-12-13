package com.macroforge.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Step(
    val type: String,
    val x: Int = 0,
    val y: Int = 0,
    val x2: Int = 0,
    val y2: Int = 0,
    val ms: Long = 0L,
    val target: String = "",
    val threshold: Int = 85
) {
    fun label(): String = when (type) {
        "tap" -> "Tap at ($x, $y)"
        "hold" -> "Hold at ($x, $y) for $ms ms"
        "swipe" -> "Swipe ($x, $y) to ($x2, $y2) in $ms ms"
        "findtap" -> "Find '$target' and tap (up to ${ms / 1000}s, $threshold%)"
        "waitimg" -> "Wait for '$target' (up to ${ms / 1000}s, $threshold%)"
        else -> "Wait $ms ms"
    }
}

data class Macro(
    val id: Long,
    val name: String,
    val steps: List<Step>,
    val repeat: Int = 1,
    val gapMs: Long = 500L
)

object MacroStore {
    private const val PREFS = "macroforge"
    private const val KEY = "macros"

    fun load(context: Context): List<Macro> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY, "[]") ?: "[]"
        val array = JSONArray(json)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            val stepsArray = o.optJSONArray("steps")
            val steps = if (stepsArray == null) {
                emptyList()
            } else {
                (0 until stepsArray.length()).map { j ->
                    val s = stepsArray.getJSONObject(j)
                    Step(
                        s.getString("type"),
                        s.optInt("x"),
                        s.optInt("y"),
                        s.optInt("x2"),
                        s.optInt("y2"),
                        s.optLong("ms"),
                        s.optString("target", ""),
                        s.optInt("threshold", 85)
                    )
                }
            }
            Macro(
                o.getLong("id"),
                o.getString("name"),
                steps,
                o.optInt("repeat", 1),
                o.optLong("gapMs", 500L)
            )
        }
    }

    fun save(context: Context, macros: List<Macro>) {
        val array = JSONArray()
        macros.forEach { macro ->
            val stepsArray = JSONArray()
            macro.steps.forEach { s ->
                stepsArray.put(
                    JSONObject()
                        .put("type", s.type)
                        .put("x", s.x)
                        .put("y", s.y)
                        .put("x2", s.x2)
                        .put("y2", s.y2)
                        .put("ms", s.ms)
                        .put("target", s.target)
                        .put("threshold", s.threshold)
                )
            }
            array.put(
                JSONObject()
                    .put("id", macro.id)
                    .put("name", macro.name)
                    .put("steps", stepsArray)
                    .put("repeat", macro.repeat)
                    .put("gapMs", macro.gapMs)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, array.toString())
            .apply()
    }
}
