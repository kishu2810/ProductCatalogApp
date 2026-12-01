package com.productcatalog.android.ui.productform

/** Validation rules for the add/edit product form. Returns an error message or null. */
object ProductFormValidator {
    const val MAX_TITLE_LENGTH = 100

    fun validateTitle(title: String): String? = when {
        title.isBlank() -> "Product name is required."
        title.trim().length > MAX_TITLE_LENGTH -> "Product name must be $MAX_TITLE_LENGTH characters or fewer."
        else -> null
    }
}
