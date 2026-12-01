package com.productcatalog.android.ui.productform

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.productcatalog.android.ProductCatalogApplication
import com.productcatalog.android.data.model.ApiResult
import com.productcatalog.android.data.model.Product
import com.productcatalog.android.data.model.ProductDraft
import com.productcatalog.android.data.repository.ProductRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProductFormUiState(
    val isEditing: Boolean = false,
    val title: String = "",
    val description: String = "",
    val category: String = "",
    /** Image the user picked on this screen (content:// URI). Null keeps [currentImage]. */
    val pickedImageUri: String? = null,
    /** Image the product already has (remote thumbnail or an earlier local pick). */
    val currentImage: String? = null,
    val titleError: String? = null,
    val isSaving: Boolean = false,
    /** API failure from the last save attempt. */
    val errorMessage: String? = null,
    /** Shown when the system picker could not be opened. */
    val imagePickerError: String? = null,
    /** True when editing a product created this session, which the API cannot update. */
    val isLocalOnly: Boolean = false,
    /** Set once a save succeeds; the screen hands it to the product list and closes. */
    val savedProduct: SavedProduct? = null,
) {
    val previewImage: String? get() = pickedImageUri ?: currentImage
}

data class SavedProduct(val product: Product, val isNew: Boolean)

/**
 * Add/edit product form. [editing] is null when adding.
 *
 * Saving calls `POST /products/add` or `PUT /products/{id}` and exposes the
 * product built from the API response. The picked image is attached locally
 * only; it is never sent to the API.
 */
class ProductFormViewModel(
    private val productRepository: ProductRepository,
    private val editing: Product?,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ProductFormUiState(
            isEditing = editing != null,
            title = editing?.title.orEmpty(),
            description = editing?.description.orEmpty(),
            category = editing?.category.orEmpty(),
            currentImage = editing?.displayImage,
            isLocalOnly = editing?.isLocalOnly == true,
        ),
    )
    val uiState: StateFlow<ProductFormUiState> = _uiState.asStateFlow()

    fun onTitleChange(value: String) = _uiState.update {
        // Re-validate live only after the first failed attempt, so typing clears the error.
        it.copy(title = value, titleError = it.titleError?.let { ProductFormValidator.validateTitle(value) }, errorMessage = null)
    }

    fun onDescriptionChange(value: String) = _uiState.update { it.copy(description = value, errorMessage = null) }

    fun onCategoryChange(value: String) = _uiState.update { it.copy(category = value, errorMessage = null) }

    /** Result of the photo picker. Null means the user cancelled: the form is left as it was. */
    fun onImagePicked(uri: String?) {
        if (uri.isNullOrBlank()) return
        _uiState.update { it.copy(pickedImageUri = uri, imagePickerError = null) }
    }

    fun onImagePickerUnavailable() = _uiState.update {
        it.copy(imagePickerError = "No photo picker is available on this device.")
    }

    /**
     * The annotation editor saved a new image (a file:// URI in app storage). It
     * replaces the current selection; if the editor was cancelled this is never
     * called and the original image stays.
     */
    fun onImageAnnotated(uri: String) {
        if (uri.isBlank()) return
        _uiState.update { it.copy(pickedImageUri = uri, imagePickerError = null) }
    }

    fun clearPickedImage() = _uiState.update { it.copy(pickedImageUri = null) }

    fun save() {
        val state = _uiState.value
        if (state.isSaving || state.savedProduct != null) return

        val titleError = ProductFormValidator.validateTitle(state.title)
        if (titleError != null) {
            _uiState.update { it.copy(titleError = titleError) }
            return
        }

        val draft = ProductDraft(
            title = state.title.trim(),
            description = state.description.trim(),
            category = state.category.trim(),
        )
        _uiState.update { it.copy(isSaving = true, titleError = null, errorMessage = null) }

        viewModelScope.launch {
            val result: ApiResult<SavedProduct> = when {
                editing == null -> productRepository.addProduct(draft).map { SavedProduct(it, isNew = true) }

                // Created this session: DummyJSON never stored it (PUT would be a 404).
                editing.isLocalOnly -> ApiResult.Success(SavedProduct(editing.applyDraft(draft), isNew = false))

                else -> productRepository.updateProduct(editing.id, draft).map { fromApi ->
                    // Keep fields the API response does not carry (local image, original id).
                    SavedProduct(fromApi.copy(id = editing.id, localImageUri = editing.localImageUri), isNew = false)
                }
            }

            _uiState.update { current ->
                when (result) {
                    is ApiResult.Success -> {
                        val product = result.data.product
                        val image = current.pickedImageUri ?: product.localImageUri
                        current.copy(
                            isSaving = false,
                            savedProduct = result.data.copy(product = product.copy(localImageUri = image)),
                        )
                    }

                    is ApiResult.Error -> current.copy(isSaving = false, errorMessage = result.message)
                }
            }
        }
    }

    /** Called after the screen has delivered [ProductFormUiState.savedProduct]. */
    fun onSaveHandled() = _uiState.update { it.copy(savedProduct = null) }

    private fun Product.applyDraft(draft: ProductDraft) =
        copy(title = draft.title, description = draft.description, category = draft.category)

    private inline fun <T, R> ApiResult<T>.map(transform: (T) -> R): ApiResult<R> = when (this) {
        is ApiResult.Success -> ApiResult.Success(transform(data))
        is ApiResult.Error -> this
    }

    companion object {
        fun factory(editing: Product?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ProductCatalogApplication
                ProductFormViewModel(app.container.productRepository, editing)
            }
        }
    }
}
