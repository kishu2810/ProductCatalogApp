package com.productcatalog.android.data.repository

import com.productcatalog.android.data.model.ApiResult
import com.productcatalog.android.data.model.ProductCategory
import com.productcatalog.android.data.model.ProductCategoryDto
import com.productcatalog.android.data.model.ProductDraft
import com.productcatalog.android.data.model.ProductRequest
import com.productcatalog.android.data.model.ProductDto
import com.productcatalog.android.data.model.ProductResponse
import com.productcatalog.android.testutil.FakeApiService
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class ProductRepositoryTest {

    private val dispatcher = StandardTestDispatcher()
    private val api = FakeApiService()
    private val repository = DefaultProductRepository(api, dispatcher)

    private fun dto(id: Int?, title: String? = "Item $id") = ProductDto(
        id = id,
        title = title,
        description = "desc",
        category = "beauty",
        price = 9.99,
        thumbnail = "https://cdn.dummyjson.com/t.webp",
        images = listOf("https://cdn.dummyjson.com/1.webp", null, ""),
    )

    @Test
    fun `getProducts passes limit and skip and maps the page`() = runTest(dispatcher) {
        var captured: Pair<Int, Int>? = null
        api.productsHandler = { limit, skip ->
            captured = limit to skip
            ProductResponse(products = (11..20).map { dto(it) }, total = 194, skip = 10, limit = 10)
        }

        val page = (repository.getProducts(limit = 10, skip = 10) as ApiResult.Success).data

        assertEquals(10 to 10, captured)
        assertEquals((11..20).toList(), page.products.map { it.id })
        assertEquals(20, page.nextSkip)
        assertTrue(page.hasMore)
        assertEquals(listOf("https://cdn.dummyjson.com/1.webp"), page.products.first().images)
    }

    @Test
    fun `short last page reports no more products`() = runTest(dispatcher) {
        // Real DummyJSON behaviour: skip=190 returns 4 items and limit=4.
        api.productsHandler = { _, _ ->
            ProductResponse(products = (191..194).map { dto(it) }, total = 194, skip = 190, limit = 4)
        }

        val page = (repository.getProducts(limit = 10, skip = 190) as ApiResult.Success).data

        assertEquals(194, page.nextSkip)
        assertFalse(page.hasMore)
    }

    @Test
    fun `getProductsByCategory uses the category endpoint`() = runTest(dispatcher) {
        var capturedSlug: String? = null
        api.categoryProductsHandler = { slug, _, _ ->
            capturedSlug = slug
            ProductResponse(products = listOf(dto(1)), total = 1, skip = 0, limit = 1)
        }

        val page = (repository.getProductsByCategory("beauty", limit = 10, skip = 0) as ApiResult.Success).data

        assertEquals("beauty", capturedSlug)
        assertEquals(listOf(1), page.products.map { it.id })
        assertEquals("beauty", page.products.single().category)
        assertFalse(page.hasMore)
    }

    @Test
    fun `invalid products are dropped`() = runTest(dispatcher) {
        api.productsHandler = { _, _ ->
            ProductResponse(products = listOf(dto(1), dto(null), dto(3, title = " ")), total = 3, skip = 0, limit = 3)
        }

        val page = (repository.getProducts(10, 0) as ApiResult.Success).data

        assertEquals(listOf(1), page.products.map { it.id })
    }

    @Test
    fun `cursor advances by the API limit even when invalid items are dropped`() = runTest(dispatcher) {
        api.productsHandler = { _, _ ->
            ProductResponse(products = listOf(dto(1), dto(null), dto(3)), total = 30, skip = 0, limit = 3)
        }

        val page = (repository.getProducts(3, 0) as ApiResult.Success).data

        assertEquals(listOf(1, 3), page.products.map { it.id })
        assertEquals(3, page.nextSkip) // not 2, which would re-request item 3
        assertTrue(page.hasMore)
    }

    @Test
    fun `missing products array is an unexpected response`() = runTest(dispatcher) {
        api.productsHandler = { _, _ -> ProductResponse(products = null, total = 0, skip = 0, limit = 0) }

        assertEquals(
            ApiResult.Error(BaseRepository.MESSAGE_UNEXPECTED_RESPONSE),
            repository.getProducts(10, 0),
        )
    }

    @Test
    fun `http and network failures map to ApiResult errors`() = runTest(dispatcher) {
        api.productsHandler = { _, _ -> throw HttpException(Response.error<Any>(500, "".toResponseBody())) }
        assertEquals(500, (repository.getProducts(10, 0) as ApiResult.Error).code)

        api.productsHandler = { _, _ -> throw IOException("offline") }
        assertEquals(ApiResult.Error(BaseRepository.MESSAGE_NETWORK), repository.getProducts(10, 0))
    }

    @Test
    fun `categories are mapped and invalid entries dropped`() = runTest(dispatcher) {
        api.categoriesHandler = {
            listOf(
                ProductCategoryDto("beauty", "Beauty", "https://dummyjson.com/products/category/beauty"),
                ProductCategoryDto("mens-shirts", null, null),
                ProductCategoryDto(null, "Broken", null),
            )
        }

        val result = repository.getCategories()

        assertEquals(
            ApiResult.Success(listOf(ProductCategory("beauty", "Beauty"), ProductCategory("mens-shirts", "mens-shirts"))),
            result,
        )
    }

    @Test
    fun `category failure maps to error`() = runTest(dispatcher) {
        api.categoriesHandler = { throw IOException("offline") }

        assertEquals(ApiResult.Error(BaseRepository.MESSAGE_NETWORK), repository.getCategories())
    }

    @Test
    fun `addProduct posts trimmed fields and maps the echoed product`() = runTest(dispatcher) {
        var sent: ProductRequest? = null
        api.addHandler = { request ->
            sent = request
            ProductDto(195, request.title, request.description, request.category, null, null, null)
        }

        val result = repository.addProduct(ProductDraft(" Lamp ", " Warm ", "furniture"))

        assertEquals(ProductRequest("Lamp", "Warm", "furniture"), sent)
        val product = (result as ApiResult.Success).data
        assertEquals(195, product.id)
        assertEquals("Lamp", product.title)
    }

    @Test
    fun `updateProduct sends the id and maps the merged product`() = runTest(dispatcher) {
        var sentId: Int? = null
        api.updateHandler = { id, request ->
            sentId = id
            dto(id).copy(title = request.title)
        }

        val result = repository.updateProduct(7, ProductDraft("Renamed", "", "beauty"))

        assertEquals(7, sentId)
        assertEquals("Renamed", (result as ApiResult.Success).data.title)
    }

    @Test
    fun `update of an unknown product maps 404 to an error`() = runTest(dispatcher) {
        api.updateHandler = { _, _ -> throw HttpException(Response.error<Any>(404, "".toResponseBody())) }

        val result = repository.updateProduct(195, ProductDraft("x", "", "")) as ApiResult.Error

        assertEquals(404, result.code)
    }

    @Test
    fun `deleteProduct succeeds when the API confirms the id and maps failures`() = runTest(dispatcher) {
        api.deleteHandler = { id -> dto(id) }
        assertEquals(ApiResult.Success(Unit), repository.deleteProduct(5))

        api.deleteHandler = { throw IOException("offline") }
        assertEquals(ApiResult.Error(BaseRepository.MESSAGE_NETWORK), repository.deleteProduct(5))
    }
}
