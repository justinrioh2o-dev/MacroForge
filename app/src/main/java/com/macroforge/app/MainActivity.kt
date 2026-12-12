package com.macroforge.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                AppRoot()
            }
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val macros = remember {
        mutableStateListOf<Macro>().apply { addAll(MacroStore.load(context)) }
    }
    var screen by remember { mutableStateOf("dashboard") }
    var editingId by remember { mutableStateOf(0L) }
    val editing = macros.firstOrNull { it.id == editingId }

    BackHandler(enabled = screen != "dashboard") { screen = "dashboard" }

    if (screen == "test") {
        TapTestScreen(onBack = { screen = "dashboard" })
    } else if (screen == "capture") {
        CaptureTestScreen(onBack = { screen = "dashboard" })
    } else if (screen == "targets") {
        TargetsScreen(onBack = { screen = "dashboard" })
    } else if (screen == "edit" && editing != null) {
        MacroEditorScreen(
            macro = editing,
            onChange = { updated ->
                val idx = macros.indexOfFirst { it.id == updated.id }
                if (idx >= 0) {
                    macros[idx] = updated
                    MacroStore.save(context, macros)
                }
            },
            onBack = { screen = "dashboard" }
        )
    } else {
        DashboardScreen(
            macros = macros,
            onAdd = {
                macros.add(Macro(System.currentTimeMillis(), "Macro ${macros.size + 1}", emptyList()))
                MacroStore.save(context, macros)
            },
            onDelete = { macro ->
                macros.remove(macro)
                MacroStore.save(context, macros)
            },
            onOpen = { macro ->
                editingId = macro.id
                screen = "edit"
            },
            onOpenTest = { screen = "test" },
            onOpenCapture = { screen = "capture" },
            onOpenTargets = { screen = "targets" }
        )
    }
}
