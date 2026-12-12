package com.macroforge.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream

object TargetStore {
    private fun dir(context: Context): File =
        File(context.filesDir, "targets").apply { mkdirs() }

    fun list(context: Context): List<String> =
        dir(context).listFiles { f -> f.extension == "png" }
            ?.map { it.nameWithoutExtension }
            ?.sorted()
            ?: emptyList()

    fun save(context: Context, name: String, bitmap: Bitmap) {
        FileOutputStream(File(dir(context), "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    fun load(context: Context, name: String): Bitmap? =
        BitmapFactory.decodeFile(File(dir(context), "$name.png").path)

    fun delete(context: Context, name: String) {
        File(dir(context), "$name.png").delete()
    }
}
