package com.macroforge.app

import android.graphics.Bitmap
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

data class Match(val x: Int, val y: Int, val score: Double, val w: Int, val h: Int)

object Vision {
    fun init(): Boolean {
        return try {
            OpenCVLoader.initLocal()
        } catch (e: Throwable) {
            false
        }
    }

    // Returns the best match: x, y are the CENTER of the found area.
    fun find(screen: Bitmap, target: Bitmap): Match? {
        if (!init()) throw IllegalStateException("OpenCV did not load")
        if (target.width > screen.width || target.height > screen.height) return null
        val screenMat = Mat()
        val targetMat = Mat()
        val screenGray = Mat()
        val targetGray = Mat()
        val result = Mat()
        try {
            Utils.bitmapToMat(screen, screenMat)
            Utils.bitmapToMat(target, targetMat)
            Imgproc.cvtColor(screenMat, screenGray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.cvtColor(targetMat, targetGray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.matchTemplate(screenGray, targetGray, result, Imgproc.TM_CCOEFF_NORMED)
            val mm = Core.minMaxLoc(result)
            val score = if (mm.maxVal.isNaN()) 0.0 else mm.maxVal
            return Match(
                mm.maxLoc.x.toInt() + target.width / 2,
                mm.maxLoc.y.toInt() + target.height / 2,
                score,
                target.width,
                target.height
            )
        } finally {
            screenMat.release()
            targetMat.release()
            screenGray.release()
            targetGray.release()
            result.release()
        }
    }
}
