package com.meel.pos.image

import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/** Removes the background of a product photo on the device, using ML Kit subject segmentation. */
object Cutout {

    /** Returns the product on a transparent background, cropped to its bounding box. */
    suspend fun cut(source: Bitmap): Bitmap {
        val segmenter = SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .enableForegroundBitmap()
                .build(),
        )
        try {
            val result = segmenter.process(InputImage.fromBitmap(source, 0)).await()
            val w = source.width
            val h = source.height
            val mask = result.foregroundConfidenceMask
            val fg = result.foregroundBitmap

            // coverage[i] = 0..255, how much of pixel i belongs to the product
            val coverage = IntArray(w * h)
            when {
                mask != null && mask.capacity() == w * h -> {
                    for (i in 0 until w * h) coverage[i] = (mask.get(i).coerceIn(0f, 1f) * 255).toInt()
                }
                fg != null -> {
                    val fw = fg.width
                    val fh = fg.height
                    val px = IntArray(fw * fh)
                    fg.getPixels(px, 0, fw, 0, 0, fw, fh)
                    for (y in 0 until h) for (x in 0 until w) {
                        val fx = x * fw / w
                        val fy = y * fh / h
                        coverage[y * w + x] = Color.alpha(px[fy * fw + fx])
                    }
                }
                else -> throw IllegalStateException("تعذّر فصل المنتج عن الخلفية")
            }

            var left = w; var top = h; var right = -1; var bottom = -1
            for (y in 0 until h) for (x in 0 until w) {
                if (coverage[y * w + x] > 127) {
                    left = min(left, x); right = max(right, x)
                    top = min(top, y); bottom = max(bottom, y)
                }
            }
            if (right < 0) throw IllegalStateException("لم يتم العثور على منتج في الصورة")

            val pad = 12
            left = max(0, left - pad); top = max(0, top - pad)
            right = min(w - 1, right + pad); bottom = min(h - 1, bottom + pad)
            val cw = right - left + 1
            val ch = bottom - top + 1

            val src = IntArray(w * h)
            source.getPixels(src, 0, w, 0, 0, w, h)
            val out = IntArray(cw * ch)
            for (y in 0 until ch) for (x in 0 until cw) {
                val si = (top + y) * w + (left + x)
                val c = src[si]
                out[y * cw + x] = Color.argb(coverage[si], Color.red(c), Color.green(c), Color.blue(c))
            }
            return Bitmap.createBitmap(out, cw, ch, Bitmap.Config.ARGB_8888)
        } finally {
            segmenter.close()
        }
    }

    /** Encodes as lossless WebP, the same format as the files in cut4/. */
    fun toWebp(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        @Suppress("DEPRECATION")
        val format = if (android.os.Build.VERSION.SDK_INT >= 30) {
            Bitmap.CompressFormat.WEBP_LOSSLESS
        } else {
            Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(format, 100, out)
        return out.toByteArray()
    }

    /** Scales a photo down so that its longest side is at most [maxSide] pixels. */
    fun downscale(bitmap: Bitmap, maxSide: Int = 1024): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val scale = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    }
}
