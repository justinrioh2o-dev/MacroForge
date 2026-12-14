package com.macroforge.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class AutoRule(
    val target: String,
    val action: String = "tap",
    val holdMs: Long = 600L,
    val dx: Int = 0,
    val dy: Int = 0,
    val threshold: Int = 85,
    val kind: String = "image",
    val text: String = "",
    val exact: Boolean = false,
    val tapX: Int = -1,
    val tapY: Int = -1,
    val local: Boolean = false,
    val rx: Int = 0,
    val ry: Int = 0,
    val rw: Int = 0,
    val rh: Int = 0
) {
    fun label(): String {
        val what = if (kind == "text") "text '$text'" else "picture '$target'"
        val where = if (tapX >= 0) "at ($tapX, $tapY)" else "on it"
        val act = when (action) {
            "hold" -> "hold $where for $holdMs ms"
            "swipe" -> "swipe $where by ($dx, $dy)"
            else -> "tap $where"
        }
        return "If $what appears: $act"
    }
}

data class AutoSet(
    val id: Long,
    val name: String,
    val rules: List<AutoRule>,
    val ordered: Boolean = false,
    val cooldownMs: Long = 1000L,
    val scanMs: Long = 400L
)

object AutoStore {
    private const val PREFS = "macroforge"
    private const val KEY = "autosets"
    private const val ACTIVE = "auto_active_id"

    fun load(context: Context): List<AutoSet> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val array = JSONArray(prefs.getString(KEY, "[]") ?: "[]")
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            val rulesArray = o.optJSONArray("rules") ?: JSONArray()
            val rules = (0 until rulesArray.length()).map { j ->
                val r = rulesArray.getJSONObject(j)
                AutoRule(
                    r.optString("target", ""),
                    r.optString("action", "tap"),
                    r.optLong("holdMs", 600L),
                    r.optInt("dx"),
                    r.optInt("dy"),
                    r.optInt("threshold", 85),
                    r.optString("kind", "image"),
                    r.optString("text", ""),
                    r.optBoolean("exact", false),
                    r.optInt("tapX", -1),
                    r.optInt("tapY", -1),
                    r.optBoolean("local", false),
                    r.optInt("rx"),
                    r.optInt("ry"),
                    r.optInt("rw"),
                    r.optInt("rh")
                )
            }
            AutoSet(
                o.getLong("id"),
                o.getString("name"),
                rules,
                o.optBoolean("ordered", false),
                o.optLong("cooldownMs", 1000L),
                o.optLong("scanMs", 400L)
            )
        }
    }

    fun save(context: Context, sets: List<AutoSet>) {
        val array = JSONArray()
        sets.forEach { set ->
            val rulesArray = JSONArray()
            set.rules.forEach { r ->
                rulesArray.put(
                    JSONObject()
                        .put("target", r.target)
                        .put("action", r.action)
                        .put("holdMs", r.holdMs)
                        .put("dx", r.dx)
                        .put("dy", r.dy)
                        .put("threshold", r.threshold)
                        .put("kind", r.kind)
                        .put("text", r.text)
                        .put("exact", r.exact)
                        .put("tapX", r.tapX)
                        .put("tapY", r.tapY)
                        .put("local", r.local)
                        .put("rx", r.rx)
                        .put("ry", r.ry)
                        .put("rw", r.rw)
                        .put("rh", r.rh)
                )
            }
            array.put(
                JSONObject()
                    .put("id", set.id)
                    .put("name", set.name)
                    .put("rules", rulesArray)
                    .put("ordered", set.ordered)
                    .put("cooldownMs", set.cooldownMs)
                    .put("scanMs", set.scanMs)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, array.toString())
            .apply()
    }

    fun activeId(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(ACTIVE, 0L)

    fun setActive(context: Context, id: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(ACTIVE, id)
            .apply()
    }

    fun active(context: Context): AutoSet? {
        val id = activeId(context)
        return load(context).firstOrNull { it.id == id }
    }
}
