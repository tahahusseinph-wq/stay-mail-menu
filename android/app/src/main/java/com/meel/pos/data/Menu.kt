package com.meel.pos.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One product. It wraps the original JSON object so that fields the app does not
 * know about (brewing animation data, etc.) are preserved when the file is written back.
 */
class MenuItem(val raw: JSONObject) {
    val id: String get() = raw.getString("id")
    val ar: String get() = raw.optString("ar")
    val en: String get() = raw.optString("en")
    val cat: String get() = raw.optString("cat")
    val img: String get() = raw.optString("img")
    val hot: Boolean get() = raw.optBoolean("hot", false)
    val avail: Boolean get() = raw.optBoolean("avail", true)

    /** Local file of a product that was added offline and is not published yet. */
    var localImage: String? = null

    val price: Double?
        get() = if (raw.has("price") && !raw.isNull("price")) raw.optDouble("price") else null

    fun setPrice(value: Double?) {
        if (value == null) {
            raw.remove("price")
        } else if (value % 1.0 == 0.0) {
            raw.put("price", value.toLong())
        } else {
            raw.put("price", value)
        }
    }
}

/** The whole data-pub.js file: `window.MEEL = {cats, items, cur}`. */
class MenuFile(private val root: JSONObject) {
    val items: MutableList<MenuItem>
    private var catList: List<String>

    init {
        val arr = root.getJSONArray("items")
        items = (0 until arr.length()).map { MenuItem(arr.getJSONObject(it)) }.toMutableList()
        val c = root.getJSONArray("cats")
        catList = (0 until c.length()).map { c.getString(it) }
    }

    /** Category names in the order shown on the site. Setting it also updates the file. */
    var cats: List<String>
        get() = catList
        set(value) {
            catList = value.toList()
            root.put("cats", JSONArray(catList))
        }

    var currency: String
        get() = root.optString("cur", "")
        set(value) {
            root.put("cur", value)
        }

    fun addItem(obj: JSONObject) {
        root.getJSONArray("items").put(obj)
        items.add(MenuItem(obj))
    }

    fun find(id: String): MenuItem? = items.find { it.id == id }

    fun removeItem(id: String) {
        val arr = root.getJSONArray("items")
        for (i in 0 until arr.length()) {
            if (arr.getJSONObject(i).optString("id") == id) {
                arr.remove(i)
                break
            }
        }
        items.removeAll { it.id == id }
    }

    fun toJs(): String = "window.MEEL=" + root.toString() + ";\n"

    companion object {
        fun parse(js: String): MenuFile {
            val start = js.indexOf('{')
            val end = js.lastIndexOf('}')
            require(start >= 0 && end > start) { "تنسيق data-pub.js غير متوقع" }
            return MenuFile(JSONObject(js.substring(start, end + 1)))
        }
    }
}

/** Changes the cache-busting version of data-pub.js in index.html so the browser loads the new data. */
fun bumpDataVersion(html: String): String {
    val stamp = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).format(Date())
    return html.replace(Regex("data-pub\\.js\\?v=[0-9A-Za-z]+"), "data-pub.js?v=$stamp")
}

/** Builds a URL-safe id from the English name plus a timestamp, so it is unique. */
fun newItemId(english: String): String {
    val slug = english.lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .take(40)
    val base = slug.ifEmpty { "item" }
    return base + "-" + System.currentTimeMillis().toString(36)
}
