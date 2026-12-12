package com.macroforge.app

import org.opencv.android.OpenCVLoader

object Vision {
    fun init(): Boolean {
        return try {
            OpenCVLoader.initLocal()
        } catch (e: Throwable) {
            false
        }
    }
}
