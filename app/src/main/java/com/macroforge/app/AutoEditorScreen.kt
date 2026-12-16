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
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)
        ) {
            item { ScreenHeader("Edit Auto set", "Hold a rule to select several", onBack) }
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
                SectionCard("Default order") {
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
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                SectionCard("Speed") {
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
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                Column {
                    Text("Rules (${set.rules.size})", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Hold a rule to select it. Tap others to add them, or hold another one to select everything in between.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (set.rules.isEmpty()) {
                        Text("No rules yet. Record some with Auto Rec, or add a text rule below.")
                    }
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
                            MaterialTheme.colorScheme.surfaceContainerLow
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
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            Spacer(Modifier.height(8.dp))
                            RuleEditor(rule) { updated -> updateRule(index, updated) }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { move(index, -1) }) { Text("Up") }
                                TextButton(onClick = { move(index, 1) }) { Text("Down") }
                                TextButton(
                                    onClick = { remove(index) },
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    )
                                ) { Text("Delete") }
                            }
                        }
                    }
                }
            }
            item {
                SectionCard("Add a text rule") {
                    Text(
                        "Type the words to watch for. It taps them when they appear. " +
                            "You can change where it taps in Edit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newText,
                        onValueChange = { newText = it },
                        label = { Text("Text to watch for") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = { addTextRule() }) { Text("Add text rule") }
                }
            }
        }

        if (selected.isNotEmpty()) {
            Surface(tonalElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                        OutlinedButton(onClick = {
                            selected = set.rules.indices.toSet()
                        }) { Text("All") }
                        OutlinedButton(
                            onClick = { deleteSelected() },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) { Text("Delete") }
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
