@file:OptIn(ExperimentalFoundationApi::class)

package com.macroforge.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
    var selected by remember { mutableStateOf(setOf<Int>()) }
    var anchor by remember { mutableStateOf(-1) }
    var showPriority by remember { mutableStateOf(false) }
    var priorityText by remember { mutableStateOf("0") }
    var notice by remember { mutableStateOf("") }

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
        selected = emptySet()
        onChange(set.copy(rules = list))
    }

    fun remove(index: Int) {
        openIndex = -1
        selected = emptySet()
        onChange(set.copy(rules = set.rules.filterIndexed { i, _ -> i != index }))
    }

    fun addTextRule() {
        val t = newText.trim()
        if (t.isEmpty() || set.rules.size >= 50) return
        onChange(set.copy(rules = set.rules + AutoRule("", kind = "text", text = t)))
        newText = ""
    }

    fun validSelected(): Set<Int> = selected.filter { it in set.rules.indices }.toSet()

    fun applyToSelected(transform: (AutoRule) -> AutoRule) {
        val idx = validSelected()
        onChange(
            set.copy(rules = set.rules.mapIndexed { i, r -> if (i in idx) transform(r) else r })
        )
    }

    fun toggle(index: Int) {
        selected = if (index in selected) selected - index else selected + index
        anchor = index
    }

    fun selectRange(index: Int) {
        if (anchor < 0 || selected.isEmpty()) {
            selected = setOf(index)
            anchor = index
        } else {
            val a = minOf(anchor, index)
            val b = maxOf(anchor, index)
            selected = selected + (a..b).toSet()
        }
    }

    fun makeSequence() {
        val idx = validSelected()
        if (idx.size < 2) {
            notice = "Select at least 2 rules for a sequence."
            return
        }
        val next = (set.rules.filter { it.seq in 1..99999 }.maxOfOrNull { it.seq } ?: 0) + 1
        applyToSelected { it.copy(seq = next) }
        notice = "${idx.size} rules are now sequence $next, in the order they appear in the list."
    }

    fun makeAnyOrder() {
        applyToSelected { it.copy(seq = -1) }
        notice = "Selected rules are now any order."
    }

    fun applyPriority() {
        val p = (priorityText.toIntOrNull() ?: 0).coerceIn(0, 99)
        applyToSelected { it.copy(priority = p) }
        notice = "Priority $p applied. Bigger numbers go first."
        showPriority = false
    }

    fun makeTapOnly() {
        var changed = 0
        var skipped = 0
        applyToSelected { r ->
            if (r.kind == "button") {
                r
            } else if (r.recX < 0 && r.tapX < 0) {
                skipped += 1
                r
            } else {
                changed += 1
                r.copy(kind = "button", was = r.kind)
            }
        }
        notice = "$changed changed to Tap only" +
            if (skipped > 0) ", $skipped skipped (no saved spot, recorded before the update)." else "."
    }

    fun restoreSelected() {
        var count = 0
        applyToSelected { r ->
            if (r.kind == "button" && r.was.isNotEmpty()) {
                count += 1
                r.copy(kind = r.was, was = "")
            } else {
                r
            }
        }
        notice = "$count rules switched back to picture or text."
    }

    fun deleteSelected() {
        val idx = validSelected()
        onChange(set.copy(rules = set.rules.filterIndexed { i, _ -> i !in idx }))
        selected = emptySet()
        anchor = -1
        openIndex = -1
        notice = ""
    }

    fun groupTag(rule: AutoRule): String {
        val g = groupOf(rule, set.ordered)
        val base = when {
            g == 0 -> "any order"
            g >= 100000 -> "sequence (whole set)"
            else -> "sequence $g"
        }
        val p = if (rule.priority != 0) ", priority ${rule.priority}" else ""
        return base + p
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp)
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
                Text("Default for rules without their own order", style = MaterialTheme.typography.titleMedium)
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
                Text(
                    "Rules you group with Sequence or Any order below override this.",
                    style = MaterialTheme.typography.bodySmall
                )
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
                Text(
                    "Hold a rule to select it. Tap others to add them, or hold another one to select everything in between.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (set.rules.isEmpty()) {
                    Text("No rules yet. Record some with Auto Rec, or add a text rule below.")
                }
            }
            itemsIndexed(set.rules) { index, rule ->
                val isSelected = index in selected
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = {
                                if (selected.isNotEmpty()) {
                                    toggle(index)
                                } else {
                                    openIndex = if (openIndex == index) -1 else index
                                }
                            },
                            onLongClick = {
                                if (selected.isEmpty()) {
                                    selected = setOf(index)
                                    anchor = index
                                    openIndex = -1
                                } else {
                                    selectRange(index)
                                }
                            }
                        ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (selected.isNotEmpty()) {
                                Checkbox(checked = isSelected, onCheckedChange = { toggle(index) })
                            }
                            val isText = rule.kind == "text" || (rule.kind == "button" && rule.was == "text")
                            if (isText) {
                                Box(
                                    modifier = Modifier.size(56.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Aa", style = MaterialTheme.typography.titleLarge)
                                }
                            } else if (rule.target.isNotBlank()) {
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
                            } else {
                                Box(
                                    modifier = Modifier.size(56.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Tap", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            ) {
                                Text("${index + 1}. ${rule.label()}")
                                val detail = when (rule.kind) {
                                    "text" -> if (rule.exact) "whole word or line only" else "contains the text"
                                    "button" -> "does not look at the screen"
                                    else -> "match ${rule.threshold}%"
                                }
                                Text(
                                    "$detail - ${groupTag(rule)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (rule.kind == "button" && groupOf(rule, set.ordered) == 0) {
                                    Text(
                                        "In any order this presses again every cooldown. Put it in a sequence or raise the cooldown.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            if (selected.isEmpty()) {
                                TextButton(onClick = {
                                    openIndex = if (openIndex == index) -1 else index
                                }) { Text(if (openIndex == index) "Close" else "Edit") }
                            }
                        }
                        if (openIndex == index && selected.isEmpty()) {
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

        if (selected.isNotEmpty()) {
            Surface(tonalElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${validSelected().size} selected", style = MaterialTheme.typography.titleSmall)
                    if (notice.isNotEmpty()) {
                        Text(notice, style = MaterialTheme.typography.bodySmall)
                    }
                    if (showPriority) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NumberField(
                                "Priority 0-99 (bigger first)",
                                priorityText,
                                { priorityText = it },
                                Modifier.weight(1f)
                            )
                            Button(onClick = { applyPriority() }) { Text("Apply") }
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = { makeSequence() }) { Text("Sequence") }
                        OutlinedButton(onClick = { makeAnyOrder() }) { Text("Any order") }
                        OutlinedButton(onClick = { showPriority = !showPriority }) { Text("Priority") }
                        OutlinedButton(onClick = { makeTapOnly() }) { Text("Tap only") }
                        OutlinedButton(onClick = { restoreSelected() }) { Text("Restore") }
                        OutlinedButton(onClick = { deleteSelected() }) { Text("Delete") }
                        TextButton(onClick = {
                            selected = emptySet()
                            anchor = -1
                            showPriority = false
                            notice = ""
                        }) { Text("Done") }
                    }
                }
            }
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

        if (isButton) {
            Text("Tap only", style = MaterialTheme.typography.titleSmall)
            Text(
                "This rule does not look at the screen. It presses this spot every time its turn comes.",
                style = MaterialTheme.typography.bodySmall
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
                    style = MaterialTheme.typography.bodySmall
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

        Text("Priority and order", style = MaterialTheme.typography.titleSmall)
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
