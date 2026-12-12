package com.meel.pos

import com.meel.pos.data.MenuFile
import com.meel.pos.data.MenuOps
import com.meel.pos.data.Reports
import com.meel.pos.data.Sale
import com.meel.pos.data.SaleLine
import com.meel.pos.data.bumpDataVersion
import com.meel.pos.print.Receipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import org.json.JSONObject
import org.json.JSONArray
import android.graphics.Bitmap

private const val SAMPLE = """window.MEEL={"cats": ["موهيتو", "حلا"], "items": [{"id": "a-1", "ar": "موهيتو", "en": "Mojito", "cat": "موهيتو", "img": "cut4/a-1.webp", "hot": false, "anim": [[{"a": "pour", "amt": 0.16}]], "cup": "cold"}, {"id": "k-1", "ar": "كوكيز", "en": "", "cat": "حلا", "img": "cut4/k-1.webp", "hot": false, "ing": [], "price": 3.5}]};
"""

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class MenuLogicTest {

    @Test
    fun roundTripKeepsAnimationData() {
        val menu = MenuFile.parse(SAMPLE)
        val out = menu.toJs()
        assertTrue(out.startsWith("window.MEEL="))
        val back = MenuFile.parse(out)
        val mojito = back.find("a-1")!!
        assertTrue(mojito.raw.has("anim"))
        assertEquals("pour", mojito.raw.getJSONArray("anim").getJSONArray(0).getJSONObject(0).getString("a"))
        assertEquals(3.5, back.find("k-1")!!.price!!, 0.0001)
    }

    @Test
    fun opsAddUpdateDeleteCurrency() {
        val menu = MenuFile.parse(SAMPLE)
        val dir = File(System.getProperty("java.io.tmpdir"), "ops-test").apply { mkdirs() }
        val newItem = JSONObject().put("id", "n-1").put("ar", "جديد").put("en", "New").put("cat", "حلا")
            .put("img", "cut4/n-1.webp").put("ing", JSONArray())
        val ops = listOf(
            JSONObject().put("t", "add").put("item", newItem),
            JSONObject().put("t", "update").put("id", "k-1").put("set", JSONObject().put("price", 4).put("avail", false)),
            JSONObject().put("t", "update").put("id", "a-1").put("set", JSONObject().put("price", JSONObject.NULL)),
            JSONObject().put("t", "delete").put("id", "a-1").put("img", "cut4/a-1.webp"),
            JSONObject().put("t", "cur").put("v", "د.أ"),
        )
        MenuOps.apply(menu, ops, dir)

        assertEquals(2, menu.items.size)
        assertNull(menu.find("a-1"))
        assertEquals(4.0, menu.find("k-1")!!.price!!, 0.0001)
        assertFalse(menu.find("k-1")!!.avail)
        assertEquals("د.أ", menu.currency)
        assertEquals(File(dir, "n-1.webp").absolutePath, menu.find("n-1")!!.localImage)
        // the file itself must stay valid JavaScript-style data
        assertTrue(MenuFile.parse(menu.toJs()).items.size == 2)
    }

    @Test
    fun priceZeroAndRemovedPrice() {
        val menu = MenuFile.parse(SAMPLE)
        val item = menu.find("k-1")!!
        item.setPrice(null)
        assertNull(item.price)
        item.setPrice(2.25)
        assertEquals(2.25, item.price!!, 0.0001)
    }

    @Test
    fun versionStampChanges() {
        val html = """<script src="data-pub.js?v=20261212e"></script>"""
        val bumped = bumpDataVersion(html)
        assertFalse(bumped.contains("20261212e"))
        assertTrue(Regex("""data-pub\.js\?v=\d{14}""").containsMatchIn(bumped))
    }

    @Test
    fun csvAndSummary() {
        val sale = Sale(
            id = 7, time = 1_700_000_000_000L, staff = "سارة", currency = "د.أ",
            lines = listOf(SaleLine("a", "موهيتو \"ميل\"", 2, 4.0, "بدون سكر"), SaleLine("k", "كوكيز", 1, 3.5, "")),
            discount = 1.5, method = "cash", received = 20.0, change = 9.5,
        )
        assertEquals(11.5, sale.subtotal, 0.0001)
        assertEquals(10.0, sale.total, 0.0001)
        val csv = Reports.csv(listOf(sale))
        assertTrue(csv.contains("\"موهيتو \"\"ميل\"\"\""))
        assertEquals(3, csv.trim().lines().size) // header + two lines
        val s = Reports.summarize(listOf(sale))
        assertEquals(1, s.count)
        assertEquals(10.0, s.total, 0.0001)
        assertEquals("موهيتو \"ميل\"", s.topItems.first().first)
    }

    @Test
    fun receiptRendersAndEncodes() {
        val sale = Sale(
            id = 1, time = System.currentTimeMillis(), staff = "", currency = "",
            lines = listOf(SaleLine("a", "موهيتو", 1, 4.0, "ثلج زيادة")),
            discount = 0.0, method = "cash", received = 5.0, change = 1.0,
        )
        val bmp: Bitmap = Receipt.receipt(576, null, "ابقى ميل", sale)
        assertEquals(576, bmp.width)
        val bytes = Receipt.toEscPos(bmp)
        // ESC @ at the start, partial cut at the end
        assertEquals(0x1B.toByte(), bytes[0])
        assertEquals(0x40.toByte(), bytes[1])
        assertEquals(0x42.toByte(), bytes[bytes.size - 2])
        val barista = Receipt.barista(576, sale)
        assertTrue(barista.height > 0)
    }
}
