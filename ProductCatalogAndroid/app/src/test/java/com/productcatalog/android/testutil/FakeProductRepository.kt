package com.productcatalog.android.testutil

import com.productcatalog.android.data.model.ApiResult
import com.productcatalog.android.data.model.Product
import com.productcatalog.android.data.model.ProductCategory
import com.productcatalog.android.data.model.ProductDraft
import com.productcatalog.android.data.model.ProductPage
import com.productcatalog.android.data.repository.ProductRepository
import kotlinx.coroutines.CompletableDeferred

/**
 * In-memory ProductRepository that paginates [products] exactly like DummyJSON
 * (limit/skip/total). Individual behaviours can be overridden per test.
 */
class FakeProductRepository(
    var products: List<Product> = sampleProducts(25),
    var categories: List<ProductCategory> = listOf(
        ProductCategory("beauty", "Beauty"),
        ProductCategory("groceries", "Groceries"),
    ),
) : ProductRepository {

    data class Request(val category: String?, val limit: Int, val skip: Int)

    val requests = mutableListOf<Request>()
    var categoriesCalls = 0

    /** When set, product requests return this error instead of data. */
    var productsError: String? = null
    var categoriesError: String? = null

    /** When set, product requests suspend until it is completed. */
    var gate: CompletableDeferred<Unit>? = null

    /** Optional full override of a page response. */
    var pageOverride: ((Request) -> ApiResult<ProductPage>)? = null

    override suspend fun getProducts(limit: Int, skip: Int) = page(Request(null, limit, skip))

    override suspend fun getProductsByCategory(categorySlug: String, limit: Int, skip: Int) =
        page(Request(categorySlug, limit, skip))

    override suspend fun getCategories(): ApiResult<List<ProductCategory>> {
        categoriesCalls++
        categoriesError?.let { return ApiResult.Error(it) }
        return ApiResult.Success(categories)
    }

    // --- add / update / delete -------------------------------------------------

    val addCalls = mutableListOf<ProductDraft>()
    val updateCalls = mutableListOf<Pair<Int, ProductDraft>>()
    val deleteCalls = mutableListOf<Int>()

    var addError: String? = null
    var updateError: String? = null
    var deleteError: String? = null

    /** When set, add/update/delete suspend until it is completed. */
    var mutationGate: CompletableDeferred<Unit>? = null

    /** Mirrors DummyJSON: every add returns id = total + 1 (195 for the real data set). */
    override suspend fun addProduct(draft: ProductDraft): ApiResult<Product> {
        addCalls += draft
        mutationGate?.await()
        addError?.let { return ApiResult.Error(it) }
        return ApiResult.Success(
            Product(195, draft.title, draft.description, draft.category, 0.0, thumbnail = null, images = emptyList()),
        )
    }

    /** Mirrors DummyJSON: returns the stored product merged with the sent fields. */
    override suspend fun updateProduct(id: Int, draft: ProductDraft): ApiResult<Product> {
        updateCalls += id to draft
        mutationGate?.await()
        updateError?.let { return ApiResult.Error(it) }
        val existing = products.firstOrNull { it.id == id } ?: return ApiResult.Error("Not found", 404)
        return ApiResult.Success(
            existing.copy(title = draft.title, description = draft.description, category = draft.category),
        )
    }

    override suspend fun deleteProduct(id: Int): ApiResult<Unit> {
        deleteCalls += id
        mutationGate?.await()
        deleteError?.let { return ApiResult.Error(it) }
        return ApiResult.Success(Unit)
    }

    private suspend fun page(request: Request): ApiResult<ProductPage> {
        requests += request
        gate?.await()
        productsError?.let { return ApiResult.Error(it) }
        pageOverride?.let { return it(request) }
        val source = if (request.category == null) products else products.filter { it.category == request.category }
        return ApiResult.Success(
            ProductPage(
                products = source.drop(request.skip).take(request.limit),
                total = source.size,
                skip = request.skip,
            ),
        )
    }
}

fun product(id: Int, category: String = if (id % 2 == 0) "beauty" else "groceries") = Product(
    id = id,
    title = "Product $id",
    description = "Description $id",
    category = category,
    price = id.toDouble(),
    thumbnail = "https://cdn.dummyjson.com/$id.webp",
    images = emptyList(),
)

fun sampleProducts(count: Int) = (1..count).map { product(it) }
