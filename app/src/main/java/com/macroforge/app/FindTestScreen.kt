package com.macroforge.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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

@Composable
fun FindTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Not started") }
    var shot by remember { mutableStateOf<Bitmap?>(null) }
    var match by remember { mutableStateOf<Match?>(null) }
    var found by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    var thresholdText by remember { mutableStateOf("85") }
    val targets = remember { TargetStore.list(context) }
    val cvReady = remember { Vision.init() }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val intent = Intent(context, ScreenCaptureService::class.java)
                .putExtra(ScreenCaptureService.EXTRA_CODE, result.resultCode)
                .putExtra(ScreenCaptureService.EXTRA_DATA, data)
            context.startForegroundService(intent)
            status = "Permission granted. Capture is starting..."
        } else {
            status = "Permission denied"
        }
    }

    fun runFind(tapIt: Boolean) {
        val name = selected
        if (name == null) {
            status = "Pick a target first"
            return
        }
        if (ScreenCaptureService.instance == null) {
            status = "Start capture first"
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
                        val m = Vision.find(bmp, target)
                        mainHandler.post {
                            match = m
                            if (m == null) {
                                found = false
                                status = "Target is bigger than the screen"
                            } else if (m.score >= threshold) {
                                found = true
                                status = "Found at (${m.x}, ${m.y}), score ${"%.2f".format(m.score)}"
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Find test",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text("OpenCV: ${if (cvReady) "ready" else "failed to load"}")
        Text("Status: $status")

        Text("Choose a target", style = MaterialTheme.typography.titleMedium)
        if (targets.isEmpty()) {
            Text("No targets yet. Save one in Targets first.")
        }
        targets.forEach { t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = selected == t, onClick = { selected = t })
                Text(t)
            }
        }
        NumberField(
            "Match threshold % (50-100)",
            thresholdText,
            { thresholdText = it },
            Modifier.fillMaxWidth()
        )

        Button(onClick = {
            val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                as MediaProjectionManager
            launcher.launch(manager.createScreenCaptureIntent())
        }) { Text("1. Start capture") }
        Button(onClick = { runFind(false) }) { Text("2. Find in 5s") }
        Button(onClick = { runFind(true) }) { Text("3. Find and tap in 5s") }
        OutlinedButton(onClick = {
            ScreenCaptureService.instance?.release()
            status = "Capture stopped"
        }) { Text("Stop capture") }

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
