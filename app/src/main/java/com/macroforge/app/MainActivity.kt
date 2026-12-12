package com.macroforge.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

data class Macro(val name: String, val steps: Int)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                DashboardScreen()
            }
        }
    }
}

@Composable
fun DashboardScreen() {
    val macros = remember { mutableStateListOf<Macro>() }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = {
                macros.add(Macro("Macro ${macros.size + 1}", 0))
            }) {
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
            Spacer(Modifier.height(16.dp))
            if (macros.isEmpty()) {
                Text("No macros yet. Tap + to add one.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(macros) { macro ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(macro.name, style = MaterialTheme.typography.titleMedium)
                                Text("${macro.steps} steps")
                            }
                        }
                    }
                }
            }
        }
    }
}
