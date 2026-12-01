package com.productcatalog.android.ui.products

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.productcatalog.android.ProductCatalogApplication
import com.productcatalog.android.data.model.ApiResult
import com.productcatalog.android.data.model.Product
import com.productcatalog.android.data.model.ProductCategory
import com.productcatalog.android.data.model.ProductPage
import com.productcatalog.android.data.repository.ProductRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the products screen renders. */
data class ProductsUiState(
    val products: List<Product> = emptyList(),
    val categories: List<ProductCategory> = emptyList(),
    /** Slug of the selected category; null means "All categories". */
    val selectedCategory: String? = null,
    val isInitialLoading: Boolean = false,
    val initialError: String? = null,
    val isLoadingMore: Boolean = false,
    val loadMoreError: String? = null,
    val isRefreshing: Boolean = false,
    val hasMore: Boolean = true,
    val isLoadingCategories: Boolean = false,
    val categoriesError: String? = null,
    /** One-off message (e.g. a failed refresh while content is visible). */
    val message: String? = null,
    /** Products with a delete request in flight. */
    val deletingIds: Set<Int> = emptySet(),
) {
    val isEmpty: Boolean
        get() = products.isEmpty() && !isInitialLoading && !isRefreshing && initialError == null
}

/**
 * Loads products page by page (offset pagination via `limit`/`skip`) and
 * handles category filtering, refresh and retry.
 *
 * All product requests run in a single [productsJob]: a new first-page load
 * (category change, refresh, retry) cancels whatever was in flight, so a stale
 * response can never be applied to the wrong list.
 *
 * DummyJSON only simulates add/update/delete, so successful changes are kept in
 * session-only overlays ([addedProducts], [editedProducts], [deletedIds]) and
 * re-applied to every page loaded afterwards. Without that, a refresh or a
 * category switch would bring back deleted products and drop edits.
 */
class ProductViewModel(
    private val productRepository: ProductRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProductsUiState())
    val uiState: StateFlow<ProductsUiState> = _uiState.asStateFlow()

    private var productsJob: Job? = null
    private var categoriesJob: Job? = null

    /** Offset for the next page, derived from the last successful response. */
    private var nextSkip = 0

    /** Created this session, newest first. Ids are negative so they never clash with server ids. */
    private val addedProducts = mutableListOf<Product>()
    private val editedProducts = mutableMapOf<Int, Product>()
    private val deletedIds = mutableSetOf<Int>()
    private var lastLocalId = 0

    init {
        loadCategories()
        loadFirstPage(isRefresh = false)
    }

    fun selectCategory(slug: String?) {
        if (slug == _uiState.value.selectedCategory) return
        _uiState.update { it.copy(selectedCategory = slug) }
        loadFirstPage(isRefresh = false)
    }

    fun refresh() {
        if (_uiState.value.categories.isEmpty()) loadCategories()
        loadFirstPage(isRefresh = true)
    }

    fun retry() = loadFirstPage(isRefresh = false)

    fun retryCategories() = loadCategories()

    /** Called when the user nears the end of the list. Safe to call repeatedly. */
    fun loadNextPage() {
        val state = _uiState.value
        val busy = productsJob?.isActive == true
        if (busy || !state.hasMore || state.products.isEmpty() || state.loadMoreError != null) return

        val category = state.selectedCategory
        _uiState.update { it.copy(isLoadingMore = true) }
        productsJob = viewModelScope.launch {
            when (val result = fetchPage(category, skip = nextSkip)) {
                is ApiResult.Success -> {
                    val page = result.data
                    nextSkip = page.nextSkip
                    _uiState.update { current ->
                        val knownIds = current.products.mapTo(HashSet()) { it.id }
                        val newItems = withSessionChanges(page.products, category, isFirstPage = false)
                            .filter { knownIds.add(it.id) }
                        current.copy(
                            products = current.products + newItems,
                            hasMore = page.hasMore,
                            isLoadingMore = false,
                        )
                    }
                }

                is ApiResult.Error -> _uiState.update {
                    it.copy(isLoadingMore = false, loadMoreError = result.message)
                }
            }
        }
    }

    fun retryLoadMore() {
        _uiState.update { it.copy(loadMoreError = null) }
        loadNextPage()
    }

    /**
     * Adds a product returned by `POST /products/add` to the session list.
     * DummyJSON returns the same id (total + 1) for every add and cannot later
     * update or delete it, so the product gets a unique local id and is marked
     * local-only.
     */
    fun onProductAdded(product: Product) {
        val added = product.copy(id = --lastLocalId, isLocalOnly = true)
        addedProducts.add(0, added)
        _uiState.update {
            it.copy(
                products = if (it.selectedCategory.matches(added)) listOf(added) + it.products else it.products,
                message = "\"${added.title}\" added for this session. DummyJSON doesn't store new products.",
            )
        }
    }

    /** Replaces a product with the version returned by `PUT /products/{id}` (or a local edit). */
    fun onProductUpdated(product: Product) {
        if (product.isLocalOnly) {
            val index = addedProducts.indexOfFirst { it.id == product.id }
            if (index >= 0) addedProducts[index] = product
        } else {
            editedProducts[product.id] = product
        }
        _uiState.update { state ->
            state.copy(
                products = state.products.mapNotNull { existing ->
                    when {
                        existing.id != product.id -> existing
                        // Moved out of the filtered category: drop it from this view.
                        state.selectedCategory.matches(product) -> product
                        else -> null
                    }
                },
                message = "\"${product.title}\" updated for this session.",
            )
        }
    }

    /**
     * Deletes [product]. It stays visible (marked as deleting) until the API
     * confirms; on failure it is kept and an error is shown. Repeated calls for
     * a product that is already being deleted are ignored.
     */
    fun deleteProduct(product: Product) {
        if (product.id in _uiState.value.deletingIds) return
        _uiState.update { it.copy(deletingIds = it.deletingIds + product.id) }

        viewModelScope.launch {
            // Session-created products only exist here; the API would answer 404.
            val result = if (product.isLocalOnly) ApiResult.Success(Unit) else productRepository.deleteProduct(product.id)
            when (result) {
                is ApiResult.Success -> {
                    deletedIds += product.id
                    addedProducts.removeAll { it.id == product.id }
                    editedProducts.remove(product.id)
                    _uiState.update { state ->
                        state.copy(
                            products = state.products.filterNot { it.id == product.id },
                            deletingIds = state.deletingIds - product.id,
                            message = "\"${product.title}\" deleted for this session.",
                        )
                    }
                }

                is ApiResult.Error -> _uiState.update {
                    it.copy(
                        deletingIds = it.deletingIds - product.id,
                        message = "Couldn't delete \"${product.title}\". ${result.message}",
                    )
                }
            }
        }
    }

    fun onMessageShown() {
        _uiState.update { it.copy(message = null) }
    }

    /**
     * Starts again from skip=0. A category change or retry clears the list and
     * shows the full-screen loader; a refresh keeps the current list visible
     * until the new first page arrives.
     */
    private fun loadFirstPage(isRefresh: Boolean) {
        productsJob?.cancel()
        // A refresh keeps the current pagination cursor until it succeeds, so a
        // failed refresh leaves "load more" working from where it was.
        if (!isRefresh) nextSkip = 0
        val category = _uiState.value.selectedCategory

        _uiState.update {
            it.copy(
                products = if (isRefresh) it.products else emptyList(),
                isInitialLoading = !isRefresh,
                isRefreshing = isRefresh,
                initialError = null,
                isLoadingMore = false,
                loadMoreError = null,
                hasMore = if (isRefresh) it.hasMore else true,
            )
        }

        productsJob = viewModelScope.launch {
            when (val result = fetchPage(category, skip = 0)) {
                is ApiResult.Success -> {
                    val page = result.data
                    nextSkip = page.nextSkip
                    _uiState.update {
                        it.copy(
                            products = withSessionChanges(page.products, category, isFirstPage = true)
                                .distinctBy { product -> product.id },
                            hasMore = page.hasMore,
                            isInitialLoading = false,
                            isRefreshing = false,
                        )
                    }
                }

                is ApiResult.Error -> _uiState.update {
                    if (isRefresh && it.products.isNotEmpty()) {
                        // Keep the stale-but-useful list and surface a transient message.
                        it.copy(isRefreshing = false, message = result.message)
                    } else {
                        it.copy(
                            products = emptyList(),
                            isInitialLoading = false,
                            isRefreshing = false,
                            initialError = result.message,
                            hasMore = false,
                        )
                    }
                }
            }
        }
    }

    private fun loadCategories() {
        if (categoriesJob?.isActive == true) return
        _uiState.update { it.copy(isLoadingCategories = true, categoriesError = null) }
        categoriesJob = viewModelScope.launch {
            when (val result = productRepository.getCategories()) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(categories = result.data, isLoadingCategories = false)
                }

                is ApiResult.Error -> _uiState.update {
                    it.copy(isLoadingCategories = false, categoriesError = result.message)
                }
            }
        }
    }

    /** Applies this session's deletes and edits to a page, and prepends session-added products to page one. */
    private fun withSessionChanges(products: List<Product>, category: String?, isFirstPage: Boolean): List<Product> {
        val fromServer = products
            .filterNot { it.id in deletedIds }
            .mapNotNull { product ->
                val edited = editedProducts[product.id] ?: return@mapNotNull product
                edited.takeIf { category.matches(it) }
            }
        val added = if (isFirstPage) addedProducts.filter { category.matches(it) } else emptyList()
        return added + fromServer
    }

    /** A null category means "All categories". */
    private fun String?.matches(product: Product) = this == null || this == product.category

    private suspend fun fetchPage(category: String?, skip: Int): ApiResult<ProductPage> =
        if (category == null) {
            productRepository.getProducts(limit = PAGE_SIZE, skip = skip)
        } else {
            productRepository.getProductsByCategory(category, limit = PAGE_SIZE, skip = skip)
        }

    companion object {
        const val PAGE_SIZE = 10

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ProductCatalogApplication
                ProductViewModel(app.container.productRepository)
            }
        }
    }
}
