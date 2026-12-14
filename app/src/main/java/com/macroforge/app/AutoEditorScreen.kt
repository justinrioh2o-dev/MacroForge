package com.macroforge.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun AutoEditorScreen(
    set: AutoSet,
    onChange: (AutoSet) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var cooldownText by remember { mutableStateOf(set.cooldownMs.toString()) }
    var scanText by remember { mutableStateOf(set.scanMs.toString()) }
    var openIndex by remember { mutableStateOf(-1) }

    fun updateRule(index: Int, rule: AutoRule) {
        onChange(set.copy(rules = set.rules.mapIndexed { i, r -> if (i == index) rule else r }))
    }

    fun move(index: Int, delta: Int) {
        val to = index + delta
        if (to < 0 || to >= set.rules.size) return
        val list = set.rules.toMutableList()
        val item = list.removeAt(index)
        list.add(to, item)
        openIndex = -1
        onChange(set.copy(rules = list))
    }

    fun remove(index: Int) {
        openIndex = -1
        onChange(set.copy(rules = set.rules.filterIndexed { i, _ -> i != index }))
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
                    "Edit Auto set",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onBack) { Text("Back") }
            }
        }
        item {
            OutlinedTextField(
                value = set.name,
                onValueChange = { onChange(set.copy(name = it)) },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Text("How Auto plays this set", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = !set.ordered,
                    onClick = { onChange(set.copy(ordered = false)) }
                )
                Text("Not in order: whichever picture shows up")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = set.ordered,
                    onClick = { onChange(set.copy(ordered = true)) }
                )
                Text("In order: picture 1, then 2, then 3, then repeat")
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    "Cooldown ms",
                    cooldownText,
                    {
                        cooldownText = it
                        onChange(set.copy(cooldownMs = (it.toLongOrNull() ?: 1000L).coerceIn(100L, 60000L)))
                    },
                    Modifier.weight(1f)
                )
                NumberField(
                    "Scan every ms",
                    scanText,
                    {
                        scanText = it
                        onChange(set.copy(scanMs = (it.toLongOrNull() ?: 400L).coerceIn(100L, 5000L)))
                    },
                    Modifier.weight(1f)
                )
            }
            Text(
                "Cooldown: how long before the same picture can be used again. " +
                    "Scan: pause between looks at the screen. Restart Auto to apply changes.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        item {
            Text("Pictures (${set.rules.size})", style = MaterialTheme.typography.titleMedium)
            if (set.rules.isEmpty()) {
                Text("No pictures left. Record a new set with Pic Rec.")
            }
        }
        itemsIndexed(set.rules) { index, rule ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val thumb = remember(rule.target) { TargetStore.load(context, rule.target) }
                        if (thumb != null) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = rule.target,
                                modifier = Modifier.size(56.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        ) {
                            Text("${index + 1}. ${rule.label()}")
                            Text("match ${rule.threshold}%", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = {
                            openIndex = if (openIndex == index) -1 else index
                        }) { Text(if (openIndex == index) "Close" else "Edit") }
                    }
                    if (openIndex == index) {
                        RuleFields(rule) { updated -> updateRule(index, updated) }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { move(index, -1) }) { Text("Up") }
                            TextButton(onClick = { move(index, 1) }) { Text("Down") }
                            TextButton(onClick = { remove(index) }) { Text("Delete") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RuleFields(rule: AutoRule, onRule: (AutoRule) -> Unit) {
    var holdText by remember { mutableStateOf(rule.holdMs.toString()) }
    var dxText by remember { mutableStateOf(rule.dx.toString()) }
    var dyText by remember { mutableStateOf(rule.dy.toString()) }
    var thText by remember { mutableStateOf(rule.threshold.toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Action", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("tap", "hold", "swipe").forEach { a ->
                if (rule.action == a) {
                    Button(onClick = { }) { Text(a) }
                } else {
                    OutlinedButton(onClick = { onRule(rule.copy(action = a)) }) { Text(a) }
                }
            }
        }
        if (rule.action != "tap") {
            NumberField(
                if (rule.action == "hold") "Hold time ms (100-10000)" else "Swipe time ms (100-5000)",
                holdText,
                {
                    holdText = it
                    onRule(rule.copy(holdMs = (it.toLongOrNull() ?: 600L).coerceIn(100L, 10000L)))
                },
                Modifier.fillMaxWidth()
            )
        }
        if (rule.action == "swipe") {
            Text("Swipe goes from the found picture by this much (minus = left or up)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dxText,
                    onValueChange = { v ->
                        dxText = v.filterIndexed { i, c -> c.isDigit() || (i == 0 && c == '-') }
                        onRule(rule.copy(dx = dxText.toIntOrNull() ?: 0))
                    },
                    label = { Text("Move X") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = dyText,
                    onValueChange = { v ->
                        dyText = v.filterIndexed { i, c -> c.isDigit() || (i == 0 && c == '-') }
                        onRule(rule.copy(dy = dyText.toIntOrNull() ?: 0))
                    },
                    label = { Text("Move Y") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        NumberField(
            "Match % (50-100)",
            thText,
            {
                thText = it
                onRule(rule.copy(threshold = (it.toIntOrNull() ?: 85).coerceIn(50, 100)))
            },
            Modifier.fillMaxWidth()
        )
    }
}
