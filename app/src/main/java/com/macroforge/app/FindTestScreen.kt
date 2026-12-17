package com.macroforge.app

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun FindTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Not started") }
    var shot by remember { mutableStateOf<Bitmap?>(null) }
    var match by remember { mutableStateOf<Match?>(null) }
    var found by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    var thresholdText by remember { mutableStateOf("85") }
    var captureOn by remember { mutableStateOf(ScreenCaptureService.instance != null) }
    val targets = remember { TargetStore.list(context) }
    val cvReady = remember { Vision.init() }
    val startCapture = rememberCaptureStarter { status = it }

    LaunchedEffect(Unit) {
        while (true) {
            captureOn = ScreenCaptureService.instance != null
            delay(500)
        }
    }

    fun runFind(tapIt: Boolean) {
        val name = selected
        if (name == null) {
            status = "Pick a target first"
            return
        }
        if (ScreenCaptureService.instance == null) {
            status = "Start screen capture first"
            return
        }
        val target = TargetStore.load(context, name)
        if (target == null) {
            status = "Could not load the target"
            return
        }
        val threshold = (thresholdText.toIntOrNull() ?: 85).coerceIn(50, 100) / 100.0
        status = "Looking in 5 seconds. Switch to the app now."
        mainHandler.postDelayed({
            val bmp = ScreenCaptureService.instance?.capture()
            if (bmp == null) {
                status = "No frame yet. Try again"
            } else {
                shot = bmp
                status = "Searching..."
                Thread {
                    try {
                        val started = System.currentTimeMillis()
                        val m = Vision.find(bmp, target)
                        val ms = System.currentTimeMillis() - started
                        mainHandler.post {
                            match = m
                            if (m == null) {
                                found = false
                                status = "Target is bigger than the screen"
                            } else if (m.score >= threshold) {
                                found = true
                                status = "Found at (${m.x}, ${m.y}), score ${"%.2f".format(m.score)} in $ms ms"
                                if (tapIt) {
                                    val service = MacroAccessibilityService.instance
                                    if (service == null) {
                                        status += ". Accessibility is off, so no tap."
                                    } else {
                                        service.tap(m.x.toFloat(), m.y.toFloat())
                                        status += ". Tapped."
                                    }
                                }
                            } else {
                                found = false
                                status = "Not found. Best score ${"%.2f".format(m.score)} at (${m.x}, ${m.y})"
                            }
                        }
                    } catch (e: Throwable) {
                        mainHandler.post {
                            found = false
                            match = null
                            status = "Error: ${e.javaClass.simpleName} ${e.message ?: ""}"
                        }
                    }
                }.start()
            }
        }, 5000)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader("Find image", "Test whether a saved picture can be found", onBack)

        SectionCard("Status") {
            Text("OpenCV: ${if (cvReady) "ready" else "failed to load"}")
            Text("Screen capture: ${if (captureOn) "ON" else "OFF"}")
            StatusBanner(status)
        }

        SectionCard("Choose a target") {
            if (targets.isEmpty()) {
                Text("No targets yet. Save one in Targets first.")
            }
            targets.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selected == t, onClick = { selected = t })
                    val thumb = remember(t) { TargetStore.load(context, t) }
                    if (thumb != null) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = t,
                            modifier = Modifier
                                .height(40.dp)
                                .widthIn(max = 80.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text("  $t")
                }
            }
            NumberField(
                "Match threshold % (50-100)",
                thresholdText,
                { thresholdText = it },
                Modifier.fillMaxWidth()
            )
        }

        SectionCard("Run it") {
            OutlinedButton(onClick = startCapture) { Text("1. Start screen capture") }
            Button(onClick = { runFind(false) }) { Text("2. Find in 5s") }
            Button(onClick = { runFind(true) }) { Text("3. Find and tap in 5s") }
            OutlinedButton(onClick = {
                ScreenCaptureService.instance?.release()
                status = "Capture stopped"
            }) { Text("Stop capture") }
        }

        val current = shot
        if (current != null) {
            val ratio = current.width.toFloat() / current.height.toFloat()
            SectionCard("Result") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                ) {
                    Image(
                        bitmap = current.asImageBitmap(),
                        contentDescription = "Captured screen",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )
                    val m = match
                    if (m != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val sc = size.width / current.width
                            drawRect(
                                color = if (found) Color.Green else Color.Red,
                                topLeft = Offset((m.x - m.w / 2f) * sc, (m.y - m.h / 2f) * sc),
                                size = Size(m.w * sc, m.h * sc),
                                style = Stroke(width = 6f)
                            )
                        }
                    }
                }
            }
        }
    }
}
