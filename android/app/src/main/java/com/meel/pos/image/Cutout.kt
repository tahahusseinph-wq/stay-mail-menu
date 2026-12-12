package com.meel.pos.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.ByteArrayOutputStream
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min

/**
 * Removes the background of a product photo on the device.
 * The model (U2-Net, u2netp) is bundled in assets/, so nothing is downloaded.
 */
object Cutout {

    private const val MODEL = "u2netp.onnx"
    private const val SIZE = 320
    private val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val std = floatArrayOf(0.229f, 0.224f, 0.225f)

    @Volatile
    private var session: OrtSession? = null

    private fun session(ctx: Context): OrtSession {
        session?.let { return it }
        synchronized(this) {
            session?.let { return it }
            val bytes = ctx.applicationContext.assets.open(MODEL).use { it.readBytes() }
            val s = OrtEnvironment.getEnvironment().createSession(bytes, OrtSession.SessionOptions())
            session = s
            return s
        }
    }

    /** Returns the product on a transparent background, cropped to its bounding box. */
    fun cut(ctx: Context, source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val coverage = coverageOf(ctx, source)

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
    }

    /** Runs the model and returns, for every pixel of [source], how much of it is the product (0..255). */
    private fun coverageOf(ctx: Context, source: Bitmap): IntArray {
        val w = source.width
        val h = source.height
        val small = Bitmap.createScaledBitmap(source, SIZE, SIZE, true)
        val px = IntArray(SIZE * SIZE)
        small.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)

        val plane = SIZE * SIZE
        val input = FloatArray(3 * plane)
        for (i in 0 until plane) {
            val c = px[i]
            input[i] = (Color.red(c) / 255f - mean[0]) / std[0]
            input[plane + i] = (Color.green(c) / 255f - mean[1]) / std[1]
            input[2 * plane + i] = (Color.blue(c) / 255f - mean[2]) / std[2]
        }

        val env = OrtEnvironment.getEnvironment()
        val s = session(ctx)
        val maskValues: FloatArray = OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1, 3, SIZE.toLong(), SIZE.toLong())).use { tensor ->
            s.run(mapOf(s.inputNames.first() to tensor)).use { result ->
                val buf = (result[0] as OnnxTensor).floatBuffer
                FloatArray(buf.remaining()).also { buf.get(it) }
            }
        }
        if (maskValues.size != plane) throw IllegalStateException("نموذج القص رجّع نتيجة غير متوقعة")

        // Stretch the 0..1 mask to 0..255 and scale it back to the photo size
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        for (v in maskValues) {
            if (v < lo) lo = v
            if (v > hi) hi = v
        }
        val range = if (hi - lo < 1e-6f) 1f else hi - lo
        val mask = IntArray(plane) { i ->
            val g = (((maskValues[i] - lo) / range) * 255f).toInt().coerceIn(0, 255)
            Color.argb(255, g, g, g)
        }
        val maskBmp = Bitmap.createBitmap(mask, SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val full = Bitmap.createScaledBitmap(maskBmp, w, h, true)
        val out = IntArray(w * h)
        full.getPixels(out, 0, w, 0, 0, w, h)
        for (i in out.indices) out[i] = Color.red(out[i])
        return out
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
