package com.productcatalog.android.utils

import java.text.NumberFormat
import java.util.Locale

/** DummyJSON prices are in US dollars. */
object PriceFormatter {
    fun format(price: Double): String =
        NumberFormat.getCurrencyInstance(Locale.US).format(price)
}
