package com.macroforge.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun CaptureTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Not started") }
    var shot by remember { mutableStateOf<Bitmap?>(null) }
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Capture test",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text("OpenCV: ${if (cvReady) "ready" else "failed to load"}")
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
                status = "Capturing in 5 seconds..."
                mainHandler.postDelayed({
                    val bmp = ScreenCaptureService.instance?.capture()
                    if (bmp == null) {
                        status = "No frame yet. Try again"
                    } else {
                        shot = bmp
                        status = "Captured ${bmp.width} x ${bmp.height}"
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
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = "Captured screen",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp),
                contentScale = ContentScale.Fit
            )
        }
    }
}
