package com.meel.pos.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class ReceiptLine(val name: String, val qty: Int, val lineTotal: Double)

/**
 * Draws the receipt as an image and converts it to ESC/POS raster data.
 * Drawing the text as an image means Arabic is printed correctly, no matter which
 * character set the printer supports.
 */
object Receipt {

    /** Dots per line: 576 for an 80 mm printer, 384 for 58 mm. */
    fun render(
        width: Int,
        logo: Bitmap?,
        shopName: String,
        invoiceNo: Int,
        lines: List<ReceiptLine>,
        total: Double,
        currency: String,
    ): Bitmap {
        val pad = width * 0.06f
        val big = width * 0.085f
        val normal = width * 0.05f
        val small = width * 0.04f

        val maxHeight = 1600 + lines.size * (normal.toInt() * 2 + 18)
        val bmp = Bitmap.createBitmap(width, maxHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = normal }
        val boldPaint = Paint(textPaint).apply { typeface = Typeface.DEFAULT_BOLD; textSize = big }
        val smallPaint = Paint(textPaint).apply { textSize = small }
        val linePaint = Paint().apply { color = Color.BLACK; strokeWidth = 2f; style = Paint.Style.STROKE }
        val dashed = Paint(linePaint).apply {
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }

        var y = pad

        if (logo != null) {
            val logoW = width * 0.42f
            val logoH = logoW * logo.height / logo.width
            val dst = android.graphics.RectF((width - logoW) / 2, y, (width + logoW) / 2, y + logoH)
            canvas.drawBitmap(logo, null, dst, null)
            y += logoH + pad / 2
        }

        // Shop name, centered
        boldPaint.textAlign = Paint.Align.CENTER
        y += big
        canvas.drawText(shopName, width / 2f, y, boldPaint)
        y += pad / 2

        // Invoice number and date, RTL on the right
        val stamp = SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US).format(Date())
        smallPaint.textAlign = Paint.Align.RIGHT
        y += small
        canvas.drawText("فاتورة رقم: $invoiceNo", width - pad, y, smallPaint)
        y += small * 1.5f
        canvas.drawText(stamp, width - pad, y, smallPaint)
        y += pad / 2
        canvas.drawLine(pad, y, width - pad, y, dashed)
        y += pad / 2

        // Items: name on the right, amount on the left
        for (line in lines) {
            y += normal
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("${line.qty} × ${line.name}", width - pad, y, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(formatMoney(line.lineTotal, currency), pad, y, textPaint)
            y += normal * 0.6f
        }

        y += pad / 2
        canvas.drawLine(pad, y, width - pad, y, linePaint)
        y += pad / 2 + big

        // Total
        boldPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("المجموع", width - pad, y, boldPaint)
        boldPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(formatMoney(total, currency), pad, y, boldPaint)
        y += pad

        // Thank-you line
        smallPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("شكراً لزيارتكم", width / 2f, y + small, smallPaint)
        y += small * 2.5f

        return Bitmap.createBitmap(bmp, 0, 0, width, y.toInt().coerceAtMost(maxHeight))
    }

    fun formatMoney(value: Double, currency: String): String {
        val text = if (abs(value % 1.0) < 0.001) value.toLong().toString() else String.format(Locale.US, "%.2f", value)
        return if (currency.isBlank()) text else "$text $currency"
    }

    /**
     * ESC/POS job: initialize, raster image (dithered to black and white), feed, partial cut.
     * Width in dots must be a multiple of 8.
     */
    fun toEscPos(image: Bitmap): ByteArray {
        val w = image.width
        val h = image.height
        val bytesPerRow = (w + 7) / 8

        val px = IntArray(w * h)
        image.getPixels(px, 0, w, 0, 0, w, h)
        val gray = FloatArray(w * h) { i ->
            val c = px[i]
            (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c))
        }

        val raster = ByteArray(bytesPerRow * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val old = gray[i]
                val newV = if (old < 128f) 0f else 255f
                gray[i] = newV
                val err = old - newV
                if (newV == 0f) {
                    val idx = y * bytesPerRow + x / 8
                    raster[idx] = (raster[idx].toInt() or (0x80 shr (x % 8))).toByte()
                }
                if (x + 1 < w) gray[i + 1] += err * 7f / 16f
                if (y + 1 < h) {
                    if (x > 0) gray[i + w - 1] += err * 3f / 16f
                    gray[i + w] += err * 5f / 16f
                    if (x + 1 < w) gray[i + w + 1] += err * 1f / 16f
                }
            }
        }

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40))                    // ESC @  initialize
        out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00))        // GS v 0  raster image, normal density
        out.write(bytesPerRow and 0xFF)
        out.write((bytesPerRow shr 8) and 0xFF)
        out.write(h and 0xFF)
        out.write((h shr 8) and 0xFF)
        out.write(raster)
        out.write(byteArrayOf(0x1B, 0x64, 0x04))              // ESC d 4  feed 4 lines
        out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))        // GS V B 0  partial cut
        return out.toByteArray()
    }
}
