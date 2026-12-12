package com.meel.pos

import com.meel.pos.data.Sale
import com.meel.pos.data.SaleLine
import com.meel.pos.print.Receipt
import com.meel.pos.print.ReceiptBlock
import com.meel.pos.print.ReceiptTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class ReceiptTemplateTest {

    @Test
    fun templateSurvivesJsonRoundTrip() {
        val blocks = ReceiptTemplate.default() + ReceiptBlock("text", text = "شكراً", align = "l", size = "l", bold = true)
        assertEquals(blocks, ReceiptTemplate.parse(ReceiptTemplate.toJson(blocks)))
    }

    @Test
    fun brokenOrEmptyJsonFallsBackToDefault() {
        assertEquals(ReceiptTemplate.default(), ReceiptTemplate.parse(""))
        assertEquals(ReceiptTemplate.default(), ReceiptTemplate.parse("not json"))
    }

    @Test
    fun linesWithEmptyPlaceholderAreDropped() {
        val values = mapOf("{staff}" to "", "{shop}" to "ابقى ميل")
        assertNull(ReceiptTemplate.fill("الموظف: {staff}", values))
        assertEquals("ابقى ميل", ReceiptTemplate.fill("{shop}", values))
        assertEquals("نص ثابت", ReceiptTemplate.fill("نص ثابت", values))
    }

    @Test
    fun invoiceRendersWithCustomLayout() {
        val sale = ReceiptTemplate.sample("", "")
        val blocks = listOf(
            ReceiptBlock("text", text = "{shop}", size = "t", bold = true),
            ReceiptBlock("text", text = "الموظف: {staff}"), // skipped, no staff
            ReceiptBlock("items"),
            ReceiptBlock("row", right = "المجموع", left = "{total}", size = "l"),
            ReceiptBlock("space", size = "l"),
        )
        val bmp = Receipt.invoice(576, null, blocks, sale, "ابقى ميل")
        assertEquals(576, bmp.width)
        assertTrue(bmp.height > 100)
        assertTrue(Receipt.toEscPos(bmp).isNotEmpty())
    }

    @Test
    fun sampleSaleHasTotals() {
        val sale: Sale = ReceiptTemplate.sample("ج", "أحمد")
        assertEquals(SaleLine::class.java, sale.lines.first()::class.java)
        assertTrue(sale.total > 0)
    }

    @Test
    fun renderReportsWhereEachBlockIs() {
        val sale = ReceiptTemplate.sample("", "أحمد")
        val blocks = ReceiptTemplate.default()
        val r = Receipt.render(576, null, blocks, sale, "ابقى ميل", "https://stay-mail.com/", highlight = 2)
        assertEquals(blocks.size, r.boxes.size)
        // the logo is skipped (no bitmap given), everything else is shown
        assertNull(r.boxes[0])
        val text = r.boxes[1]!!
        val qr = r.boxes.last()!!
        assertTrue(text.bottom <= qr.top + 1f)
        assertTrue(qr.bottom <= r.bitmap.height + 1f)
    }

    @Test
    fun qrIsLeftOutWithoutSiteAddress() {
        val sale = ReceiptTemplate.sample("", "")
        val r = Receipt.render(576, null, listOf(ReceiptBlock("qr", right = "{site}")), sale, "x", site = "")
        assertNull(r.boxes[0])
    }
}
