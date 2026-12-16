package com.macroforge.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun DashboardScreen(
    macros: List<Macro>,
    floatingId: Long,
    panelVisible: Boolean,
    message: String,
    onAdd: () -> Unit,
    onDelete: (Macro) -> Unit,
    onOpen: (Macro) -> Unit,
    onOpenTest: () -> Unit,
    onOpenTargets: () -> Unit,
    onOpenFind: () -> Unit,
    onSelectFloating: (Macro) -> Unit,
    onTogglePanel: () -> Unit,
    onOpenAuto: () -> Unit = {},
    onOpenText: () -> Unit = {},
    serviceOn: Boolean = false,
    captureOn: Boolean = false
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd) { Text("+  New macro") }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text("MacroForge", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Find it, tap it, repeat it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Accessibility", serviceOn)
                    Pill("Screen capture", captureOn)
                }
            }
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Floating panel",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "A small bubble that stays over any app. Tap it for Play, Stop, Rec and Auto.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Button(onClick = onTogglePanel) {
                            Text(if (panelVisible) "Hide floating panel" else "Show floating panel")
                        }
                        if (message.isNotEmpty()) {
                            Text(
                                message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
            item {
                Text("Tools", style = MaterialTheme.typography.titleLarge)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolTile("Auto sets", "Rules that watch the screen", onOpenAuto, Modifier.weight(1f))
                    ToolTile("Targets", "Saved pictures", onOpenTargets, Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolTile("Find image", "Test a picture", onOpenFind, Modifier.weight(1f))
                    ToolTile("Find text", "Test reading text", onOpenText, Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolTile("Tap test", "Test taps and swipes", onOpenTest, Modifier.weight(1f))
                    Spacer(Modifier.weight(1f))
                }
            }
            item {
                Text("Macros", style = MaterialTheme.typography.titleLarge)
            }
            if (macros.isEmpty()) {
                item {
                    Text(
                        "No macros yet. Tap New macro, or record one from the floating panel.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(macros, key = { it.id }) { macro ->
                    MacroCard(
                        macro = macro,
                        onPanel = macro.id == floatingId,
                        onOpen = { onOpen(macro) },
                        onSelect = { onSelectFloating(macro) },
                        onDelete = { onDelete(macro) }
                    )
                }
            }
        }
    }
}

@Composable
private fun Pill(label: String, on: Boolean) {
    val dot = if (on) Color(0xFF2E7D32) else Color(0xFFC62828)
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dot, CircleShape)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "$label ${if (on) "on" else "off"}",
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun ToolTile(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MacroCard(
    macro: Macro,
    onPanel: Boolean,
    onOpen: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(macro.name, style = MaterialTheme.typography.titleMedium)
                val loops = if (macro.repeat == 1) "" else
                    if (macro.repeat == 0) " - loops until Stop" else " - x${macro.repeat}"
                Text(
                    "${macro.steps.size} steps$loops",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (onPanel) {
                    Text(
                        "On the floating panel",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            FilledTonalButton(
                onClick = onSelect,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) { Text("Panel") }
            TextButton(onClick = onDelete) { Text("Delete") }
        }
    }
}
