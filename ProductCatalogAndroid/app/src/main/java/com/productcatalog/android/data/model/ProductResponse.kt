package com.productcatalog.android.data.model

import com.google.gson.annotations.SerializedName

/*
 * Network (Gson) models for the DummyJSON product endpoints.
 *
 * Fields are nullable because Gson does not enforce Kotlin nullability. The
 * mappers below validate the payload and convert it into the app's models.
 */

/** Response of `GET /products` and `GET /products/category/{slug}`. */
data class ProductResponse(
    @SerializedName("products") val products: List<ProductDto>?,
    @SerializedName("total") val total: Int?,
    @SerializedName("skip") val skip: Int?,
    @SerializedName("limit") val limit: Int?,
)

data class ProductDto(
    @SerializedName("id") val id: Int?,
    @SerializedName("title") val title: String?,
    @SerializedName("description") val description: String?,
    @SerializedName("category") val category: String?,
    @SerializedName("price") val price: Double?,
    @SerializedName("thumbnail") val thumbnail: String?,
    @SerializedName("images") val images: List<String?>?,
)

/** Element of `GET /products/categories`. */
data class ProductCategoryDto(
    @SerializedName("slug") val slug: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("url") val url: String?,
)

/** Body of `POST /products/add` and `PUT /products/{id}`. Images are never sent. */
data class ProductRequest(
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String,
    @SerializedName("category") val category: String,
)

fun ProductDraft.toRequest() = ProductRequest(
    title = title.trim(),
    description = description.trim(),
    category = category.trim(),
)

/** Products missing an id or title are dropped rather than shown half-empty. */
fun ProductDto.toProduct(): Product? {
    if (id == null || title.isNullOrBlank()) return null
    return Product(
        id = id,
        title = title,
        description = description.orEmpty(),
        category = category.orEmpty(),
        price = price ?: 0.0,
        thumbnail = thumbnail?.takeIf { it.isNotBlank() },
        images = images.orEmpty().filterNotNull().filter { it.isNotBlank() },
    )
}

/**
 * Converts a response to a [ProductPage], or returns null when the payload is
 * structurally unusable (no product list or no total).
 */
fun ProductResponse.toProductPage(requestedSkip: Int): ProductPage? {
    val items = products ?: return null
    val totalCount = total ?: return null
    return ProductPage(
        products = items.mapNotNull { it.toProduct() },
        total = totalCount,
        skip = skip ?: requestedSkip,
        // Never trust a limit larger than what was actually sent.
        limit = (limit ?: items.size).coerceIn(0, items.size),
    )
}

fun ProductCategoryDto.toCategory(): ProductCategory? {
    if (slug.isNullOrBlank()) return null
    return ProductCategory(slug = slug, name = name?.takeIf { it.isNotBlank() } ?: slug)
}
