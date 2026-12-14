package com.macroforge.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager

class ScreenCaptureService : Service() {

    companion object {
        var instance: ScreenCaptureService? = null
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        private const val CHANNEL_ID = "capture"
    }

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var lastFrame: Bitmap? = null
    private var dpi = 320
    var width = 0
    var height = 0

    override fun onBind(intent: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    private fun realMetrics(): DisplayMetrics {
        val metrics = DisplayMetrics()
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager.defaultDisplay.getRealMetrics(metrics)
        return metrics
    }

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()

        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        val data = intent?.getParcelableExtra<Intent>(EXTRA_DATA)
        if (data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = manager.getMediaProjection(code, data)
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                release()
            }
        }, Handler(Looper.getMainLooper()))

        val metrics = realMetrics()
        width = metrics.widthPixels
        height = metrics.heightPixels
        dpi = metrics.densityDpi

        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader = imageReader
        display = mp.createVirtualDisplay(
            "MacroForgeCapture",
            width,
            height,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.surface,
            null,
            null
        )
        projection = mp
        instance = this
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Screen capture", NotificationManager.IMPORTANCE_LOW)
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("MacroForge")
            .setContentText("Screen capture is running")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, notification)
        }
    }

    // When the phone is turned sideways (or back), the capture is resized to match.
    private fun refreshSize() {
        val vd = display ?: return
        val metrics = realMetrics()
        if (metrics.widthPixels == width && metrics.heightPixels == height) return
        width = metrics.widthPixels
        height = metrics.heightPixels
        val newReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        vd.resize(width, height, dpi)
        vd.surface = newReader.surface
        reader?.close()
        reader = newReader
        lastFrame = null
    }

    @Synchronized
    fun capture(): Bitmap? {
        try {
            refreshSize()
        } catch (e: Exception) {
        }
        val image = reader?.acquireLatestImage()
        if (image != null) {
            try {
                val iw = image.width
                val ih = image.height
                val plane = image.planes[0]
                val rowPadding = plane.rowStride - plane.pixelStride * iw
                val padded = Bitmap.createBitmap(
                    iw + rowPadding / plane.pixelStride,
                    ih,
                    Bitmap.Config.ARGB_8888
                )
                padded.copyPixelsFromBuffer(plane.buffer)
                lastFrame = Bitmap.createBitmap(padded, 0, 0, iw, ih)
            } finally {
                image.close()
            }
        }
        return lastFrame
    }

    @Synchronized
    fun release() {
        val p = projection
        projection = null
        display?.release()
        display = null
        reader?.close()
        reader = null
        lastFrame = null
        instance = null
        p?.stop()
        stopSelf()
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }
}
