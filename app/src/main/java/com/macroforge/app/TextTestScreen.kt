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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun TextTestScreen(onBack: () -> Unit) {
    var status by remember { mutableStateOf("Not started") }
    var shot by remember { mutableStateOf<Bitmap?>(null) }
    var lines by remember { mutableStateOf<List<TextHit>>(emptyList()) }
    var found by remember { mutableStateOf<TextHit?>(null) }
    var query by remember { mutableStateOf("") }
    var captureOn by remember { mutableStateOf(ScreenCaptureService.instance != null) }
    val startCapture = rememberCaptureStarter { status = it }

    LaunchedEffect(Unit) {
        while (true) {
            captureOn = ScreenCaptureService.instance != null
            delay(500)
        }
    }

    fun run(search: Boolean, tapIt: Boolean) {
        if (ScreenCaptureService.instance == null) {
            status = "Start screen capture first"
            return
        }
        val q = query.trim()
        if (search && q.isEmpty()) {
            status = "Type the text to find first"
            return
        }
        status = "Reading in 5 seconds. Switch to the app now."
        mainHandler.postDelayed({
            val bmp = ScreenCaptureService.instance?.capture()
            if (bmp == null) {
                status = "No frame yet. Try again"
            } else {
                shot = bmp
                found = null
                status = "Reading..."
                Thread {
                    try {
                        val started = System.currentTimeMillis()
                        val result = Ocr.read(bmp)
                        val ms = System.currentTimeMillis() - started
                        val hit = if (search) Ocr.find(result, q) else null
                        mainHandler.post {
                            lines = result.lines
                            found = hit
                            if (!search) {
                                status = "Read ${result.lines.size} lines in $ms ms"
                            } else if (hit == null) {
                                status = "'$q' not found (${result.lines.size} lines read in $ms ms)"
                            } else {
                                val cx = hit.box.centerX()
                                val cy = hit.box.centerY()
                                status = "Found '${hit.text}' at ($cx, $cy) in $ms ms"
                                if (tapIt) {
                                    val service = MacroAccessibilityService.instance
                                    if (service == null) {
                                        status += ". Accessibility is off, so no tap."
                                    } else {
                                        service.tap(cx.toFloat(), cy.toFloat())
                                        status += ". Tapped."
                                    }
                                }
                            }
                        }
                    } catch (e: Throwable) {
                        mainHandler.post {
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Text test",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text("Screen capture: ${if (captureOn) "ON" else "OFF"}")
        Text("Status: $status")
        OutlinedButton(onClick = startCapture) { Text("1. Start screen capture") }
        Button(onClick = { run(false, false) }) { Text("2. Read screen in 5s") }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Text to find (words or numbers)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { run(true, false) }) { Text("3. Find text in 5s") }
        Button(onClick = { run(true, true) }) { Text("4. Find text and tap in 5s") }

        val current = shot
        if (current != null) {
            val ratio = current.width.toFloat() / current.height.toFloat()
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
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val sc = size.width / current.width
                    lines.forEach { h ->
                        drawRect(
                            color = Color(0xFF3F51B5),
                            topLeft = Offset(h.box.left * sc, h.box.top * sc),
                            size = Size(h.box.width() * sc, h.box.height() * sc),
                            style = Stroke(width = 2f)
                        )
                    }
                    val f = found
                    if (f != null) {
                        drawRect(
                            color = Color.Green,
                            topLeft = Offset(f.box.left * sc, f.box.top * sc),
                            size = Size(f.box.width() * sc, f.box.height() * sc),
                            style = Stroke(width = 6f)
                        )
                    }
                }
            }
            Text("Text it read (${lines.size} lines)", style = MaterialTheme.typography.titleMedium)
            lines.take(60).forEach { Text("- ${it.text}") }
        }
    }
}
