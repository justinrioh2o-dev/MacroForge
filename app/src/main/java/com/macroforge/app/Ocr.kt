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
    // exact = true only accepts a word or line that equals the text.
    fun find(result: OcrResult, query: String, exact: Boolean = false): TextHit? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null
        val oneWord = !q.contains(" ")
        if (oneWord) {
            result.words.firstOrNull { it.text.lowercase() == q }?.let { return it }
        }
        result.lines.firstOrNull { it.text.lowercase() == q }?.let { return it }
        if (exact) return null
        if (oneWord) {
            result.words.firstOrNull { it.text.lowercase().contains(q) }?.let { return it }
        }
        result.lines.firstOrNull { it.text.lowercase().contains(q) }?.let { return it }
        return null
    }

    // The text under a screen point. Short lines (like buttons) are returned whole,
    // long lines return just the word that was tapped.
    fun at(result: OcrResult, x: Int, y: Int): TextHit? {
        val pad = 12
        fun hits(h: TextHit): Boolean =
            x >= h.box.left - pad && x <= h.box.right + pad &&
                y >= h.box.top - pad && y <= h.box.bottom + pad
        val line = result.lines.firstOrNull { hits(it) }
        if (line != null && line.text.trim().length <= 24) return line
        val word = result.words.firstOrNull { hits(it) }
        if (word != null) return word
        return line
    }
}
