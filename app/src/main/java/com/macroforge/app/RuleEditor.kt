package com.macroforge.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
fun RuleEditor(rule: AutoRule, onRule: (AutoRule) -> Unit) {
    var textValue by remember { mutableStateOf(rule.text) }
    var holdText by remember { mutableStateOf(rule.holdMs.toString()) }
    var dxText by remember { mutableStateOf(rule.dx.toString()) }
    var dyText by remember { mutableStateOf(rule.dy.toString()) }
    var thText by remember { mutableStateOf(rule.threshold.toString()) }
    var txText by remember {
        mutableStateOf(if (rule.pressX() >= 0) rule.pressX().toString() else "")
    }
    var tyText by remember {
        mutableStateOf(if (rule.pressY() >= 0) rule.pressY().toString() else "")
    }
    var prioText by remember { mutableStateOf(rule.priority.toString()) }
    var seqText by remember {
        mutableStateOf(if (rule.seq in 1..99999) rule.seq.toString() else "1")
    }
    val isButton = rule.kind == "button"
    val atSpot = rule.tapX >= 0

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (rule.kind == "text") {
            Label("What to look for")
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

        if (isButton) {
            Label("Tap only")
            Text(
                "This rule does not look at the screen. It presses this spot every time its turn comes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
            if (rule.was.isNotEmpty()) {
                OutlinedButton(onClick = { onRule(rule.copy(kind = rule.was, was = "")) }) {
                    Text("Switch back to ${if (rule.was == "text") "text" else "picture"}")
                }
            }
        } else {
            Label("Where to press")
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
                        val x = if (rule.tapX >= 0) rule.tapX else if (rule.recX >= 0) rule.recX else 500
                        val y = if (rule.tapY >= 0) rule.tapY else if (rule.recY >= 0) rule.recY else 500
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
            if (rule.recX >= 0 || rule.tapX >= 0) {
                OutlinedButton(onClick = { onRule(rule.copy(kind = "button", was = rule.kind)) }) {
                    Text("Change to Tap only (use the recorded spot)")
                }
            } else {
                Text(
                    "Tap only is not available: no spot was saved for this rule (recorded before the update).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Label("Action")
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
            Text(
                "Swipe goes this far from where it presses (minus = left or up)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
        if (rule.kind == "image") {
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

        Label("Priority and order")
        NumberField(
            "Priority 0-99 (optional, bigger goes first)",
            prioText,
            {
                prioText = it
                onRule(rule.copy(priority = (it.toIntOrNull() ?: 0).coerceIn(0, 99)))
            },
            Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = rule.seq == 0, onClick = { onRule(rule.copy(seq = 0)) })
            Text("Follow the set's setting")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = rule.seq < 0, onClick = { onRule(rule.copy(seq = -1)) })
            Text("Any order")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = rule.seq > 0,
                onClick = {
                    val g = (seqText.toIntOrNull() ?: 1).coerceIn(1, 99)
                    onRule(rule.copy(seq = g))
                }
            )
            Text("In a sequence group")
        }
        if (rule.seq > 0) {
            NumberField(
                "Group number (1-99)",
                seqText,
                {
                    seqText = it
                    onRule(rule.copy(seq = (it.toIntOrNull() ?: 1).coerceIn(1, 99)))
                },
                Modifier.fillMaxWidth()
            )
        }
    }
}
