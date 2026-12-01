package com.productcatalog.android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.productcatalog.android.ui.annotation.AnnotationScreen
import com.productcatalog.android.ui.annotation.AnnotationViewModel
import com.productcatalog.android.ui.auth.AuthViewModel
import com.productcatalog.android.ui.imageviewer.ImageViewerScreen
import com.productcatalog.android.ui.auth.LoginScreen
import com.productcatalog.android.ui.productform.ProductFormScreen
import com.productcatalog.android.ui.productform.ProductFormViewModel
import com.productcatalog.android.ui.products.ProductViewModel
import com.productcatalog.android.ui.products.ProductsScreen

/**
 * App navigation graph. Navigation reacts to [AuthViewModel.isAuthenticated]:
 * logging in replaces the back stack with Products, logging out replaces it with Login,
 * so the user can never "back" into a screen from the other session state.
 */
@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    authViewModel: AuthViewModel = viewModel(factory = AuthViewModel.Factory),
) {
    val isAuthenticated by authViewModel.isAuthenticated.collectAsStateWithLifecycle()

    // Decided once: restored sessions start on Products, otherwise on Login.
    val startDestination = remember {
        if (authViewModel.isAuthenticated.value) Destination.Products.route else Destination.Login.route
    }

    LaunchedEffect(isAuthenticated) {
        val target = if (isAuthenticated) Destination.Products.route else Destination.Login.route
        // Only switch when the current screen belongs to the other session state, so
        // authenticated screens other than Products (e.g. the product form) survive
        // recreation such as rotation.
        val onLoginScreen = navController.currentDestination?.route == Destination.Login.route
        if (isAuthenticated == onLoginScreen) {
            navController.navigate(target) {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
    ) {
        composable(Destination.Login.route) {
            val uiState by authViewModel.uiState.collectAsStateWithLifecycle()
            LoginScreen(
                uiState = uiState,
                onUsernameChange = authViewModel::onUsernameChange,
                onPasswordChange = authViewModel::onPasswordChange,
                onLoginClick = authViewModel::login,
            )
        }

        composable(Destination.Products.route) { backStackEntry ->
            // Scoped to this back-stack entry: logging out pops it, so the next
            // session starts with a fresh product list.
            val productViewModel: ProductViewModel = viewModel(factory = ProductViewModel.Factory)
            val uiState by productViewModel.uiState.collectAsStateWithLifecycle()
            ProductsScreen(
                uiState = uiState,
                onCategorySelected = productViewModel::selectCategory,
                onLoadMore = productViewModel::loadNextPage,
                onRetryLoadMore = productViewModel::retryLoadMore,
                onRefresh = productViewModel::refresh,
                onRetry = productViewModel::retry,
                onRetryCategories = productViewModel::retryCategories,
                onMessageShown = productViewModel::onMessageShown,
                onLogout = authViewModel::logout,
                onAddProduct = {
                    backStackEntry.ifResumed { navController.navigate(Destination.ProductForm.add()) }
                },
                onEditProduct = { product ->
                    backStackEntry.ifResumed { navController.navigate(Destination.ProductForm.edit(product.id)) }
                },
                onDeleteProduct = productViewModel::deleteProduct,
                onViewImage = { product ->
                    product.displayImage?.let { image ->
                        backStackEntry.ifResumed {
                            navController.navigate(Destination.ImageViewer.create(image, product.title))
                        }
                    }
                },
            )
        }

        composable(
            route = Destination.ProductForm.route,
            arguments = listOf(
                navArgument(Destination.ARG_PRODUCT_ID) {
                    type = NavType.StringType
                    nullable = true
                },
            ),
        ) { backStackEntry ->
            // Share the list's ViewModel so a saved product lands in the same session list.
            val productsEntry = remember(backStackEntry) {
                navController.getBackStackEntry(Destination.Products.route)
            }
            val productViewModel: ProductViewModel = viewModel(productsEntry, factory = ProductViewModel.Factory)
            val productsState by productViewModel.uiState.collectAsStateWithLifecycle()

            val productId = backStackEntry.arguments?.getString(Destination.ARG_PRODUCT_ID)?.toIntOrNull()
            val editing = remember(productId) {
                productId?.let { id -> productViewModel.uiState.value.products.firstOrNull { it.id == id } }
            }
            if (productId != null && editing == null) {
                // The product is no longer in the list (e.g. deleted, or state was lost).
                LaunchedEffect(Unit) { navController.popBackStack() }
                return@composable
            }

            val formViewModel: ProductFormViewModel = viewModel(factory = ProductFormViewModel.factory(editing))
            val formState by formViewModel.uiState.collectAsStateWithLifecycle()

            // Result from the annotation editor. Absent when it was cancelled, so the
            // form keeps its original image.
            val annotatedImage by backStackEntry.savedStateHandle
                .getStateFlow<String?>(Destination.RESULT_ANNOTATED_IMAGE, null)
                .collectAsStateWithLifecycle()
            LaunchedEffect(annotatedImage) {
                annotatedImage?.let { uri ->
                    formViewModel.onImageAnnotated(uri)
                    backStackEntry.savedStateHandle.remove<String>(Destination.RESULT_ANNOTATED_IMAGE)
                }
            }

            LaunchedEffect(formState.savedProduct) {
                val saved = formState.savedProduct ?: return@LaunchedEffect
                if (saved.isNew) productViewModel.onProductAdded(saved.product) else productViewModel.onProductUpdated(saved.product)
                formViewModel.onSaveHandled()
                navController.popBackStack()
            }

            ProductFormScreen(
                uiState = formState,
                categories = productsState.categories,
                onTitleChange = formViewModel::onTitleChange,
                onDescriptionChange = formViewModel::onDescriptionChange,
                onCategoryChange = formViewModel::onCategoryChange,
                onImagePicked = formViewModel::onImagePicked,
                onImagePickerUnavailable = formViewModel::onImagePickerUnavailable,
                onClearImage = formViewModel::clearPickedImage,
                onAnnotateImage = { source ->
                    backStackEntry.ifResumed { navController.navigate(Destination.Annotation.create(source)) }
                },
                onViewImage = { image ->
                    backStackEntry.ifResumed {
                        navController.navigate(
                            Destination.ImageViewer.create(image, formState.title.ifBlank { "Product image" }),
                        )
                    }
                },
                onSave = formViewModel::save,
                onCancel = { backStackEntry.ifResumed { navController.popBackStack() } },
            )
        }

        composable(
            route = Destination.Annotation.route,
            arguments = listOf(
                navArgument(Destination.ARG_SOURCE) {
                    type = NavType.StringType
                    nullable = true
                },
            ),
        ) { backStackEntry ->
            val source = backStackEntry.arguments?.getString(Destination.ARG_SOURCE)
            val annotationViewModel: AnnotationViewModel = viewModel(factory = AnnotationViewModel.factory(source))
            val uiState by annotationViewModel.uiState.collectAsStateWithLifecycle()
            AnnotationScreen(
                uiState = uiState,
                onStrokeStart = annotationViewModel::startStroke,
                onStrokeMove = annotationViewModel::extendStroke,
                onStrokeEnd = annotationViewModel::endStroke,
                onUndo = annotationViewModel::undo,
                onClear = annotationViewModel::clear,
                onSave = annotationViewModel::save,
                onCancel = { backStackEntry.ifResumed { navController.popBackStack() } },
                onImageLoadFailed = annotationViewModel::onImageLoadFailed,
                onErrorShown = annotationViewModel::onErrorShown,
                onSaved = { uri ->
                    backStackEntry.ifResumed {
                        navController.previousBackStackEntry?.savedStateHandle
                            ?.set(Destination.RESULT_ANNOTATED_IMAGE, uri)
                        navController.popBackStack()
                    }
                },
            )
        }

        composable(
            route = Destination.ImageViewer.route,
            arguments = listOf(
                navArgument(Destination.ARG_IMAGE) { type = NavType.StringType },
                navArgument(Destination.ARG_TITLE) {
                    type = NavType.StringType
                    defaultValue = "Product image"
                },
            ),
        ) { backStackEntry ->
            val args = backStackEntry.arguments
            ImageViewerScreen(
                imageUri = args?.getString(Destination.ARG_IMAGE).orEmpty(),
                title = args?.getString(Destination.ARG_TITLE) ?: "Product image",
                onBack = { backStackEntry.ifResumed { navController.popBackStack() } },
            )
        }
    }
}

/**
 * Runs [action] only while this entry is the resumed, on-screen destination.
 * Drops repeated taps that arrive while a navigation transition is running,
 * so a double tap cannot open two forms or pop the list off the stack.
 */
private inline fun NavBackStackEntry.ifResumed(action: () -> Unit) {
    if (lifecycle.currentState == Lifecycle.State.RESUMED) action()
}
