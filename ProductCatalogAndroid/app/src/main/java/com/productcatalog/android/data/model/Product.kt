package com.productcatalog.android.data.model

/** Product as used by the app. Built from the API's [ProductDto] after validation. */
data class Product(
    val id: Int,
    val title: String,
    val description: String,
    val category: String,
    val price: Double,
    val thumbnail: String?,
    val images: List<String>,
    /**
     * Image picked on this device (a content:// URI). It is shown in place of
     * [thumbnail] but never uploaded: DummyJSON has no image upload.
     */
    val localImageUri: String? = null,
    /**
     * True for products created in this session. DummyJSON does not persist
     * them, so the server cannot update or delete them (it returns 404).
     */
    val isLocalOnly: Boolean = false,
) {
    /** What the UI should display: the local pick wins over the remote thumbnail. */
    val displayImage: String? get() = localImageUri ?: thumbnail
}

/** User-editable product fields sent to `POST /products/add` and `PUT /products/{id}`. */
data class ProductDraft(
    val title: String,
    val description: String,
    val category: String,
)

/** A product category. [slug] is the API identifier, [name] is for display. */
data class ProductCategory(
    val slug: String,
    val name: String,
)

/**
 * One page of products plus the pagination info needed to request the next one.
 *
 * [limit] is the API's `limit` field, which DummyJSON sets to the number of items
 * it actually returned (it shrinks on the last page: skip=190 returns limit=4).
 * The cursor advances by that count rather than by [products].size, so items
 * dropped during validation never cause an overlapping next request.
 */
data class ProductPage(
    val products: List<Product>,
    val total: Int,
    val skip: Int,
    val limit: Int = products.size,
) {
    val nextSkip: Int get() = skip + limit
    val hasMore: Boolean get() = limit > 0 && nextSkip < total
}
