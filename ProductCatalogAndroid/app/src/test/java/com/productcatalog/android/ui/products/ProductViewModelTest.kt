package com.productcatalog.android.ui.products

import com.productcatalog.android.data.model.ApiResult
import com.productcatalog.android.data.model.ProductPage
import com.productcatalog.android.testutil.FakeProductRepository
import com.productcatalog.android.testutil.MainDispatcherRule
import com.productcatalog.android.testutil.product
import com.productcatalog.android.testutil.sampleProducts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProductViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeProductRepository(products = sampleProducts(25))

    private fun createViewModel() = ProductViewModel(repository)

    private val ProductViewModel.state get() = uiState.value
    private val ProductViewModel.ids get() = uiState.value.products.map { it.id }

    @Test
    fun `initial load fetches first page of 10 and categories`() = runTest {
        val viewModel = createViewModel()
        assertTrue(viewModel.state.isInitialLoading)

        advanceUntilIdle()

        assertEquals((1..10).toList(), viewModel.ids)
        assertFalse(viewModel.state.isInitialLoading)
        assertTrue(viewModel.state.hasMore)
        assertEquals(2, viewModel.state.categories.size)
        assertEquals(listOf(FakeProductRepository.Request(null, 10, 0)), repository.requests)
    }

    @Test
    fun `loadNextPage appends the next page using skip`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.loadNextPage()
        advanceUntilIdle()

        assertEquals((1..20).toList(), viewModel.ids)
        assertEquals(listOf(0, 10), repository.requests.map { it.skip })
        assertTrue(viewModel.state.hasMore)
    }

    @Test
    fun `pagination stops when all products are loaded`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.loadNextPage(); advanceUntilIdle() // 11..20
        viewModel.loadNextPage(); advanceUntilIdle() // 21..25 (short last page)
        assertFalse(viewModel.state.hasMore)

        viewModel.loadNextPage(); advanceUntilIdle() // must be ignored

        assertEquals((1..25).toList(), viewModel.ids)
        assertEquals(listOf(0, 10, 20), repository.requests.map { it.skip })
    }

    @Test
    fun `pagination never appends duplicate product ids`() = runTest {
        // Simulate a backend whose data shifted: page 2 overlaps page 1.
        repository.pageOverride = { request ->
            val ids = if (request.skip == 0) 1..10 else 8..17
            ApiResult.Success(ProductPage(ids.map { product(it) }, total = 30, skip = request.skip))
        }
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.loadNextPage()
        advanceUntilIdle()

        assertEquals((1..17).toList(), viewModel.ids)
        assertEquals(viewModel.ids.size, viewModel.ids.toSet().size)
    }

    @Test
    fun `duplicate pagination requests are ignored while one is running`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        repository.gate = CompletableDeferred()

        viewModel.loadNextPage()
        viewModel.loadNextPage()
        viewModel.loadNextPage()
        advanceUntilIdle()
        assertTrue(viewModel.state.isLoadingMore)

        repository.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(0, 10), repository.requests.map { it.skip })
        assertFalse(viewModel.state.isLoadingMore)
        assertEquals(20, viewModel.ids.size)
    }

    @Test
    fun `selecting a category resets pagination and loads it from the start`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.loadNextPage()
        advanceUntilIdle()

        viewModel.selectCategory("beauty")
        // Previous list is cleared immediately while the new category loads.
        assertTrue(viewModel.state.products.isEmpty())
        assertTrue(viewModel.state.isInitialLoading)
        advanceUntilIdle()

        assertEquals("beauty", viewModel.state.selectedCategory)
        assertEquals(FakeProductRepository.Request("beauty", 10, 0), repository.requests.last())
        assertTrue(viewModel.state.products.all { it.category == "beauty" })
        assertEquals((2..20 step 2).toList(), viewModel.ids)

        viewModel.loadNextPage()
        advanceUntilIdle()
        assertEquals(FakeProductRepository.Request("beauty", 10, 10), repository.requests.last())
        assertEquals((2..24 step 2).toList(), viewModel.ids)
        assertFalse(viewModel.state.hasMore)
    }

    @Test
    fun `selecting All categories after a filter uses the unfiltered endpoint`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.selectCategory("groceries")
        advanceUntilIdle()

        viewModel.selectCategory(null)
        advanceUntilIdle()

        assertNull(viewModel.state.selectedCategory)
        assertEquals(FakeProductRepository.Request(null, 10, 0), repository.requests.last())
        assertEquals((1..10).toList(), viewModel.ids)
    }

    @Test
    fun `category change while a page is loading discards the stale response`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        repository.gate = CompletableDeferred()
        viewModel.loadNextPage()
        advanceUntilIdle()

        viewModel.selectCategory("beauty")
        repository.gate!!.complete(Unit)
        advanceUntilIdle()

        assertTrue(viewModel.state.products.all { it.category == "beauty" })
        assertFalse(viewModel.state.isLoadingMore)
    }

    @Test
    fun `category API failure exposes error but products still load`() = runTest {
        repository.categoriesError = "Network error. Please check your connection."
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals("Network error. Please check your connection.", viewModel.state.categoriesError)
        assertTrue(viewModel.state.categories.isEmpty())
        assertEquals(10, viewModel.state.products.size)

        repository.categoriesError = null
        viewModel.retryCategories()
        advanceUntilIdle()

        assertNull(viewModel.state.categoriesError)
        assertEquals(2, viewModel.state.categories.size)
    }

    @Test
    fun `initial load error is shown and retry recovers`() = runTest {
        repository.productsError = "Server error. Please try again later."
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals("Server error. Please try again later.", viewModel.state.initialError)
        assertTrue(viewModel.state.products.isEmpty())
        assertFalse(viewModel.state.isEmpty) // error state, not empty state

        repository.productsError = null
        viewModel.retry()
        advanceUntilIdle()

        assertNull(viewModel.state.initialError)
        assertEquals((1..10).toList(), viewModel.ids)
    }

    @Test
    fun `pagination error keeps loaded products and retryLoadMore resumes`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        repository.productsError = "Network error. Please check your connection."

        viewModel.loadNextPage()
        advanceUntilIdle()
        assertEquals(10, viewModel.state.products.size)
        assertEquals("Network error. Please check your connection.", viewModel.state.loadMoreError)

        // Scrolling again does not hammer the API while the error is shown.
        viewModel.loadNextPage()
        advanceUntilIdle()
        assertEquals(2, repository.requests.size)

        repository.productsError = null
        viewModel.retryLoadMore()
        advanceUntilIdle()
        assertNull(viewModel.state.loadMoreError)
        assertEquals((1..20).toList(), viewModel.ids)
        assertEquals(10, repository.requests.last().skip)
    }

    @Test
    fun `refresh reloads from the first page and replaces the list`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.loadNextPage()
        advanceUntilIdle()

        viewModel.refresh()
        assertTrue(viewModel.state.isRefreshing)
        assertEquals(20, viewModel.state.products.size) // list stays visible while refreshing
        advanceUntilIdle()

        assertFalse(viewModel.state.isRefreshing)
        assertEquals((1..10).toList(), viewModel.ids)
        assertEquals(0, repository.requests.last().skip)
    }

    @Test
    fun `failed refresh keeps the list and pagination cursor`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        repository.productsError = "Network error. Please check your connection."

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals((1..10).toList(), viewModel.ids)
        assertEquals("Network error. Please check your connection.", viewModel.state.message)
        assertNull(viewModel.state.initialError)

        repository.productsError = null
        viewModel.onMessageShown()
        viewModel.loadNextPage()
        advanceUntilIdle()
        assertEquals(10, repository.requests.last().skip)
        assertNull(viewModel.state.message)
    }

    @Test
    fun `empty category shows empty state`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.selectCategory("unknown")
        advanceUntilIdle()

        assertTrue(viewModel.state.isEmpty)
        assertFalse(viewModel.state.hasMore)
    }

    // --- session add / edit / delete ---------------------------------------------

    @Test
    fun `successful delete removes the product`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.deleteProduct(product(3))
        assertTrue(3 in viewModel.state.deletingIds)
        assertTrue(3 in viewModel.ids) // still visible until the API confirms
        advanceUntilIdle()

        assertEquals(listOf(3), repository.deleteCalls)
        assertFalse(3 in viewModel.ids)
        assertTrue(viewModel.state.deletingIds.isEmpty())
    }

    @Test
    fun `failed delete keeps the product and shows an error`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        repository.deleteError = "Server error. Please try again later."

        viewModel.deleteProduct(product(3))
        advanceUntilIdle()

        assertEquals((1..10).toList(), viewModel.ids)
        assertTrue(viewModel.state.deletingIds.isEmpty())
        assertEquals("Couldn't delete \"Product 3\". Server error. Please try again later.", viewModel.state.message)
    }

    @Test
    fun `duplicate delete requests for the same product are ignored`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        repository.mutationGate = CompletableDeferred()

        viewModel.deleteProduct(product(3))
        viewModel.deleteProduct(product(3))
        advanceUntilIdle()
        repository.mutationGate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(3), repository.deleteCalls)
    }

    @Test
    fun `deleting a session-created product does not call the API`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onProductAdded(product(195))
        val added = viewModel.state.products.first()

        viewModel.deleteProduct(added)
        advanceUntilIdle()

        assertTrue(repository.deleteCalls.isEmpty())
        assertEquals((1..10).toList(), viewModel.ids)
    }

    @Test
    fun `deleting does not disturb pagination`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.deleteProduct(product(3))
        advanceUntilIdle()

        viewModel.loadNextPage()
        advanceUntilIdle()

        assertEquals(10, repository.requests.last().skip)
        assertEquals((1..20).filter { it != 3 }, viewModel.ids)
    }

    @Test
    fun `added products get unique ids even though the API always returns 195`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onProductAdded(product(195).copy(title = "First"))
        viewModel.onProductAdded(product(195).copy(title = "Second"))

        val added = viewModel.state.products.take(2)
        assertEquals(listOf("Second", "First"), added.map { it.title })
        assertEquals(2, added.map { it.id }.toSet().size)
        assertTrue(added.all { it.isLocalOnly && it.id < 0 })
    }

    @Test
    fun `added product is hidden when the active category does not match`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.selectCategory("beauty")
        advanceUntilIdle()

        viewModel.onProductAdded(product(195, category = "furniture"))

        assertTrue(viewModel.state.products.all { it.category == "beauty" })
    }

    @Test
    fun `session changes survive refresh and category switches`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onProductAdded(product(195, category = "beauty").copy(title = "New"))
        viewModel.onProductUpdated(product(2).copy(title = "Edited 2"))
        viewModel.deleteProduct(product(4))
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()
        assertEquals("New", viewModel.state.products.first().title)
        assertEquals("Edited 2", viewModel.state.products.single { it.id == 2 }.title)
        assertFalse(4 in viewModel.ids)

        viewModel.selectCategory("beauty")
        advanceUntilIdle()
        assertEquals("New", viewModel.state.products.first().title)
        assertEquals("Edited 2", viewModel.state.products.single { it.id == 2 }.title)
        assertFalse(4 in viewModel.ids)
    }

    @Test
    fun `editing a product into another category removes it from the filtered view`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.selectCategory("beauty")
        advanceUntilIdle()

        viewModel.onProductUpdated(product(2).copy(category = "groceries"))

        assertFalse(2 in viewModel.ids)
    }
}
