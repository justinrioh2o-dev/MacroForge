package com.macroforge.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    onOpenText: () -> Unit = {}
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
            Text("My Macros", style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onOpenTest) { Text("Tap test") }
                TextButton(onClick = onOpenTargets) { Text("Targets") }
                TextButton(onClick = onOpenFind) { Text("Find") }
                TextButton(onClick = onOpenText) { Text("Text") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onTogglePanel) {
                    Text(if (panelVisible) "Hide floating panel" else "Show floating panel")
                }
                OutlinedButton(onClick = onOpenAuto) { Text("Auto sets") }
            }
            if (message.isNotEmpty()) {
                Text(message, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(8.dp))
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
                                    Text(
                                        if (macro.id == floatingId) {
                                            "${macro.steps.size} steps - on panel"
                                        } else {
                                            "${macro.steps.size} steps"
                                        }
                                    )
                                }
                                TextButton(onClick = { onSelectFloating(macro) }) {
                                    Text("Panel")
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
