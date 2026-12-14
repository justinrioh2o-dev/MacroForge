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
    val rh: Int = 0,
    val recX: Int = -1,
    val recY: Int = -1,
    val seq: Int = 0,
    val priority: Int = 0,
    val was: String = ""
) {
    // Where a "button" rule presses: the chosen spot, else where you tapped when recording.
    fun pressX(): Int = if (tapX >= 0) tapX else recX
    fun pressY(): Int = if (tapY >= 0) tapY else recY

    fun label(): String {
        if (kind == "button") {
            val px = pressX()
            val py = pressY()
            val spot = if (px >= 0 && py >= 0) "($px, $py)" else "(no spot saved)"
            return when (action) {
                "hold" -> "Tap only: hold $spot for $holdMs ms"
                "swipe" -> "Tap only: swipe from $spot by ($dx, $dy)"
                else -> "Tap only: tap $spot"
            }
        }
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

// seq > 0: the rule belongs to that sequence group.
// seq < 0: the rule is explicitly "any order".
// seq == 0: the rule follows the set default (any order, or one big sequence).
// Returns 0 for any order, or the group number for a sequence.
fun groupOf(rule: AutoRule, setOrdered: Boolean): Int = when {
    rule.seq > 0 -> rule.seq
    rule.seq < 0 -> 0
    setOrdered -> 100000
    else -> 0
}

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
                    r.optInt("rh"),
                    r.optInt("recX", -1),
                    r.optInt("recY", -1),
                    r.optInt("seq", 0),
                    r.optInt("priority", 0),
                    r.optString("was", "")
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
                        .put("recX", r.recX)
                        .put("recY", r.recY)
                        .put("seq", r.seq)
                        .put("priority", r.priority)
                        .put("was", r.was)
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
