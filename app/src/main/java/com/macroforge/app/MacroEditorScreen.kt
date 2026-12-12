package com.macroforge.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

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
