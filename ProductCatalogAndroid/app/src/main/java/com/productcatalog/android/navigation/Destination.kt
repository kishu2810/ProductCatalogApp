package com.productcatalog.android.navigation

import android.net.Uri

/**
 * All navigation routes in one place. Further feature destinations
 * (product form, annotation) are added as they are built.
 */
sealed class Destination(val route: String) {
    data object Login : Destination("login")
    data object Products : Destination("products")

    /** Add form when [ARG_PRODUCT_ID] is absent, edit form otherwise. */
    data object ProductForm : Destination("product_form?$ARG_PRODUCT_ID={$ARG_PRODUCT_ID}") {
        fun add() = "product_form"
        fun edit(productId: Int) = "product_form?$ARG_PRODUCT_ID=$productId"
    }

    /** Freehand annotation of the image at [ARG_SOURCE]. Returns [RESULT_ANNOTATED_IMAGE]. */
    data object Annotation : Destination("annotate?$ARG_SOURCE={$ARG_SOURCE}") {
        fun create(sourceUri: String) = "annotate?$ARG_SOURCE=${Uri.encode(sourceUri)}"
    }

    /** Full-screen image with pinch-to-zoom. */
    data object ImageViewer : Destination("image_viewer?$ARG_IMAGE={$ARG_IMAGE}&$ARG_TITLE={$ARG_TITLE}") {
        fun create(imageUri: String, title: String) =
            "image_viewer?$ARG_IMAGE=${Uri.encode(imageUri)}&$ARG_TITLE=${Uri.encode(title)}"
    }

    companion object {
        const val ARG_PRODUCT_ID = "productId"
        const val ARG_SOURCE = "source"
        const val ARG_IMAGE = "image"
        const val ARG_TITLE = "title"

        /** SavedStateHandle key the annotation screen uses to hand its file URI back to the form. */
        const val RESULT_ANNOTATED_IMAGE = "annotated_image_uri"
    }
}
