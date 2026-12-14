package com.macroforge.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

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
    val autoSets = remember {
        mutableStateListOf<AutoSet>().apply { addAll(AutoStore.load(context)) }
    }
    var screen by remember { mutableStateOf("dashboard") }
    var editingId by remember { mutableStateOf(0L) }
    var editingAutoId by remember { mutableStateOf(0L) }
    var activeAutoId by remember { mutableStateOf(AutoStore.activeId(context)) }
    var floatingId by remember { mutableStateOf(FloatingPrefs.getId(context)) }
    var panelVisible by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val editing = macros.firstOrNull { it.id == editingId }
    val editingAuto = autoSets.firstOrNull { it.id == editingAutoId }

    LaunchedEffect(MacroBus.version) {
        macros.clear()
        macros.addAll(MacroStore.load(context))
        floatingId = FloatingPrefs.getId(context)
    }

    LaunchedEffect(screen, MacroBus.version) {
        autoSets.clear()
        autoSets.addAll(AutoStore.load(context))
        activeAutoId = AutoStore.activeId(context)
    }

    LaunchedEffect(Unit) {
        while (true) {
            panelVisible = MacroAccessibilityService.instance?.isPanelShown() == true
            delay(500)
        }
    }

    BackHandler(enabled = screen != "dashboard") {
        screen = if (screen == "autoedit") "autosets" else "dashboard"
    }

    if (screen == "test") {
        TapTestScreen(onBack = { screen = "dashboard" })
    } else if (screen == "targets") {
        TargetsScreen(onBack = { screen = "dashboard" })
    } else if (screen == "find") {
        FindTestScreen(onBack = { screen = "dashboard" })
    } else if (screen == "text") {
        TextTestScreen(onBack = { screen = "dashboard" })
    } else if (screen == "autosets") {
        AutoSetsScreen(
            sets = autoSets,
            activeId = activeAutoId,
            onOpen = { set ->
                editingAutoId = set.id
                screen = "autoedit"
            },
            onUse = { set ->
                AutoStore.setActive(context, set.id)
                activeAutoId = set.id
            },
            onDelete = { set ->
                autoSets.remove(set)
                AutoStore.save(context, autoSets)
                if (activeAutoId == set.id) {
                    val next = autoSets.firstOrNull()?.id ?: 0L
                    AutoStore.setActive(context, next)
                    activeAutoId = next
                }
            },
            onBack = { screen = "dashboard" }
        )
    } else if (screen == "autoedit" && editingAuto != null) {
        AutoEditorScreen(
            set = editingAuto,
            onChange = { updated ->
                val idx = autoSets.indexOfFirst { it.id == updated.id }
                if (idx >= 0) {
                    autoSets[idx] = updated
                    AutoStore.save(context, autoSets)
                }
            },
            onBack = { screen = "autosets" }
        )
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
            floatingId = floatingId,
            panelVisible = panelVisible,
            message = message,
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
            onOpenTargets = { screen = "targets" },
            onOpenFind = { screen = "find" },
            onSelectFloating = { macro ->
                FloatingPrefs.setId(context, macro.id)
                floatingId = macro.id
                message = "The floating panel will play '${macro.name}'"
            },
            onTogglePanel = {
                val service = MacroAccessibilityService.instance
                if (service == null) {
                    message = "Turn on the MacroForge accessibility service first"
                } else if (service.isPanelShown()) {
                    service.hidePanel()
                    panelVisible = false
                } else {
                    service.showPanel()
                    panelVisible = true
                    message = "Panel is showing. Press Home and open any app."
                }
            },
            onOpenAuto = { screen = "autosets" },
            onOpenText = { screen = "text" }
        )
    }
}
