package com.fitcounter.ai

import android.graphics.Bitmap
import com.fitcounter.logic.OcrLine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/**
 * OCR etykiety: Google ML Kit Text Recognition (model łaciński, ok. 4 MB, wbudowany w aplikację,
 * działa w pełni offline i uruchamia się tylko na żądanie – nie zużywa baterii w tle).
 */
object LabelOcr {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    data class Result(val lines: List<OcrLine>, val rawText: String)

    suspend fun recognize(bitmap: Bitmap): Result {
        val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        val lines = text.textBlocks.flatMap { block ->
            block.lines.mapNotNull { line ->
                val b = line.boundingBox ?: return@mapNotNull null
                OcrLine(line.text, b.left, b.top, b.right, b.bottom)
            }
        }
        return Result(lines, text.text)
    }
}
