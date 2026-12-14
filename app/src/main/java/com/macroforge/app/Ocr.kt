package com.macroforge.app

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

data class TextHit(val text: String, val box: Rect)

data class OcrResult(val lines: List<TextHit>, val words: List<TextHit>)

object Ocr {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    // Blocking. Call it from a background thread, never the main thread.
    fun read(bitmap: Bitmap): OcrResult {
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = Tasks.await(recognizer.process(image))
        val lines = mutableListOf<TextHit>()
        val words = mutableListOf<TextHit>()
        for (block in result.textBlocks) {
            for (line in block.lines) {
                val lineBox = line.boundingBox
                if (lineBox != null) lines.add(TextHit(line.text, lineBox))
                for (element in line.elements) {
                    val box = element.boundingBox
                    if (box != null) words.add(TextHit(element.text, box))
                }
            }
        }
        return OcrResult(lines, words)
    }

    // Finds the best match for the text you typed (not case sensitive).
    fun find(result: OcrResult, query: String): TextHit? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null
        val oneWord = !q.contains(" ")
        if (oneWord) {
            result.words.firstOrNull { it.text.lowercase() == q }?.let { return it }
        }
        result.lines.firstOrNull { it.text.lowercase() == q }?.let { return it }
        if (oneWord) {
            result.words.firstOrNull { it.text.lowercase().contains(q) }?.let { return it }
        }
        result.lines.firstOrNull { it.text.lowercase().contains(q) }?.let { return it }
        return null
    }
}
