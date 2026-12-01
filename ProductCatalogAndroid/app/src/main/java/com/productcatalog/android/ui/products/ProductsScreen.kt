package com.productcatalog.android.ui.products

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.productcatalog.android.R
import com.productcatalog.android.data.model.Product
import com.productcatalog.android.data.model.ProductCategory
import com.productcatalog.android.ui.components.FullScreenLoading
import com.productcatalog.android.ui.components.FullScreenMessage
import com.productcatalog.android.ui.theme.ProductCatalogTheme

/** Start loading the next page when this many items remain below the viewport. */
private const val LOAD_MORE_THRESHOLD = 3

/** Stateless products screen. State and actions come from [ProductViewModel]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductsScreen(
    uiState: ProductsUiState,
    onCategorySelected: (String?) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onRetryCategories: () -> Unit,
    onMessageShown: () -> Unit,
    onLogout: () -> Unit,
    onAddProduct: () -> Unit,
    onEditProduct: (Product) -> Unit,
    onDeleteProduct: (Product) -> Unit,
    onViewImage: (Product) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showLogoutDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            snackbarHostState.showSnackbar(it)
            onMessageShown()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Products") },
                actions = {
                    IconButton(onClick = { showLogoutDialog = true }) {
                        Icon(painter = painterResource(R.drawable.ic_logout), contentDescription = "Log out")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddProduct,
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text("Add product") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            CategoryFilterRow(
                categories = uiState.categories,
                selected = uiState.selectedCategory,
                isLoading = uiState.isLoadingCategories,
                error = uiState.categoriesError,
                onSelected = onCategorySelected,
                onRetry = onRetryCategories,
            )

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    uiState.isInitialLoading -> FullScreenLoading()

                    uiState.initialError != null -> FullScreenMessage(
                        title = "Couldn't load products",
                        message = uiState.initialError,
                        actionLabel = "Retry",
                        onAction = onRetry,
                    )

                    uiState.isEmpty -> FullScreenMessage(
                        title = "No products found",
                        message = "There are no products in this category yet.",
                    )

                    else -> ProductGrid(
                        uiState = uiState,
                        onLoadMore = onLoadMore,
                        onRetryLoadMore = onRetryLoadMore,
                        onEditProduct = onEditProduct,
                        onDeleteProduct = onDeleteProduct,
                        onViewImage = onViewImage,
                    )
                }
            }
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Log out?") },
            text = { Text("You will need to sign in again to view products.") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutDialog = false
                    onLogout()
                }) { Text("Log out") }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CategoryFilterRow(
    categories: List<ProductCategory>,
    selected: String?,
    isLoading: Boolean,
    error: String?,
    onSelected: (String?) -> Unit,
    onRetry: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        item(key = "all") {
            FilterChip(
                selected = selected == null,
                onClick = { onSelected(null) },
                label = { Text("All Categories") },
            )
        }
        items(categories, key = { it.slug }) { category ->
            FilterChip(
                selected = category.slug == selected,
                onClick = { onSelected(category.slug) },
                label = { Text(category.name) },
            )
        }
        when {
            isLoading -> item(key = "loading") {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            }

            error != null -> item(key = "error") {
                AssistChip(onClick = onRetry, label = { Text("Categories unavailable · Retry") })
            }
        }
    }
}

@Composable
private fun ProductGrid(
    uiState: ProductsUiState,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onEditProduct: (Product) -> Unit,
    onDeleteProduct: (Product) -> Unit,
    onViewImage: (Product) -> Unit,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val categoryNames = remember(uiState.categories) {
        uiState.categories.associate { it.slug to it.name }
    }

    // No explicit scroll-to-top on category change: the full-screen loader replaces
    // the grid, so a new category always starts with a fresh grid state. Doing it
    // here would also reset the restored scroll position after rotation.

    val nearEnd by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 1 - LOAD_MORE_THRESHOLD
        }
    }
    // Re-evaluated when a page finishes loading, so a short page that still leaves
    // the user near the end immediately triggers the next one. The ViewModel
    // ignores calls while a request is already running.
    LaunchedEffect(nearEnd, uiState.products.size, uiState.isLoadingMore) {
        if (nearEnd) onLoadMore()
    }

    LazyVerticalGrid(
        state = gridState,
        // One column on phones, more on tablets / landscape.
        columns = GridCells.Adaptive(minSize = 340.dp),
        // Extra bottom padding keeps the last card and footer clear of the FAB.
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(uiState.products, key = { it.id }, contentType = { "product" }) { product ->
            SwipeToDeleteProduct(
                product = product,
                categoryName = categoryNames[product.category] ?: product.category.toDisplayName(),
                isDeleting = product.id in uiState.deletingIds,
                onEdit = { onEditProduct(product) },
                onDelete = { onDeleteProduct(product) },
                onViewImage = { onViewImage(product) },
                modifier = Modifier.animateItem(),
            )
        }
        item(key = "footer", span = { GridItemSpan(maxLineSpan) }, contentType = "footer") {
            PaginationFooter(
                isLoadingMore = uiState.isLoadingMore,
                error = uiState.loadMoreError,
                hasMore = uiState.hasMore,
                onRetry = onRetryLoadMore,
            )
        }
    }
}

/**
 * Swipe a card right-to-left to delete it. The swipe only *requests* the
 * delete: the card snaps back and shows "Deleting…", and it disappears only
 * once the ViewModel removes it after the API confirms.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDeleteProduct(
    product: Product,
    categoryName: String,
    isDeleting: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onViewImage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnDelete by rememberUpdatedState(onDelete)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) currentOnDelete()
            false // never settle in the dismissed state; removal is driven by the API result
        },
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        gesturesEnabled = !isDeleting,
        modifier = modifier.semantics {
            // Swipe gestures are not accessible to everyone; expose the same actions.
            customActions = listOf(
                CustomAccessibilityAction("Edit") { onEdit(); true },
                CustomAccessibilityAction("Delete") { currentOnDelete(); true },
            )
        },
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CardDefaults.shape)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Delete",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Icon(
                        painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        },
    ) {
        ProductCard(
            product = product,
            categoryName = categoryName,
            isDeleting = isDeleting,
            onClick = onEdit,
            onImageClick = onViewImage,
        )
    }
}

@Composable
private fun PaginationFooter(
    isLoadingMore: Boolean,
    error: String?,
    hasMore: Boolean,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isLoadingMore -> CircularProgressIndicator(modifier = Modifier.size(28.dp))

            error != null -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false),
                )
                OutlinedButton(onClick = onRetry) { Text("Retry") }
            }

            !hasMore -> Text(
                text = "You've reached the end",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "home-decoration" -> "Home Decoration" (used until category names have loaded). */
private fun String.toDisplayName(): String =
    split('-').joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

@Preview(showBackground = true)
@Composable
private fun ProductsScreenPreview() {
    ProductCatalogTheme {
        ProductsScreen(
            uiState = ProductsUiState(
                categories = listOf(ProductCategory("beauty", "Beauty"), ProductCategory("groceries", "Groceries")),
                products = List(3) {
                    Product(
                        id = it,
                        title = "Product $it",
                        description = "Short description of product $it.",
                        category = "beauty",
                        price = 9.99 + it,
                        thumbnail = null,
                        images = emptyList(),
                    )
                },
                isLoadingMore = true,
            ),
            onCategorySelected = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onRefresh = {},
            onRetry = {},
            onRetryCategories = {},
            onMessageShown = {},
            onLogout = {},
            onAddProduct = {},
            onEditProduct = {},
            onDeleteProduct = {},
            onViewImage = {},
        )
    }
}
