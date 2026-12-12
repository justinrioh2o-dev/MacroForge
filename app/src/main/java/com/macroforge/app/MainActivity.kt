package com.macroforge.app

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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

data class Step(
    val type: String,
    val x: Int = 0,
    val y: Int = 0,
    val x2: Int = 0,
    val y2: Int = 0,
    val ms: Long = 0L
) {
    fun label(): String = when (type) {
        "tap" -> "Tap at ($x, $y)"
        "hold" -> "Hold at ($x, $y) for $ms ms"
        "swipe" -> "Swipe ($x, $y) to ($x2, $y2) in $ms ms"
        else -> "Wait $ms ms"
    }
}

data class Macro(val id: Long, val name: String, val steps: List<Step>)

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
                        s.optLong("ms")
                    )
                }
            }
            Macro(o.getLong("id"), o.getString("name"), steps)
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
                )
            }
            array.put(
                JSONObject()
                    .put("id", macro.id)
                    .put("name", macro.name)
                    .put("steps", stepsArray)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, array.toString())
            .apply()
    }
}

private val mainHandler = Handler(Looper.getMainLooper())

object MacroRunner {
    @Volatile
    var running = false
    private var token = 0

    fun run(
        service: MacroAccessibilityService,
        steps: List<Step>,
        onStatus: (String) -> Unit,
        onFinish: () -> Unit
    ) {
        running = true
        token += 1
        val myToken = token

        fun next(i: Int) {
            if (myToken != token) return
            if (!running) {
                onStatus("Stopped")
                onFinish()
                return
            }
            if (i >= steps.size) {
                running = false
                onStatus("Done: ${steps.size} steps")
                onFinish()
                return
            }
            val step = steps[i]
            onStatus("Step ${i + 1} of ${steps.size}: ${step.label()}")
            when (step.type) {
                "tap" -> service.tap(step.x.toFloat(), step.y.toFloat()) {
                    mainHandler.postDelayed({ next(i + 1) }, 300)
                }
                "hold" -> service.tap(step.x.toFloat(), step.y.toFloat(), step.ms) {
                    mainHandler.postDelayed({ next(i + 1) }, 300)
                }
                "swipe" -> service.swipe(
                    step.x.toFloat(),
                    step.y.toFloat(),
                    step.x2.toFloat(),
                    step.y2.toFloat(),
                    step.ms
                ) {
                    mainHandler.postDelayed({ next(i + 1) }, 300)
                }
                else -> mainHandler.postDelayed({ next(i + 1) }, step.ms)
            }
        }
        next(0)
    }

    fun stop() {
        running = false
    }
}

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
                AppRoot()
            }
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val macros = remember {
        mutableStateListOf<Macro>().apply { addAll(MacroStore.load(context)) }
    }
    var screen by remember { mutableStateOf("dashboard") }
    var editingId by remember { mutableStateOf(0L) }
    val editing = macros.firstOrNull { it.id == editingId }

    BackHandler(enabled = screen != "dashboard") { screen = "dashboard" }

    if (screen == "test") {
        TapTestScreen(onBack = { screen = "dashboard" })
    } else if (screen == "edit" && editing != null) {
        MacroEditorScreen(
            macro = editing,
            onChange = { updated ->
                val idx = macros.indexOfFirst { it.id == updated.id }
                if (idx >= 0) {
                    macros[idx] = updated
                    MacroStore.save(context, macros)
                }
            },
            onBack = { screen = "dashboard" }
        )
    } else {
        DashboardScreen(
            macros = macros,
            onAdd = {
                macros.add(Macro(System.currentTimeMillis(), "Macro ${macros.size + 1}", emptyList()))
                MacroStore.save(context, macros)
            },
            onDelete = { macro ->
                macros.remove(macro)
                MacroStore.save(context, macros)
            },
            onOpen = { macro ->
                editingId = macro.id
                screen = "edit"
            },
            onOpenTest = { screen = "test" }
        )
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
fun MacroEditorScreen(
    macro: Macro,
    onChange: (Macro) -> Unit,
    onBack: () -> Unit
) {
    var status by remember { mutableStateOf("Ready") }
    var isRunning by remember { mutableStateOf(false) }
    var xText by remember { mutableStateOf("540") }
    var yText by remember { mutableStateOf("1500") }
    var x2Text by remember { mutableStateOf("540") }
    var y2Text by remember { mutableStateOf("600") }
    var durText by remember { mutableStateOf("800") }
    var waitText by remember { mutableStateOf("1000") }
    val enabled = MacroAccessibilityService.instance != null

    DisposableEffect(Unit) {
        onDispose { MacroRunner.stop() }
    }

    fun addStep(step: Step) {
        if (macro.steps.size >= 50) {
            status = "Maximum 50 steps"
        } else {
            onChange(macro.copy(steps = macro.steps + step))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Edit macro",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onBack) { Text("Back") }
            }
        }
        item {
            OutlinedTextField(
                value = macro.name,
                onValueChange = { onChange(macro.copy(name = it)) },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Text(if (enabled) "Accessibility service: ON" else "Accessibility service: OFF")
            Text("Status: $status")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !isRunning,
                    onClick = {
                        val service = MacroAccessibilityService.instance
                        if (service == null) {
                            status = "Service is off"
                        } else if (macro.steps.isEmpty()) {
                            status = "Add some steps first"
                        } else {
                            isRunning = true
                            status = "Starting in 5 seconds..."
                            val steps = macro.steps
                            mainHandler.postDelayed({
                                if (isRunning) {
                                    MacroRunner.run(
                                        service,
                                        steps,
                                        { status = it },
                                        { isRunning = false }
                                    )
                                }
                            }, 5000)
                        }
                    }
                ) { Text("Run in 5s") }
                OutlinedButton(
                    enabled = isRunning,
                    onClick = {
                        MacroRunner.stop()
                        isRunning = false
                        status = "Stopped"
                    }
                ) { Text("Stop") }
            }
        }
        item {
            Text("Steps (${macro.steps.size})", style = MaterialTheme.typography.titleMedium)
        }
        if (macro.steps.isEmpty()) {
            item { Text("No steps yet. Add a gesture or a wait below.") }
        }
        itemsIndexed(macro.steps) { index, step ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${index + 1}. ${step.label()}",
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        onChange(
                            macro.copy(
                                steps = macro.steps.filterIndexed { i, _ -> i != index }
                            )
                        )
                    }) { Text("Delete") }
                }
            }
        }
        item {
            Text("Add a gesture", style = MaterialTheme.typography.titleMedium)
            Text("Start point (used by tap, hold and swipe)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("X", xText, { xText = it }, Modifier.weight(1f))
                NumberField("Y", yText, { yText = it }, Modifier.weight(1f))
            }
            Text("End point (swipe only)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("End X", x2Text, { x2Text = it }, Modifier.weight(1f))
                NumberField("End Y", y2Text, { y2Text = it }, Modifier.weight(1f))
            }
            NumberField(
                "Duration ms (hold 100-10000, swipe 100-5000)",
                durText,
                { durText = it },
                Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val x = xText.toIntOrNull()
                    val y = yText.toIntOrNull()
                    if (x == null || y == null) {
                        status = "Enter valid X and Y"
                    } else {
                        addStep(Step("tap", x = x, y = y))
                    }
                }) { Text("Add tap") }
                Button(onClick = {
                    val x = xText.toIntOrNull()
                    val y = yText.toIntOrNull()
                    val ms = (durText.toLongOrNull() ?: 800L).coerceIn(100L, 10000L)
                    if (x == null || y == null) {
                        status = "Enter valid X and Y"
                    } else {
                        addStep(Step("hold", x = x, y = y, ms = ms))
                    }
                }) { Text("Add hold") }
            }
            Button(onClick = {
                val x = xText.toIntOrNull()
                val y = yText.toIntOrNull()
                val x2 = x2Text.toIntOrNull()
                val y2 = y2Text.toIntOrNull()
                val ms = (durText.toLongOrNull() ?: 800L).coerceIn(100L, 5000L)
                if (x == null || y == null || x2 == null || y2 == null) {
                    status = "Enter valid start and end points"
                } else {
                    addStep(Step("swipe", x = x, y = y, x2 = x2, y2 = y2, ms = ms))
                }
            }) { Text("Add swipe") }
        }
        item {
            Text("Add a wait", style = MaterialTheme.typography.titleMedium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NumberField("Milliseconds (100-60000)", waitText, { waitText = it }, Modifier.weight(1f))
                Button(onClick = {
                    val ms = (waitText.toLongOrNull() ?: 1000L).coerceIn(100L, 60000L)
                    addStep(Step("wait", ms = ms))
                }) { Text("Add wait") }
            }
        }
    }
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
fun DashboardScreen(
    macros: List<Macro>,
    onAdd: () -> Unit,
    onDelete: (Macro) -> Unit,
    onOpen: (Macro) -> Unit,
    onOpenTest: () -> Unit
) {
    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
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
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpen(macro) }
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(macro.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${macro.steps.size} steps")
                                }
                                TextButton(onClick = { onDelete(macro) }) {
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
