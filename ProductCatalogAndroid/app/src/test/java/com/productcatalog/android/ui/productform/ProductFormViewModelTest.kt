package com.productcatalog.android.ui.productform

import com.productcatalog.android.data.model.Product
import com.productcatalog.android.data.model.ProductDraft
import com.productcatalog.android.testutil.FakeProductRepository
import com.productcatalog.android.testutil.MainDispatcherRule
import com.productcatalog.android.testutil.product
import com.productcatalog.android.testutil.sampleProducts
import com.productcatalog.android.ui.products.ProductViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProductFormViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeProductRepository(products = sampleProducts(25))

    private fun addForm() = ProductFormViewModel(repository, editing = null)
    private fun editForm(product: Product) = ProductFormViewModel(repository, editing = product)

    /** Hands a saved product to the list exactly like AppNavHost does. */
    private fun ProductViewModel.receive(form: ProductFormViewModel) {
        val saved = form.uiState.value.savedProduct ?: return
        if (saved.isNew) onProductAdded(saved.product) else onProductUpdated(saved.product)
    }

    // --- validation ---------------------------------------------------------------

    @Test
    fun `empty or blank product name is rejected without calling the API`() = runTest {
        val form = addForm()

        form.onTitleChange("   ")
        form.save()
        advanceUntilIdle()

        assertEquals("Product name is required.", form.uiState.value.titleError)
        assertFalse(form.uiState.value.isSaving)
        assertNull(form.uiState.value.savedProduct)
        assertTrue(repository.addCalls.isEmpty())

        // Typing a valid name clears the error.
        form.onTitleChange("Lamp")
        assertNull(form.uiState.value.titleError)
    }

    @Test
    fun `validator rejects empty and overly long names`() {
        assertEquals("Product name is required.", ProductFormValidator.validateTitle(""))
        assertNotNull(ProductFormValidator.validateTitle("x".repeat(ProductFormValidator.MAX_TITLE_LENGTH + 1)))
        assertNull(ProductFormValidator.validateTitle("  Desk lamp  "))
    }

    // --- add -----------------------------------------------------------------------

    @Test
    fun `successful add sends trimmed fields and updates the product list`() = runTest {
        val list = ProductViewModel(repository)
        advanceUntilIdle()
        val form = addForm()

        form.onTitleChange("  Desk lamp ")
        form.onDescriptionChange("Warm light")
        form.onCategoryChange("furniture")
        form.onImagePicked("content://media/picker/0/42")
        form.save()
        assertTrue(form.uiState.value.isSaving)
        advanceUntilIdle()

        assertEquals(listOf(ProductDraft("Desk lamp", "Warm light", "furniture")), repository.addCalls)
        val saved = form.uiState.value.savedProduct!!
        assertTrue(saved.isNew)
        assertEquals("content://media/picker/0/42", saved.product.localImageUri)

        list.receive(form)
        val first = list.uiState.value.products.first()
        assertEquals("Desk lamp", first.title)
        assertTrue(first.isLocalOnly)
        assertEquals("content://media/picker/0/42", first.displayImage)
        assertEquals(11, list.uiState.value.products.size)
    }

    @Test
    fun `failed add shows the API error and does not update the list`() = runTest {
        val list = ProductViewModel(repository)
        advanceUntilIdle()
        val before = list.uiState.value.products
        repository.addError = "Server error. Please try again later."
        val form = addForm()

        form.onTitleChange("Desk lamp")
        form.save()
        advanceUntilIdle()
        list.receive(form)

        assertEquals("Server error. Please try again later.", form.uiState.value.errorMessage)
        assertFalse(form.uiState.value.isSaving)
        assertNull(form.uiState.value.savedProduct)
        assertEquals("Desk lamp", form.uiState.value.title) // input kept for another attempt
        assertEquals(before, list.uiState.value.products)
    }

    @Test
    fun `save is ignored while a request is in flight`() = runTest {
        repository.mutationGate = CompletableDeferred()
        val form = addForm()
        form.onTitleChange("Desk lamp")

        form.save()
        form.save()
        advanceUntilIdle()
        repository.mutationGate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repository.addCalls.size)
    }

    // --- edit ----------------------------------------------------------------------

    @Test
    fun `edit form is prepopulated with the product's current values`() {
        val form = editForm(product(3))

        with(form.uiState.value) {
            assertTrue(isEditing)
            assertEquals("Product 3", title)
            assertEquals("Description 3", description)
            assertEquals("groceries", category)
            assertEquals("https://cdn.dummyjson.com/3.webp", previewImage)
        }
    }

    @Test
    fun `successful edit sends PUT for that id and updates only that product`() = runTest {
        val list = ProductViewModel(repository)
        advanceUntilIdle()
        val form = editForm(list.uiState.value.products.first { it.id == 4 })

        form.onTitleChange("Renamed")
        form.onDescriptionChange("New description")
        form.save()
        advanceUntilIdle()
        list.receive(form)

        assertEquals(4, repository.updateCalls.single().first)
        val products = list.uiState.value.products
        val edited = products.single { it.id == 4 }
        assertEquals("Renamed", edited.title)
        assertEquals("New description", edited.description)
        assertEquals(4.0, edited.price, 0.0) // untouched fields come from the API response
        assertEquals(products.filter { it.id != 4 }, sampleProducts(10).filter { it.id != 4 })
    }

    @Test
    fun `failed edit keeps the form input and leaves the list unchanged`() = runTest {
        val list = ProductViewModel(repository)
        advanceUntilIdle()
        val before = list.uiState.value.products
        repository.updateError = "Network error. Please check your connection."
        val form = editForm(before.first { it.id == 4 })

        form.onTitleChange("Renamed")
        form.save()
        advanceUntilIdle()
        list.receive(form)

        assertEquals("Network error. Please check your connection.", form.uiState.value.errorMessage)
        assertEquals("Renamed", form.uiState.value.title)
        assertEquals(before, list.uiState.value.products)
        assertEquals("Product 4", list.uiState.value.products.single { it.id == 4 }.title)
    }

    @Test
    fun `editing a session-created product applies locally without calling the API`() = runTest {
        // DummyJSON would answer 404 for a product it never stored.
        val local = product(-1).copy(isLocalOnly = true, localImageUri = "content://img/1")
        val form = editForm(local)

        form.onTitleChange("Local rename")
        form.save()
        advanceUntilIdle()

        assertTrue(repository.updateCalls.isEmpty())
        val saved = form.uiState.value.savedProduct!!.product
        assertEquals("Local rename", saved.title)
        assertEquals(-1, saved.id)
        assertEquals("content://img/1", saved.localImageUri)
    }

    // --- image picker ----------------------------------------------------------------

    @Test
    fun `cancelling the image picker leaves the form unchanged`() = runTest {
        val form = editForm(product(2))
        form.onTitleChange("Edited title")
        form.onImagePicked("content://media/picker/0/7")
        val before = form.uiState.value

        form.onImagePicked(null) // user backed out of the picker
        form.onImagePicked("")

        assertEquals(before, form.uiState.value)
        assertEquals("content://media/picker/0/7", form.uiState.value.previewImage)
    }

    @Test
    fun `cancelling the picker with no prior selection keeps the existing image`() {
        val form = editForm(product(2))

        form.onImagePicked(null)

        assertNull(form.uiState.value.pickedImageUri)
        assertEquals("https://cdn.dummyjson.com/2.webp", form.uiState.value.previewImage)
    }

    @Test
    fun `unavailable picker shows a message and keeps the form usable`() = runTest {
        val form = addForm()
        form.onTitleChange("Desk lamp")

        form.onImagePickerUnavailable()
        assertNotNull(form.uiState.value.imagePickerError)

        form.save()
        advanceUntilIdle()
        assertNotNull(form.uiState.value.savedProduct)
        assertNull(form.uiState.value.savedProduct!!.product.localImageUri)
    }

    @Test
    fun `removing the picked image falls back to the existing one`() {
        val form = editForm(product(2))
        form.onImagePicked("content://media/picker/0/7")

        form.clearPickedImage()

        assertEquals("https://cdn.dummyjson.com/2.webp", form.uiState.value.previewImage)
    }

    // --- annotation ------------------------------------------------------------------

    @Test
    fun `saved annotation replaces the preview and is attached to the saved product`() = runTest {
        val form = addForm()
        form.onTitleChange("Desk lamp")
        form.onImagePicked("content://media/picker/0/42")

        form.onImageAnnotated("file:///data/user/0/app/files/annotations/annotated_1.png")
        form.save()
        advanceUntilIdle()

        assertEquals("file:///data/user/0/app/files/annotations/annotated_1.png", form.uiState.value.previewImage)
        assertEquals(
            "file:///data/user/0/app/files/annotations/annotated_1.png",
            form.uiState.value.savedProduct!!.product.localImageUri,
        )
        // Only the title/description/category are sent to the API, never the image.
        assertEquals(ProductDraft("Desk lamp", "", ""), repository.addCalls.single())
    }

    @Test
    fun `cancelled annotation leaves the original image untouched`() {
        val form = editForm(product(2))
        form.onImagePicked("content://media/picker/0/42")
        val before = form.uiState.value

        // Cancelling the editor delivers no result; a blank result is ignored too.
        form.onImageAnnotated("")

        assertEquals(before, form.uiState.value)
        assertEquals("content://media/picker/0/42", form.uiState.value.previewImage)
    }

    @Test
    fun `removing an annotated image falls back to the product's existing image`() {
        val form = editForm(product(2))
        form.onImageAnnotated("file:///annotations/annotated_1.png")

        form.clearPickedImage()

        assertEquals("https://cdn.dummyjson.com/2.webp", form.uiState.value.previewImage)
    }
}
