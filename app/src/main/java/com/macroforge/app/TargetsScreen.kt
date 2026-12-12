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
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable
fun TargetsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Not started") }
    var shot by remember { mutableStateOf<Bitmap?>(null) }
    var boxW by remember { mutableStateOf(0) }
    var start by remember { mutableStateOf<Offset?>(null) }
    var end by remember { mutableStateOf<Offset?>(null) }
    var name by remember { mutableStateOf("") }
    var version by remember { mutableStateOf(0) }
    val targets = remember { mutableStateListOf<String>().apply { addAll(TargetStore.list(context)) } }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Targets",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text("Status: $status")
        Button(onClick = {
            val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                as MediaProjectionManager
            launcher.launch(manager.createScreenCaptureIntent())
        }) { Text("1. Start capture") }
        Button(onClick = {
            if (ScreenCaptureService.instance == null) {
                status = "Start capture first, then wait a second"
            } else {
                status = "Capturing in 5 seconds. Open the app you want now."
                mainHandler.postDelayed({
                    val bmp = ScreenCaptureService.instance?.capture()
                    if (bmp == null) {
                        status = "No frame yet. Try again"
                    } else {
                        shot = bmp
                        start = null
                        end = null
                        status = "Captured. Drag a box over the part to save."
                    }
                }, 5000)
            }
        }) { Text("2. Capture in 5s") }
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
                    .onSizeChanged { boxW = it.width }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                start = it
                                end = it
                            },
                            onDrag = { change, _ -> end = change.position }
                        )
                    }
            ) {
                Image(
                    bitmap = current.asImageBitmap(),
                    contentDescription = "Captured screen",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )
                val s = start
                val e = end
                if (s != null && e != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            color = Color.Red,
                            topLeft = Offset(minOf(s.x, e.x), minOf(s.y, e.y)),
                            size = Size(abs(e.x - s.x), abs(e.y - s.y)),
                            style = Stroke(width = 4f)
                        )
                    }
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Target name (letters and numbers)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(onClick = {
                val bmp = shot
                val s = start
                val e = end
                val clean = name.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
                if (bmp == null || s == null || e == null) {
                    status = "Capture and drag a box first"
                } else if (clean.isEmpty()) {
                    status = "Enter a name first"
                } else if (boxW <= 0) {
                    status = "Try again"
                } else {
                    val scale = bmp.width.toFloat() / boxW
                    val x1 = (minOf(s.x, e.x) * scale).toInt().coerceIn(0, bmp.width - 1)
                    val y1 = (minOf(s.y, e.y) * scale).toInt().coerceIn(0, bmp.height - 1)
                    val x2 = (maxOf(s.x, e.x) * scale).toInt().coerceIn(1, bmp.width)
                    val y2 = (maxOf(s.y, e.y) * scale).toInt().coerceIn(1, bmp.height)
                    if (x2 - x1 < 20 || y2 - y1 < 20) {
                        status = "Box is too small. Drag a bigger box."
                    } else {
                        val crop = Bitmap.createBitmap(bmp, x1, y1, x2 - x1, y2 - y1)
                        TargetStore.save(context, clean, crop)
                        if (!targets.contains(clean)) targets.add(clean)
                        version += 1
                        status = "Saved '$clean' (${crop.width} x ${crop.height})"
                    }
                }
            }) { Text("Save box as target") }
        }

        Text("Saved targets (${targets.size})", style = MaterialTheme.typography.titleMedium)
        if (targets.isEmpty()) {
            Text("None yet.")
        }
        targets.forEach { t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val thumb = remember(t, version) { TargetStore.load(context, t) }
                if (thumb != null) {
                    Image(
                        bitmap = thumb.asImageBitmap(),
                        contentDescription = t,
                        modifier = Modifier
                            .height(48.dp)
                            .widthIn(max = 120.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                Text(t, modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp))
                TextButton(onClick = {
                    TargetStore.delete(context, t)
                    targets.remove(t)
                    version += 1
                }) { Text("Delete") }
            }
        }
    }
}
