package com.macroforge.app

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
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

private val mainHandler = Handler(Looper.getMainLooper())

fun runTapSequence(
    service: MacroAccessibilityService,
    x: Float,
    y: Float,
    times: Int,
    intervalMs: Long,
    onStatus: (String) -> Unit
) {
    fun step(i: Int) {
        if (i > times) {
            onStatus("Done: $times taps sent")
            return
        }
        service.tap(x, y) { ok ->
            onStatus(if (ok) "Tap $i of $times" else "Tap $i cancelled")
            mainHandler.postDelayed({ step(i + 1) }, intervalMs)
        }
    }
    step(1)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                var showTest by remember { mutableStateOf(false) }
                if (showTest) {
                    TapTestScreen(onBack = { showTest = false })
                } else {
                    DashboardScreen(onOpenTest = { showTest = true })
                }
            }
        }
    }
}

@Composable
fun NumberField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() }) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

@Composable
fun TapTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    var taps by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("Ready") }
    var xText by remember { mutableStateOf((metrics.widthPixels / 2).toString()) }
    var yText by remember { mutableStateOf((metrics.heightPixels * 78 / 100).toString()) }
    var timesText by remember { mutableStateOf("5") }
    var intervalText by remember { mutableStateOf("1000") }
    val enabled = MacroAccessibilityService.instance != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.align(Alignment.TopStart)) {
            Text("Tap test", style = MaterialTheme.typography.headlineMedium)
            Text(if (enabled) "Accessibility service: ON" else "Accessibility service: OFF")
            Text("Status: $status")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("X", xText, { xText = it }, Modifier.weight(1f))
                NumberField("Y", yText, { yText = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Taps (max 30)", timesText, { timesText = it }, Modifier.weight(1f))
                NumberField("Pause ms (min 500)", intervalText, { intervalText = it }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    val service = MacroAccessibilityService.instance
                    val x = xText.toFloatOrNull()
                    val y = yText.toFloatOrNull()
                    val times = (timesText.toIntOrNull() ?: 1).coerceIn(1, 30)
                    val interval = (intervalText.toLongOrNull() ?: 1000L).coerceAtLeast(500L)
                    if (service == null) {
                        status = "Service is off"
                    } else if (x == null || y == null) {
                        status = "Enter valid X and Y"
                    } else {
                        status = "Starting in 5 seconds..."
                        mainHandler.postDelayed({
                            runTapSequence(service, x, y, times, interval) { status = it }
                        }, 5000)
                    }
                }) {
                    Text("Start in 5s")
                }
                TextButton(onClick = onBack) {
                    Text("Back")
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
                .size(160.dp)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable { taps++ },
            contentAlignment = Alignment.Center
        ) {
            Text("Target\nTaps: $taps")
        }
    }
}

@Composable
fun DashboardScreen(onOpenTest: () -> Unit) {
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "My Macros",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenTest) {
                    Text("Tap test")
                }
            }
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
