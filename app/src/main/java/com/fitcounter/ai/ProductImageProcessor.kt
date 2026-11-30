package com.fitcounter.ai

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Zdjęcie produktu:
 * 1. ML Kit Subject Segmentation (lokalny model ~200 KB pobierany przez Usługi Google Play) wycina produkt z tła.
 * 2. Lekkie "upiększenie" klasycznymi filtrami: kadrowanie do produktu, lepszy kontrast i nasycenie,
 *    miękki cień. Bez modelu generatywnego – produkt wygląda tak samo, a telefon nie grzeje się.
 */
object ProductImageProcessor {

    data class Result(val bitmap: Bitmap, val backgroundRemoved: Boolean, val message: String?)

    suspend fun process(input: Bitmap): Result {
        val cutout: Bitmap? = try {
            val options = SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
            val segmenter = SubjectSegmentation.getClient(options)
            try {
                segmenter.process(InputImage.fromBitmap(input, 0)).await().foregroundBitmap
            } finally {
                segmenter.close()
            }
        } catch (t: Throwable) {
            null
        }
        return withContext(Dispatchers.Default) { finish(input, cutout) }
    }

    private fun finish(input: Bitmap, cutout: Bitmap?): Result {
        return if (cutout != null) {
            val cropped = cropToContent(cutout) ?: cutout
            Result(beautify(cropped, withShadow = true), true, null)
        } else {
            Result(
                beautify(centerSquare(input), withShadow = false), false,
                "Model usuwania tła nie jest jeszcze gotowy (Usługi Google Play pobierają go w tle). Zapisano zdjęcie bez wycinania – możesz spróbować ponownie za chwilę.",
            )
        }
    }

    private fun cropToContent(bmp: Bitmap): Bitmap? {
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((pixels[row + x] ushr 24) > 24) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < 0) return null
        val rect = Rect(minX, minY, maxX + 1, maxY + 1)
        return Bitmap.createBitmap(bmp, rect.left, rect.top, rect.width(), rect.height())
    }

    private fun centerSquare(bmp: Bitmap): Bitmap {
        val s = minOf(bmp.width, bmp.height)
        return Bitmap.createBitmap(bmp, (bmp.width - s) / 2, (bmp.height - s) / 2, s, s)
    }

    private fun beautify(src: Bitmap, withShadow: Boolean): Bitmap {
        val maxSide = 720
        val scale = minOf(1f, maxSide.toFloat() / maxOf(src.width, src.height))
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        val pad = if (withShadow) (maxOf(w, h) * 0.08f).toInt() else 0
        val out = Bitmap.createBitmap(w + pad * 2, h + pad * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val dst = Rect(pad, pad, pad + w, pad + h)

        if (withShadow) {
            // Miękki cień pod produktem
            val alpha = src.extractAlpha()
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = PorterDuffColorFilter(0x66000000, PorterDuff.Mode.SRC_IN)
                maskFilter = BlurMaskFilter(pad * 0.6f + 1f, BlurMaskFilter.Blur.NORMAL)
            }
            val off = (pad * 0.35f).toInt()
            canvas.drawBitmap(alpha, null, Rect(dst.left, dst.top + off, dst.right, dst.bottom + off), shadowPaint)
        }

        // Kontrast +12%, nasycenie +18%, delikatne rozjaśnienie
        val cm = ColorMatrix().apply { setSaturation(1.18f) }
        val c = 1.12f
        val t = (-0.5f * c + 0.5f) * 255f + 6f
        cm.postConcat(ColorMatrix(floatArrayOf(
            c, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t,
            0f, 0f, 0f, 1f, 0f,
        )))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(src, null, dst, paint)
        return out
    }
}
