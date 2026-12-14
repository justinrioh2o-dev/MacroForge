package com.macroforge.app

import android.graphics.Bitmap
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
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
    // scale below 1.0 searches a smaller copy of the screen, which is faster.
    fun find(screen: Bitmap, target: Bitmap, scale: Double = 1.0): Match? {
        if (!init()) throw IllegalStateException("OpenCV did not load")
        if (target.width > screen.width || target.height > screen.height) return null
        val screenMat = Mat()
        val targetMat = Mat()
        val screenGray = Mat()
        val targetGray = Mat()
        val screenUse = Mat()
        val targetUse = Mat()
        val result = Mat()
        try {
            Utils.bitmapToMat(screen, screenMat)
            Utils.bitmapToMat(target, targetMat)
            Imgproc.cvtColor(screenMat, screenGray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.cvtColor(targetMat, targetGray, Imgproc.COLOR_RGBA2GRAY)
            val s = if (scale >= 0.1 && scale < 0.99) scale else 1.0
            if (s < 1.0) {
                Imgproc.resize(screenGray, screenUse, Size(), s, s, Imgproc.INTER_AREA)
                Imgproc.resize(targetGray, targetUse, Size(), s, s, Imgproc.INTER_AREA)
            } else {
                screenGray.copyTo(screenUse)
                targetGray.copyTo(targetUse)
            }
            if (targetUse.cols() < 4 || targetUse.rows() < 4) return null
            if (targetUse.cols() > screenUse.cols() || targetUse.rows() > screenUse.rows()) return null
            Imgproc.matchTemplate(screenUse, targetUse, result, Imgproc.TM_CCOEFF_NORMED)
            val mm = Core.minMaxLoc(result)
            val score = if (mm.maxVal.isNaN()) 0.0 else mm.maxVal
            val cx = ((mm.maxLoc.x + targetUse.cols() / 2.0) / s).toInt()
            val cy = ((mm.maxLoc.y + targetUse.rows() / 2.0) / s).toInt()
            return Match(cx, cy, score, target.width, target.height)
        } finally {
            screenMat.release()
            targetMat.release()
            screenGray.release()
            targetGray.release()
            screenUse.release()
            targetUse.release()
            result.release()
        }
    }
}
