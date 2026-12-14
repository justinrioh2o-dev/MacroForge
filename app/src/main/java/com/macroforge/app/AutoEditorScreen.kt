package com.macroforge.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
    var newText by remember { mutableStateOf("") }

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

    fun addTextRule() {
        val t = newText.trim()
        if (t.isEmpty() || set.rules.size >= 50) return
        onChange(set.copy(rules = set.rules + AutoRule("", kind = "text", text = t)))
        newText = ""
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
                Text("Not in order: whichever shows up")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = set.ordered,
                    onClick = { onChange(set.copy(ordered = true)) }
                )
                Text("In order: rule 1, then 2, then 3, then repeat")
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
                "Cooldown: how long before the same rule can fire again. " +
                    "Scan: pause between looks at the screen. Restart Auto to apply changes.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        item {
            Text("Rules (${set.rules.size})", style = MaterialTheme.typography.titleMedium)
            if (set.rules.isEmpty()) {
                Text("No rules yet. Record some with Auto Rec, or add a text rule below.")
            }
        }
        itemsIndexed(set.rules) { index, rule ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (rule.kind == "text") {
                            Box(
                                modifier = Modifier.size(56.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Aa", style = MaterialTheme.typography.titleLarge)
                            }
                        } else {
                            val thumb = remember(rule.target) {
                                TargetStore.load(context, rule.target)
                            }
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = rule.target,
                                    modifier = Modifier.size(56.dp),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                Box(
                                    modifier = Modifier.size(56.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("?", style = MaterialTheme.typography.titleLarge)
                                }
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        ) {
                            Text("${index + 1}. ${rule.label()}")
                            val detail = if (rule.kind == "text") {
                                if (rule.exact) "whole word or line only" else "contains the text"
                            } else {
                                "match ${rule.threshold}%"
                            }
                            Text(detail, style = MaterialTheme.typography.bodySmall)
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
        item {
            Text("Add a text rule", style = MaterialTheme.typography.titleMedium)
            Text(
                "Type the words to watch for. It taps them when they appear. " +
                    "You can change where it taps in Edit.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = newText,
                onValueChange = { newText = it },
                label = { Text("Text to watch for") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            Button(onClick = { addTextRule() }) { Text("Add text rule") }
        }
    }
}

@Composable
fun RuleFields(rule: AutoRule, onRule: (AutoRule) -> Unit) {
    var textValue by remember { mutableStateOf(rule.text) }
    var holdText by remember { mutableStateOf(rule.holdMs.toString()) }
    var dxText by remember { mutableStateOf(rule.dx.toString()) }
    var dyText by remember { mutableStateOf(rule.dy.toString()) }
    var thText by remember { mutableStateOf(rule.threshold.toString()) }
    var txText by remember { mutableStateOf(if (rule.tapX >= 0) rule.tapX.toString() else "") }
    var tyText by remember { mutableStateOf(if (rule.tapY >= 0) rule.tapY.toString() else "") }
    val atSpot = rule.tapX >= 0

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (rule.kind == "text") {
            Text("What to look for", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = textValue,
                onValueChange = {
                    textValue = it
                    onRule(rule.copy(text = it))
                },
                label = { Text("Text") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = rule.exact,
                    onCheckedChange = { onRule(rule.copy(exact = it)) }
                )
                Text("  Whole word or line only")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = rule.local,
                    onCheckedChange = { onRule(rule.copy(local = it)) },
                    enabled = rule.rw > 0
                )
                Text(
                    if (rule.rw > 0) {
                        "  Search only near where it was recorded (faster)"
                    } else {
                        "  Search only near where it was recorded (no area saved)"
                    }
                )
            }
        }

        Text("Where to press", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = !atSpot,
                onClick = { onRule(rule.copy(tapX = -1, tapY = -1)) }
            )
            Text("On the thing it finds")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = atSpot,
                onClick = {
                    val x = if (rule.tapX >= 0) rule.tapX else 500
                    val y = if (rule.tapY >= 0) rule.tapY else 500
                    txText = x.toString()
                    tyText = y.toString()
                    onRule(rule.copy(tapX = x, tapY = y))
                }
            )
            Text("At a spot on the screen")
        }
        if (atSpot) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    "Spot X",
                    txText,
                    {
                        txText = it
                        onRule(rule.copy(tapX = it.toIntOrNull() ?: 0))
                    },
                    Modifier.weight(1f)
                )
                NumberField(
                    "Spot Y",
                    tyText,
                    {
                        tyText = it
                        onRule(rule.copy(tapY = it.toIntOrNull() ?: 0))
                    },
                    Modifier.weight(1f)
                )
            }
        }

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
            Text("Swipe goes this far from where it presses (minus = left or up)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dxText,
                    onValueChange = { v ->
                        dxText = v.filterIndexed { i, c -> c.isDigit() || (i == 0 && c == '-') }
                        onRule(rule.copy(dx = dxText.toIntOrNull() ?: 0))
                    },
                    label = { Text("Move X") },
                    singleLine = true,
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
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (rule.kind != "text") {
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
}
