package com.meel.pos.data

import org.json.JSONArray
import org.json.JSONObject

/** An add-on the cashier can put on an item, such as milk or an extra shot. Priced per unit. */
data class Extra(val name: String, val price: Double) {
    companion object {
        fun toJson(list: List<Extra>): String =
            JSONArray(list.map { JSONObject().put("n", it.name).put("p", it.price) }).toString()

        fun parse(json: String): List<Extra> {
            if (json.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(json)
                List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    Extra(o.getString("n"), o.getDouble("p"))
                }
            } catch (e: Exception) {
                emptyList()
            }
        }
    }
}
