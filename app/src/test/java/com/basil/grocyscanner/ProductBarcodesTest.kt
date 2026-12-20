package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.BarcodeUnit
import com.basil.grocyscanner.domain.model.ProductBarcode
import com.basil.grocyscanner.domain.model.ProductBarcodeData
import com.basil.grocyscanner.domain.model.barcodeProblem
import com.basil.grocyscanner.domain.model.barcodeSubtitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProductBarcodesTest {
    private val data = ProductBarcodeData(
        barcodes = listOf(
            ProductBarcode(id = 1, productId = 10, barcode = "111"),
            ProductBarcode(id = 2, productId = 20, barcode = "222"),
        ),
        units = listOf(BarcodeUnit(1, "Can", "Cans"), BarcodeUnit(2, "Pack", null)),
        productNames = mapOf(10 to "Milk", 20 to "Soup"),
    )

    @Test
    fun blankBarcodeIsRefused() {
        assertEquals("Give the barcode.", barcodeProblem("  ", 10, null, data))
    }

    @Test
    fun duplicateOnThisOrAnotherProductIsRefused() {
        assertEquals("That barcode is already on this product.", barcodeProblem("111", 10, null, data))
        assertEquals("That barcode is already on Soup.", barcodeProblem(" 222 ", 10, null, data))
        assertEquals("That barcode is already on another product.", barcodeProblem("222", 10, null, data.copy(productNames = emptyMap())))
    }

    @Test
    fun editedRowMayKeepItsOwnBarcode() {
        assertNull(barcodeProblem("111", 10, 1, data))
        assertNull(barcodeProblem("333", 10, null, data))
    }

    @Test
    fun subtitleSaysAmountUnitNoteAndPrinting() {
        val units = data.units
        assertEquals(
            "Scans as 6 Cans · 6-pack · Prints a label",
            barcodeSubtitle(ProductBarcode(1, 10, "1", amount = 6.0, unitId = 1, note = "6-pack", autoPrint = true), units),
        )
        assertEquals("Scans as 1 Can", barcodeSubtitle(ProductBarcode(1, 10, "1", amount = 1.0, unitId = 1), units))
        assertEquals("Scans as 2 Pack", barcodeSubtitle(ProductBarcode(1, 10, "1", amount = 2.0, unitId = 2), units))
        assertEquals("Scans as 0.5", barcodeSubtitle(ProductBarcode(1, 10, "1", amount = 0.5), units))
        assertNull(barcodeSubtitle(ProductBarcode(1, 10, "1"), units))
    }
}
