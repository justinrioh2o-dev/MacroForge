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
fun AutoSetsScreen(
    sets: List<AutoSet>,
    activeId: Long,
    onOpen: (AutoSet) -> Unit,
    onUse: (AutoSet) -> Unit,
    onDelete: (AutoSet) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Auto sets",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text("Record one with Pic Rec on the floating panel. Tap a set to edit it.")
        Spacer(Modifier.height(8.dp))
        if (sets.isEmpty()) {
            Text("No Auto sets yet.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sets, key = { it.id }) { set ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(set) }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(set.name, style = MaterialTheme.typography.titleMedium)
                                val mode = if (set.ordered) "in order" else "any order"
                                val tag = if (set.id == activeId) " - active" else ""
                                Text("${set.rules.size} pictures - $mode$tag")
                            }
                            TextButton(onClick = { onUse(set) }) { Text("Use") }
                            TextButton(onClick = { onDelete(set) }) { Text("Delete") }
                        }
                    }
                }
            }
        }
    }
}
