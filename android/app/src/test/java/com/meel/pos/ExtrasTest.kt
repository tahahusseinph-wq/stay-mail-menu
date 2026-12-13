package com.meel.pos

import com.meel.pos.data.Extra
import com.meel.pos.data.Sale
import com.meel.pos.data.SaleLine
import com.meel.pos.print.Receipt
import com.meel.pos.print.ReceiptTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class ExtrasTest {

    @Test
    fun extrasSurviveJsonRoundTrip() {
        val list = listOf(Extra("حليب", 500.0), Extra("نسكافيه", 1250.5))
        assertEquals(list, Extra.parse(Extra.toJson(list)))
        assertEquals(emptyList<Extra>(), Extra.parse(""))
    }

    @Test
    fun extraPrintsAsItsOwnInvoiceLine() {
        val sale = Sale(
            id = 7, time = System.currentTimeMillis(), staff = "", currency = "ل.س",
            lines = listOf(
                SaleLine("a", "لاتيه", 2, 3000.0, ""),
                SaleLine("extra:حليب", "+ حليب", 2, 500.0, ""),
            ),
            discount = 0.0, method = "cash", received = 0.0, change = 0.0,
        )
        assertEquals(7000.0, sale.total, 0.001)
        val bmp = Receipt.invoice(576, null, ReceiptTemplate.default(), sale, "ابقى ميل")
        assertTrue(bmp.height > 100)
    }
}
