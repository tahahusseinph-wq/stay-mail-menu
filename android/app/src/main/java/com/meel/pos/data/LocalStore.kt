package com.meel.pos.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SaleLine(
    val itemId: String,
    val name: String,
    val qty: Int,
    val unit: Double,
    val note: String,
) {
    val total: Double get() = unit * qty
}

data class Sale(
    val id: Int,
    val time: Long,
    val staff: String,
    val currency: String,
    val lines: List<SaleLine>,
    val discount: Double,
    val method: String,
    val received: Double,
    val change: Double,
) {
    val subtotal: Double get() = lines.sumOf { it.total }
    val total: Double get() = subtotal - discount
}

data class Summary(
    val count: Int,
    val total: Double,
    val discounts: Double,
    val byMethod: Map<String, Double>,
    val topItems: List<Pair<String, Int>>,
)

object Reports {
    val methods = mapOf("cash" to "نقدي", "card" to "بطاقة", "transfer" to "تحويل")

    fun summarize(sales: List<Sale>): Summary {
        val byMethod = sales.groupBy { it.method }.mapValues { (_, list) -> list.sumOf { it.total } }
        val items = sales.flatMap { it.lines }
            .groupBy { it.name }
            .mapValues { (_, list) -> list.sumOf { it.qty } }
            .toList()
            .sortedByDescending { it.second }
            .take(5)
        return Summary(
            count = sales.size,
            total = sales.sumOf { it.total },
            discounts = sales.sumOf { it.discount },
            byMethod = byMethod,
            topItems = items,
        )
    }

    fun csv(sales: List<Sale>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        val out = StringBuilder("﻿invoice,date,staff,method,item,qty,unit_price,note,line_total,invoice_total,discount\n")
        for (sale in sales) {
            for (line in sale.lines) {
                out.append(sale.id).append(',')
                    .append(q(fmt.format(Date(sale.time)))).append(',')
                    .append(q(sale.staff)).append(',')
                    .append(q(methods[sale.method] ?: sale.method)).append(',')
                    .append(q(line.name)).append(',')
                    .append(line.qty).append(',')
                    .append(line.unit).append(',')
                    .append(q(line.note)).append(',')
                    .append(line.total).append(',')
                    .append(sale.total).append(',')
                    .append(sale.discount).append('\n')
            }
        }
        return out.toString()
    }
}

/**
 * Local storage on the phone: sales history, the list of menu changes that are not
 * published yet, and the last menu copy (so the cashier works without internet).
 */
class LocalStore(private val context: Context) {
    private val salesFile get() = File(context.filesDir, "sales.json")
    private val opsFile get() = File(context.filesDir, "pending.json")
    private val menuCache get() = File(context.filesDir, "menu-cache.js")
    private val indexCache get() = File(context.filesDir, "index-cache.html")
    val imagesDir get() = File(context.filesDir, "images").apply { mkdirs() }
    val pendingDir get() = File(context.filesDir, "pending").apply { mkdirs() }

    fun sales(): List<Sale> {
        if (!salesFile.exists()) return emptyList()
        val arr = JSONArray(salesFile.readText())
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val lines = o.getJSONArray("lines")
            Sale(
                id = o.getInt("id"),
                time = o.getLong("time"),
                staff = o.optString("staff"),
                currency = o.optString("currency"),
                lines = (0 until lines.length()).map { j ->
                    val l = lines.getJSONObject(j)
                    SaleLine(l.getString("itemId"), l.getString("name"), l.getInt("qty"), l.getDouble("unit"), l.optString("note"))
                },
                discount = o.optDouble("discount", 0.0),
                method = o.optString("method", "cash"),
                received = o.optDouble("received", 0.0),
                change = o.optDouble("change", 0.0),
            )
        }
    }

    fun addSale(sale: Sale) {
        val arr = JSONArray()
        for (s in sales()) arr.put(toJson(s))
        arr.put(toJson(sale))
        salesFile.writeText(arr.toString())
    }

    private fun toJson(s: Sale): JSONObject {
        val lines = JSONArray()
        for (l in s.lines) {
            lines.put(
                JSONObject()
                    .put("itemId", l.itemId)
                    .put("name", l.name)
                    .put("qty", l.qty)
                    .put("unit", l.unit)
                    .put("note", l.note),
            )
        }
        return JSONObject()
            .put("id", s.id)
            .put("time", s.time)
            .put("staff", s.staff)
            .put("currency", s.currency)
            .put("lines", lines)
            .put("discount", s.discount)
            .put("method", s.method)
            .put("received", s.received)
            .put("change", s.change)
    }

    fun cacheMenu(js: String) = menuCache.writeText(js)

    fun cachedMenu(): String? = if (menuCache.exists()) menuCache.readText() else null

    fun cacheIndex(html: String) = indexCache.writeText(html)

    fun cachedIndex(): String? = if (indexCache.exists()) indexCache.readText() else null

    /** Product photo kept on the phone, one file per product. */
    fun imageFile(img: String): File = File(imagesDir, File(img).name)

    fun pendingOps(): List<JSONObject> {
        if (!opsFile.exists()) return emptyList()
        val arr = JSONArray(opsFile.readText())
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    fun addOp(op: JSONObject) {
        val arr = JSONArray()
        pendingOps().forEach { arr.put(it) }
        arr.put(op)
        opsFile.writeText(arr.toString())
    }

    /** Removes the first [count] queued changes, the ones that were just published. */
    fun dropPending(count: Int) {
        val rest = pendingOps().drop(count)
        if (rest.isEmpty()) {
            opsFile.delete()
        } else {
            val arr = JSONArray()
            rest.forEach { arr.put(it) }
            opsFile.writeText(arr.toString())
        }
    }

    fun clearPending() {
        opsFile.delete()
        pendingDir.deleteRecursively()
    }

    /** Local copy of a product photo that is waiting to be uploaded. */
    fun pendingImage(imgPath: String): File = File(pendingDir, File(imgPath).name)
}

/**
 * Applies queued changes on top of a menu. Used both to show the menu and to build the commit.
 */
object MenuOps {
    fun apply(menu: MenuFile, ops: List<JSONObject>, pendingDir: java.io.File) {
        for (op in ops) {
            when (op.getString("t")) {
                "add" -> {
                    val item = JSONObject(op.getJSONObject("item").toString())
                    menu.addItem(item)
                    val img = item.getString("img")
                    menu.find(item.getString("id"))?.localImage =
                        java.io.File(pendingDir, java.io.File(img).name).absolutePath
                }
                "update" -> menu.find(op.getString("id"))?.let { item ->
                    val set = op.getJSONObject("set")
                    set.keys().forEach { k ->
                        val v = set.get(k)
                        if (v == JSONObject.NULL) item.raw.remove(k) else item.raw.put(k, v)
                    }
                }
                "delete" -> menu.removeItem(op.getString("id"))
                "cur" -> menu.currency = op.getString("v")
                "cats" -> {
                    val arr = op.getJSONArray("v")
                    menu.cats = (0 until arr.length()).map { arr.getString(it) }
                }
            }
        }
    }

    fun opId(op: JSONObject): String? = op.optString("id").ifEmpty { op.optJSONObject("item")?.optString("id") }
}
