package com.macroforge.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

@Composable
fun AutoSetsScreen(
    sets: List<AutoSet>,
    activeId: Long,
    onOpen: (AutoSet) -> Unit,
    onUse: (AutoSet) -> Unit,
    onDelete: (AutoSet) -> Unit,
    onBack: () -> Unit
) {
    var toDelete by remember { mutableStateOf<AutoSet?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        ScreenHeader("Auto sets", "Rules that watch the screen and act on their own", onBack)
        Spacer(Modifier.height(12.dp))
        if (sets.isEmpty()) {
            SectionCard("No Auto sets yet") {
                Text(
                    "Open the floating panel and use Auto Rec. Tap a picture or some text, and it becomes a rule.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(sets, key = { it.id }) { set ->
                    val pictures = set.rules.count { it.kind == "image" }
                    val texts = set.rules.count { it.kind == "text" }
                    val taps = set.rules.count { it.kind == "button" }
                    val active = set.id == activeId
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onOpen(set) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(set.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${set.rules.size} rules: $pictures pictures, $texts text, $taps tap only",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                if (set.ordered) "Default: in order" else "Default: any order",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (active) {
                                    Button(onClick = { }, enabled = false) { Text("In use") }
                                } else {
                                    FilledTonalButton(onClick = { onUse(set) }) {
                                        Text("Use this one")
                                    }
                                }
                                TextButton(onClick = { onOpen(set) }) { Text("Edit") }
                                TextButton(
                                    onClick = { toDelete = set },
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    )
                                ) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }

    val pending = toDelete
    if (pending != null) {
        ConfirmDialog(
            title = "Delete '${pending.name}'?",
            text = "This removes the set and all of its rules. The saved pictures stay in Targets.",
            confirmLabel = "Delete",
            onConfirm = {
                onDelete(pending)
                toDelete = null
            },
            onDismiss = { toDelete = null }
        )
    }
}
