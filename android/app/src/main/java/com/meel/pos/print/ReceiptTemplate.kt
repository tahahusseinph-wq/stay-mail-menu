package com.meel.pos.print

import com.meel.pos.data.Reports
import com.meel.pos.data.Sale
import com.meel.pos.data.SaleLine
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One element of the invoice.
 *  - logo:  size = s / n / l (width)
 *  - text:  text, align = r / c / l, size = s / n / l / t, bold
 *  - row:   right and left (name | value), size, bold
 *  - line:  dashed separator
 *  - items: the sale lines with their notes (filled automatically)
 *  - space: empty height, size = s / n / l
 */
data class ReceiptBlock(
    val type: String,
    val text: String = "",
    val right: String = "",
    val left: String = "",
    val align: String = "c",
    val size: String = "n",
    val bold: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("type", type)
        .put("text", text)
        .put("right", right)
        .put("left", left)
        .put("align", align)
        .put("size", size)
        .put("bold", bold)

    companion object {
        fun fromJson(o: JSONObject) = ReceiptBlock(
            type = o.getString("type"),
            text = o.optString("text"),
            right = o.optString("right"),
            left = o.optString("left"),
            align = o.optString("align", "c"),
            size = o.optString("size", "n"),
            bold = o.optBoolean("bold", false),
        )
    }
}

/** The invoice layout the owner edits in the app. Stored on the device as JSON. */
object ReceiptTemplate {

    val types: Map<String, String> = linkedMapOf(
        "logo" to "اللوغو",
        "text" to "نص",
        "row" to "سطر (اسم | قيمة)",
        "line" to "خط فاصل",
        "items" to "أصناف الفاتورة",
        "space" to "مسافة",
        "qr" to "رمز QR للموقع",
    )

    /** Placeholders that the text and row blocks can use. */
    val placeholders: List<String> = listOf(
        "{shop}", "{invoice}", "{datetime}", "{date}", "{time}", "{staff}",
        "{method}", "{subtotal}", "{discount}", "{total}", "{received}", "{change}", "{site}",
    )

    /** The layout the app used before the owner could edit it. */
    fun default(): List<ReceiptBlock> = listOf(
        ReceiptBlock("logo", size = "n"),
        ReceiptBlock("text", text = "{shop}", size = "t", bold = true),
        ReceiptBlock("text", text = "فاتورة رقم {invoice}"),
        ReceiptBlock("text", text = "{datetime}", size = "s"),
        ReceiptBlock("text", text = "الموظف: {staff}", size = "s"),
        ReceiptBlock("line"),
        ReceiptBlock("items"),
        ReceiptBlock("line"),
        ReceiptBlock("row", right = "الخصم", left = "{discount}"),
        ReceiptBlock("row", right = "المجموع", left = "{total}", size = "t"),
        ReceiptBlock("row", right = "طريقة الدفع", left = "{method}"),
        ReceiptBlock("row", right = "المستلم", left = "{received}"),
        ReceiptBlock("row", right = "الباقي", left = "{change}"),
        ReceiptBlock("line"),
        ReceiptBlock("text", text = "شكراً لزيارتكم", size = "s"),
        ReceiptBlock("qr", right = "{site}", text = "امسح الكود لعرض المنيو", size = "n"),
    )

    fun newBlock(type: String): ReceiptBlock = when (type) {
        "text" -> ReceiptBlock("text", text = "نص جديد")
        "row" -> ReceiptBlock("row", right = "البند", left = "{total}")
        "logo" -> ReceiptBlock("logo", size = "n")
        "space" -> ReceiptBlock("space", size = "n")
        "qr" -> ReceiptBlock("qr", right = "{site}", text = "امسح الكود لعرض المنيو", size = "n")
        else -> ReceiptBlock(type)
    }

    fun toJson(blocks: List<ReceiptBlock>): String =
        JSONArray(blocks.map { it.toJson() }).toString()

    /** Empty or broken data falls back to the default layout. */
    fun parse(json: String): List<ReceiptBlock> {
        if (json.isBlank()) return default()
        return try {
            val arr = JSONArray(json)
            List(arr.length()) { ReceiptBlock.fromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) {
            default()
        }
    }

    /** Values for each placeholder, for one sale. Empty means "not shown". */
    fun values(sale: Sale, shop: String, site: String = ""): Map<String, String> {
        val cur = sale.currency
        val at = Date(sale.time)
        val cash = sale.method == "cash"
        return mapOf(
            "{shop}" to shop,
            "{site}" to site,
            "{invoice}" to sale.id.toString(),
            "{datetime}" to SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US).format(at),
            "{date}" to SimpleDateFormat("yyyy/MM/dd", Locale.US).format(at),
            "{time}" to SimpleDateFormat("HH:mm", Locale.US).format(at),
            "{staff}" to sale.staff,
            "{method}" to (Reports.methods[sale.method] ?: sale.method),
            "{subtotal}" to Receipt.formatMoney(sale.subtotal, cur),
            "{discount}" to if (sale.discount > 0) "- " + Receipt.formatMoney(sale.discount, cur) else "",
            "{total}" to Receipt.formatMoney(sale.total, cur),
            "{received}" to if (cash) Receipt.formatMoney(sale.received, cur) else "",
            "{change}" to if (cash) Receipt.formatMoney(sale.change, cur) else "",
        )
    }

    /**
     * Replaces the placeholders. Returns null when a placeholder used in the text
     * has no value, so that line is left out of the invoice.
     */
    fun fill(text: String, values: Map<String, String>): String? {
        var out = text
        for ((key, value) in values) {
            if (key in text && value.isBlank()) return null
            out = out.replace(key, value)
        }
        return out
    }

    /** A sample sale, used for the preview and the test print. */
    fun sample(currency: String, staff: String): Sale = Sale(
        id = 1024,
        time = System.currentTimeMillis(),
        staff = staff,
        currency = currency,
        lines = listOf(
            SaleLine("sample-1", "لاتيه", 2, 2.5, "بدون سكر"),
            SaleLine("sample-2", "كنافة", 1, 3.0, ""),
        ),
        discount = 0.5,
        method = "cash",
        received = 10.0,
        change = 4.0,
    )
}
