package com.macroforge.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

data class Macro(val id: Long, val name: String, val steps: Int)

object MacroStore {
    private const val PREFS = "macroforge"
    private const val KEY = "macros"

    fun load(context: Context): List<Macro> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY, "[]") ?: "[]"
        val array = JSONArray(json)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Macro(o.getLong("id"), o.getString("name"), o.getInt("steps"))
        }
    }

    fun save(context: Context, macros: List<Macro>) {
        val array = JSONArray()
        macros.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("steps", it.steps)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, array.toString())
            .apply()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                DashboardScreen()
            }
        }
    }
}

@Composable
fun DashboardScreen() {
    val context = LocalContext.current
    val macros = remember {
        mutableStateListOf<Macro>().apply { addAll(MacroStore.load(context)) }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = {
                macros.add(Macro(System.currentTimeMillis(), "Macro ${macros.size + 1}", 0))
                MacroStore.save(context, macros)
            }) {
                Text("+")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Text("My Macros", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            if (macros.isEmpty()) {
                Text("No macros yet. Tap + to add one.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(macros, key = { it.id }) { macro ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(macro.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${macro.steps} steps")
                                }
                                TextButton(onClick = {
                                    macros.remove(macro)
                                    MacroStore.save(context, macros)
                                }) {
                                    Text("Delete")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
