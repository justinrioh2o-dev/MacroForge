package com.macroforge.app

import android.graphics.Bitmap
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
import kotlinx.coroutines.delay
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
    var captureOn by remember { mutableStateOf(ScreenCaptureService.instance != null) }
    var confirmClean by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<String?>(null) }
    val targets = remember {
        mutableStateListOf<String>().apply { addAll(TargetStore.list(context)) }
    }
    val startCapture = rememberCaptureStarter { status = it }

    LaunchedEffect(Unit) {
        while (true) {
            captureOn = ScreenCaptureService.instance != null
            delay(500)
        }
    }

    fun usedNames(): Set<String> {
        val used = mutableSetOf<String>()
        AutoStore.load(context).forEach { s ->
            s.rules.forEach { if (it.target.isNotBlank()) used.add(it.target) }
        }
        MacroStore.load(context).forEach { m ->
            m.steps.forEach { if (it.target.isNotBlank()) used.add(it.target) }
        }
        return used
    }

    fun saveBox() {
        val bmp = shot
        val s = start
        val e = end
        val clean = name.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        if (bmp == null || s == null || e == null) {
            status = "Capture and drag a box first"
            return
        }
        if (clean.isEmpty()) {
            status = "Enter a name first"
            return
        }
        if (boxW <= 0) {
            status = "Try again"
            return
        }
        val scale = bmp.width.toFloat() / boxW
        val x1 = (minOf(s.x, e.x) * scale).toInt().coerceIn(0, bmp.width - 1)
        val y1 = (minOf(s.y, e.y) * scale).toInt().coerceIn(0, bmp.height - 1)
        val x2 = (maxOf(s.x, e.x) * scale).toInt().coerceIn(1, bmp.width)
        val y2 = (maxOf(s.y, e.y) * scale).toInt().coerceIn(1, bmp.height)
        if (x2 - x1 < 20 || y2 - y1 < 20) {
            status = "Box is too small. Drag a bigger box."
            return
        }
        val crop = Bitmap.createBitmap(bmp, x1, y1, x2 - x1, y2 - y1)
        TargetStore.save(context, clean, crop)
        if (!targets.contains(clean)) targets.add(clean)
        version += 1
        status = "Saved '$clean' (${crop.width} x ${crop.height})"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader("Targets", "Pictures that Auto can look for", onBack)

        SectionCard("Take a screenshot") {
            Text("Screen capture: ${if (captureOn) "ON" else "OFF"}")
            StatusBanner(status)
            OutlinedButton(onClick = startCapture) { Text("1. Start screen capture") }
            Button(onClick = {
                if (ScreenCaptureService.instance == null) {
                    status = "Start screen capture first, then wait a second"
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
        }

        val current = shot
        if (current != null) {
            SectionCard("Draw a box around it") {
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
                Button(onClick = { saveBox() }) { Text("Save box as target") }
            }
        }

        SectionCard("Saved targets (${targets.size})") {
            val used = remember(version, targets.size) { usedNames() }
            if (targets.isEmpty()) {
                Text("None yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                .widthIn(max = 96.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                    ) {
                        Text(t, style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (t in used) "Used by a rule" else "Not used",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { toDelete = t },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) { Text("Delete") }
                }
            }
            if (targets.isNotEmpty()) {
                OutlinedButton(onClick = { confirmClean = true }) {
                    Text("Remove unused pictures")
                }
            }
        }
    }

    val pending = toDelete
    if (pending != null) {
        ConfirmDialog(
            title = "Delete '$pending'?",
            text = "Rules that use this picture will stop finding it.",
            confirmLabel = "Delete",
            onConfirm = {
                TargetStore.delete(context, pending)
                targets.remove(pending)
                version += 1
                toDelete = null
            },
            onDismiss = { toDelete = null }
        )
    }
    if (confirmClean) {
        ConfirmDialog(
            title = "Remove unused pictures?",
            text = "Pictures that no Auto rule or macro uses will be deleted.",
            confirmLabel = "Remove",
            onConfirm = {
                val used = usedNames()
                val unused = targets.filter { it !in used }
                unused.forEach {
                    TargetStore.delete(context, it)
                    targets.remove(it)
                }
                version += 1
                status = "Removed ${unused.size} unused pictures"
                confirmClean = false
            },
            onDismiss = { confirmClean = false }
        )
    }
}
