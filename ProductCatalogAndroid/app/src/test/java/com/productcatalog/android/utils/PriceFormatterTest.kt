package com.productcatalog.android.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class PriceFormatterTest {
    @Test
    fun `formats US dollars with two decimals`() {
        assertEquals("$9.99", PriceFormatter.format(9.99))
        assertEquals("$1,899.00", PriceFormatter.format(1899.0))
    }
}
