package com.productcatalog.android.data.repository

import com.productcatalog.android.data.api.ApiService
import com.productcatalog.android.data.model.ApiResult
import com.productcatalog.android.data.model.Product
import com.productcatalog.android.data.model.ProductDraft
import com.productcatalog.android.data.model.ProductCategory
import com.productcatalog.android.data.model.ProductPage
import com.productcatalog.android.data.model.toCategory
import com.productcatalog.android.data.model.toProduct
import com.productcatalog.android.data.model.toProductPage
import com.productcatalog.android.data.model.toRequest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

interface ProductRepository {
    /** Fetches one page of all products. */
    suspend fun getProducts(limit: Int, skip: Int): ApiResult<ProductPage>

    /** Fetches one page of products in the category identified by [categorySlug]. */
    suspend fun getProductsByCategory(categorySlug: String, limit: Int, skip: Int): ApiResult<ProductPage>

    suspend fun getCategories(): ApiResult<List<ProductCategory>>

    /** Creates a product. The returned product reflects the API response. */
    suspend fun addProduct(draft: ProductDraft): ApiResult<Product>

    /** Updates product [id]. The returned product reflects the API response. */
    suspend fun updateProduct(id: Int, draft: ProductDraft): ApiResult<Product>

    suspend fun deleteProduct(id: Int): ApiResult<Unit>
}

class DefaultProductRepository(
    private val apiService: ApiService,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BaseRepository(ioDispatcher), ProductRepository {

    override suspend fun getProducts(limit: Int, skip: Int): ApiResult<ProductPage> =
        safeApiCall { apiService.getProducts(limit = limit, skip = skip) }
            .mapOrUnexpected { it.toProductPage(requestedSkip = skip) }

    override suspend fun getProductsByCategory(
        categorySlug: String,
        limit: Int,
        skip: Int,
    ): ApiResult<ProductPage> =
        safeApiCall { apiService.getProductsByCategory(categorySlug, limit = limit, skip = skip) }
            .mapOrUnexpected { it.toProductPage(requestedSkip = skip) }

    override suspend fun getCategories(): ApiResult<List<ProductCategory>> =
        safeApiCall { apiService.getCategories() }
            .mapOrUnexpected { dtos -> dtos.mapNotNull { it.toCategory() } }

    override suspend fun addProduct(draft: ProductDraft): ApiResult<Product> =
        safeApiCall { apiService.addProduct(draft.toRequest()) }
            .mapOrUnexpected { it.toProduct() }

    override suspend fun updateProduct(id: Int, draft: ProductDraft): ApiResult<Product> =
        safeApiCall { apiService.updateProduct(id, draft.toRequest()) }
            .mapOrUnexpected { it.toProduct() }

    override suspend fun deleteProduct(id: Int): ApiResult<Unit> =
        safeApiCall { apiService.deleteProduct(id) }
            .mapOrUnexpected { dto -> Unit.takeIf { dto.id == id } }

    /** Maps a successful result; a null mapping means the payload was unusable. */
    private inline fun <T, R> ApiResult<T>.mapOrUnexpected(transform: (T) -> R?): ApiResult<R> =
        when (this) {
            is ApiResult.Error -> this
            is ApiResult.Success -> transform(data)?.let { ApiResult.Success(it) }
                ?: ApiResult.Error(MESSAGE_UNEXPECTED_RESPONSE)
        }
}
