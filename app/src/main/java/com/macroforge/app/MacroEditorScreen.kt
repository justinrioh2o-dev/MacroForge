package com.macroforge.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun MacroEditorScreen(
    macro: Macro,
    onChange: (Macro) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Ready") }
    var isRunning by remember { mutableStateOf(false) }
    var xText by remember { mutableStateOf("540") }
    var yText by remember { mutableStateOf("1500") }
    var x2Text by remember { mutableStateOf("540") }
    var y2Text by remember { mutableStateOf("600") }
    var durText by remember { mutableStateOf("800") }
    var waitText by remember { mutableStateOf("1000") }
    var repeatText by remember { mutableStateOf(macro.repeat.toString()) }
    var gapText by remember { mutableStateOf(macro.gapMs.toString()) }
    var selectedTarget by remember { mutableStateOf<String?>(null) }
    var thresholdText by remember { mutableStateOf("85") }
    var timeoutText by remember { mutableStateOf("10") }
    val targets = remember { TargetStore.list(context) }
    val startCapture = rememberCaptureStarter { status = it }

    var serviceOn by remember { mutableStateOf(MacroAccessibilityService.instance != null) }
    var captureOn by remember { mutableStateOf(ScreenCaptureService.instance != null) }
    LaunchedEffect(Unit) {
        while (true) {
            serviceOn = MacroAccessibilityService.instance != null
            captureOn = ScreenCaptureService.instance != null
            delay(500)
        }
    }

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

    fun addImageStep(type: String) {
        val t = selectedTarget
        if (t == null) {
            status = "Pick a target first"
            return
        }
        val th = (thresholdText.toIntOrNull() ?: 85).coerceIn(50, 100)
        val sec = (timeoutText.toLongOrNull() ?: 10L).coerceIn(1L, 120L)
        addStep(Step(type, ms = sec * 1000, target = t, threshold = th))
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
            Text("Accessibility service: ${if (serviceOn) "ON" else "OFF"}")
            Text("Screen capture: ${if (captureOn) "ON" else "OFF"}")
            Text("Status: $status")
            OutlinedButton(onClick = startCapture) { Text("Start screen capture") }
        }
        item {
            Text("Looping", style = MaterialTheme.typography.titleMedium)
            Text("Repeat 0 keeps going until you press Stop.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    "Repeat (0 = until Stop)",
                    repeatText,
                    {
                        repeatText = it
                        onChange(macro.copy(repeat = (it.toIntOrNull() ?: 1).coerceIn(0, 9999)))
                    },
                    Modifier.weight(1f)
                )
                NumberField(
                    "Pause between loops (ms)",
                    gapText,
                    {
                        gapText = it
                        onChange(macro.copy(gapMs = (it.toLongOrNull() ?: 500L).coerceIn(100L, 600000L)))
                    },
                    Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !isRunning,
                    onClick = {
                        val service = MacroAccessibilityService.instance
                        if (service == null) {
                            status = "Accessibility service is off"
                        } else if (macro.steps.isEmpty()) {
                            status = "Add some steps first"
                        } else {
                            isRunning = true
                            status = "Starting in 5 seconds..."
                            val steps = macro.steps
                            val repeat = macro.repeat
                            val gap = macro.gapMs
                            mainHandler.postDelayed({
                                if (isRunning) {
                                    MacroRunner.run(
                                        context,
                                        service,
                                        steps,
                                        { status = it },
                                        { isRunning = false },
                                        repeat,
                                        gap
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
            item { Text("No steps yet. Add a gesture, an image step or a wait below.") }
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
            Text("Add an image step", style = MaterialTheme.typography.titleMedium)
            if (targets.isEmpty()) {
                Text("No targets yet. Save one in Targets first.")
            }
            targets.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selectedTarget == t, onClick = { selectedTarget = t })
                    Text(t)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Match % (50-100)", thresholdText, { thresholdText = it }, Modifier.weight(1f))
                NumberField("Wait up to (seconds)", timeoutText, { timeoutText = it }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { addImageStep("findtap") }) { Text("Add find and tap") }
            Button(onClick = { addImageStep("waitimg") }) { Text("Add wait for image") }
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
