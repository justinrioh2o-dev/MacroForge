package com.macroforge.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun TapTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    var taps by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("Ready") }
    var xText by remember { mutableStateOf((metrics.widthPixels / 2).toString()) }
    var yText by remember { mutableStateOf((metrics.heightPixels * 78 / 100).toString()) }
    var timesText by remember { mutableStateOf("5") }
    var intervalText by remember { mutableStateOf("1000") }
    var serviceOn by remember { mutableStateOf(MacroAccessibilityService.instance != null) }

    LaunchedEffect(Unit) {
        while (true) {
            serviceOn = MacroAccessibilityService.instance != null
            delay(500)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.TopStart),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ScreenHeader("Tap test", "Checks that taps reach the screen", onBack)
            SectionCard("") {
                Text("Accessibility service: ${if (serviceOn) "ON" else "OFF"}")
                StatusBanner(status)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("X", xText, { xText = it }, Modifier.weight(1f))
                    NumberField("Y", yText, { yText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Taps (max 30)", timesText, { timesText = it }, Modifier.weight(1f))
                    NumberField("Pause ms (min 500)", intervalText, { intervalText = it }, Modifier.weight(1f))
                }
                Button(onClick = {
                    val service = MacroAccessibilityService.instance
                    val x = xText.toFloatOrNull()
                    val y = yText.toFloatOrNull()
                    val times = (timesText.toIntOrNull() ?: 1).coerceIn(1, 30)
                    val interval = (intervalText.toLongOrNull() ?: 1000L).coerceAtLeast(500L)
                    if (service == null) {
                        status = "Service is off"
                    } else if (x == null || y == null) {
                        status = "Enter valid X and Y"
                    } else {
                        status = "Starting in 5 seconds..."
                        mainHandler.postDelayed({
                            runTapSequence(service, x, y, times, interval) { status = it }
                        }, 5000)
                    }
                }) { Text("Start in 5s") }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
                .size(160.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable { taps++ },
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Target\nTaps: $taps",
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}
