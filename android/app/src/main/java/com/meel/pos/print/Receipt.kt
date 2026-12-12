package com.meel.pos.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.meel.pos.data.Reports
import com.meel.pos.data.Sale
import com.meel.pos.data.Summary
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Draws receipts as images and converts them to ESC/POS raster data.
 * Text is drawn as an image, so Arabic prints correctly on any printer.
 */
object Receipt {

    /** Default invoice (same layout the owner can edit in the app). */
    fun receipt(width: Int, logo: Bitmap?, shop: String, sale: Sale): Bitmap =
        invoice(width, logo, ReceiptTemplate.default(), sale, shop)

    /** Invoice drawn block by block from the owner's template. */
    fun invoice(width: Int, logo: Bitmap?, blocks: List<ReceiptBlock>, sale: Sale, shop: String): Bitmap {
        val p = Page(width)
        val values = ReceiptTemplate.values(sale, shop)
        for (b in blocks) {
            when (b.type) {
                "logo" -> if (logo != null) {
                    p.image(logo, width * when (b.size) { "s" -> 0.30f; "l" -> 0.55f; else -> 0.42f })
                }
                "text" -> ReceiptTemplate.fill(b.text, values)?.let {
                    p.aligned(it, p.paint(b.size, b.bold), b.align)
                }
                "row" -> {
                    val right = ReceiptTemplate.fill(b.right, values)
                    val left = ReceiptTemplate.fill(b.left, values)
                    if (right != null && left != null) p.row(right, left, p.paint(b.size, b.bold))
                }
                "line" -> p.divider()
                "items" -> for (line in sale.lines) {
                    p.row("${line.qty} × ${line.name}", formatMoney(line.total, sale.currency), p.normalPaint)
                    if (line.note.isNotBlank()) p.right("• ${line.note}", p.smallPaint)
                }
                "space" -> p.space(p.paint(b.size, false).textSize * 0.8f)
            }
        }
        return p.finish()
    }

    /** Ticket for the bar: items and notes only, no prices. */
    fun barista(width: Int, sale: Sale): Bitmap {
        val p = Page(width)
        p.center("تذكرة البار", p.title)
        p.center("فاتورة ${sale.id}  •  ${stamp(sale.time)}", p.smallPaint)
        if (sale.staff.isNotBlank()) p.center("الموظف: ${sale.staff}", p.smallPaint)
        p.divider()
        for (line in sale.lines) {
            p.right("${line.qty} × ${line.name}", p.title)
            if (line.note.isNotBlank()) p.right("ملاحظة: ${line.note}", p.normalPaint)
            p.space(p.normalPaint.textSize * 0.4f)
        }
        return p.finish()
    }

    /** Z report: summary of the sales since the last closing. */
    fun zReport(width: Int, shop: String, summary: Summary, since: Long, currency: String): Bitmap {
        val p = Page(width)
        p.center(shop, p.title)
        p.center("تقرير إغلاق الوردية", p.normalPaint)
        p.center("من ${stamp(since)}", p.smallPaint)
        p.center("حتى ${stamp(System.currentTimeMillis())}", p.smallPaint)
        p.divider()
        p.row("عدد الفواتير", summary.count.toString(), p.normalPaint)
        p.row("الخصومات", formatMoney(summary.discounts, currency), p.normalPaint)
        p.row("المجموع", formatMoney(summary.total, currency), p.title)
        p.divider()
        for ((method, total) in summary.byMethod) {
            p.row(Reports.methods[method] ?: method, formatMoney(total, currency), p.normalPaint)
        }
        if (summary.topItems.isNotEmpty()) {
            p.divider()
            p.center("الأكثر مبيعاً", p.normalPaint)
            for ((name, qty) in summary.topItems) p.row("$qty × $name", "", p.smallPaint)
        }
        p.divider()
        p.center("تم الإغلاق", p.smallPaint)
        return p.finish()
    }

    /** Ticket with the menu QR code, to put on tables or at the counter. */
    fun qrTicket(width: Int, logo: Bitmap?, shop: String, url: String): Bitmap {
        val p = Page(width)
        if (logo != null) p.image(logo, width * 0.36f)
        p.center(shop, p.title)
        p.image(qrBitmap(url, (width * 0.62f).toInt()), width * 0.62f)
        p.center("امسح الكود لعرض المنيو", p.normalPaint)
        return p.finish()
    }

    fun qrBitmap(text: String, size: Int): Bitmap {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
        val px = IntArray(size * size) { i ->
            if (matrix.get(i % size, i / size)) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    fun formatMoney(value: Double, currency: String): String {
        val text = if (abs(value % 1.0) < 0.001) value.toLong().toString() else String.format(Locale.US, "%.2f", value)
        return if (currency.isBlank()) text else "$text $currency"
    }

    private fun stamp(time: Long): String =
        SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US).format(Date(time))

    /**
     * ESC/POS job: initialize, raster image (dithered to black and white), feed, partial cut.
     */
    fun toEscPos(image: Bitmap): ByteArray {
        val w = image.width
        val h = image.height
        val bytesPerRow = (w + 7) / 8

        val px = IntArray(w * h)
        image.getPixels(px, 0, w, 0, 0, w, h)
        val gray = FloatArray(w * h) { i ->
            val c = px[i]
            0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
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
        out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00))        // GS v 0  raster image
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

/** Simple top-to-bottom layout on a white bitmap. */
private class Page(val width: Int) {
    private val height = 4000
    private val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bmp).apply { drawColor(Color.WHITE) }
    private var y = 0f
    private val pad = width * 0.06f

    private val normal = width * 0.05f
    private val big = width * 0.085f
    private val small = width * 0.04f

    private val black = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    val normalPaint = Paint(black).apply { textSize = normal }
    val smallPaint = Paint(black).apply { textSize = small }
    val strong = Paint(black).apply { textSize = normal; typeface = Typeface.DEFAULT_BOLD }
    val title = Paint(black).apply { textSize = big; typeface = Typeface.DEFAULT_BOLD }
    val large = Paint(black).apply { textSize = (normal + big) / 2f }

    /** Paint for a template size (s, n, l, t), optionally bold. */
    fun paint(size: String, bold: Boolean): Paint {
        val base = when (size) {
            "s" -> smallPaint
            "t" -> title
            "l" -> large
            else -> normalPaint
        }
        return Paint(base).apply { if (bold) typeface = Typeface.DEFAULT_BOLD }
    }
    private val dashed = Paint().apply {
        color = Color.BLACK
        strokeWidth = 2f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }

    private fun advance(size: Float) {
        y += size * 1.35f
    }

    fun center(text: String, paint: Paint) {
        val p = Paint(paint).apply { textAlign = Paint.Align.CENTER }
        advance(paint.textSize)
        canvas.drawText(text, width / 2f, y, p)
    }

    fun right(text: String, paint: Paint) {
        val p = Paint(paint).apply { textAlign = Paint.Align.RIGHT }
        advance(paint.textSize)
        canvas.drawText(text, width - pad, y, p)
    }

    fun left(text: String, paint: Paint) {
        val p = Paint(paint).apply { textAlign = Paint.Align.LEFT }
        advance(paint.textSize)
        canvas.drawText(text, pad, y, p)
    }

    fun aligned(text: String, paint: Paint, align: String) {
        when (align) {
            "r" -> right(text, paint)
            "l" -> left(text, paint)
            else -> center(text, paint)
        }
    }

    /** Name on the right, amount on the left, same line. */
    fun row(rightText: String, leftText: String, paint: Paint) {
        val r = Paint(paint).apply { textAlign = Paint.Align.RIGHT }
        val l = Paint(paint).apply { textAlign = Paint.Align.LEFT }
        advance(paint.textSize)
        canvas.drawText(rightText, width - pad, y, r)
        if (leftText.isNotEmpty()) canvas.drawText(leftText, pad, y, l)
    }

    fun divider() {
        y += pad * 0.3f
        canvas.drawLine(pad, y, width - pad, y, dashed)
        y += pad * 0.3f
    }

    fun space(h: Float) {
        y += h
    }

    fun image(src: Bitmap, targetWidth: Float) {
        val h = targetWidth * src.height / src.width
        val dst = RectF((width - targetWidth) / 2, y, (width + targetWidth) / 2, y + h)
        canvas.drawBitmap(src, null, dst, null)
        y += h + pad * 0.4f
    }

    fun finish(): Bitmap {
        val h = (y + pad * 1.5f).toInt().coerceIn(1, height)
        return Bitmap.createBitmap(bmp, 0, 0, width, h)
    }
}
