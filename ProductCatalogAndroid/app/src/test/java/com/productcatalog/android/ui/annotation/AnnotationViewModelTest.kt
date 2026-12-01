package com.productcatalog.android.ui.annotation

import com.productcatalog.android.data.image.AnnotationExportException
import com.productcatalog.android.testutil.FakeAnnotationExporter
import com.productcatalog.android.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AnnotationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val exporter = FakeAnnotationExporter()
    private val source = "content://media/picker/0/42"
    private fun viewModel(sourceUri: String? = source) = AnnotationViewModel(sourceUri, exporter)

    private fun AnnotationViewModel.draw(vararg points: Pair<Float, Float>) {
        startStroke(NormalizedPoint(points.first().first, points.first().second))
        points.drop(1).forEach { (x, y) -> extendStroke(NormalizedPoint(x, y)) }
        endStroke()
    }

    private val AnnotationViewModel.state get() = uiState.value

    @Test
    fun `drawing adds multiple strokes in order with all their points`() {
        val vm = viewModel()

        vm.draw(0.1f to 0.1f, 0.2f to 0.2f, 0.3f to 0.3f)
        vm.draw(0.5f to 0.5f, 0.6f to 0.4f)
        vm.draw(0.9f to 0.9f) // a tap is a one-point stroke (a dot)

        assertEquals(3, vm.state.strokes.size)
        assertEquals(listOf(3, 2, 1), vm.state.strokes.map { it.points.size })
        assertEquals(NormalizedPoint(0.5f, 0.5f), vm.state.strokes[1].points.first())
        assertNull(vm.state.activeStroke)
    }

    @Test
    fun `stroke in progress is not committed until the finger lifts`() {
        val vm = viewModel()

        vm.startStroke(NormalizedPoint(0.1f, 0.1f))
        vm.extendStroke(NormalizedPoint(0.2f, 0.2f))

        assertTrue(vm.state.strokes.isEmpty())
        assertEquals(2, vm.state.activeStroke!!.points.size)
    }

    @Test
    fun `undo removes only the latest stroke`() {
        val vm = viewModel()
        vm.draw(0.1f to 0.1f, 0.2f to 0.2f)
        vm.draw(0.3f to 0.3f, 0.4f to 0.4f)
        vm.draw(0.5f to 0.5f, 0.6f to 0.6f)
        val firstTwo = vm.state.strokes.take(2)

        vm.undo()

        assertEquals(firstTwo, vm.state.strokes)
    }

    @Test
    fun `undo with no strokes does nothing`() {
        val vm = viewModel()
        vm.undo()
        assertTrue(vm.state.strokes.isEmpty())
        assertFalse(vm.state.canUndo)
    }

    @Test
    fun `clear removes all strokes`() {
        val vm = viewModel()
        vm.draw(0.1f to 0.1f, 0.2f to 0.2f)
        vm.draw(0.3f to 0.3f, 0.4f to 0.4f)

        vm.clear()

        assertTrue(vm.state.strokes.isEmpty())
        assertFalse(vm.state.canSave)
        assertFalse(vm.state.canUndo)
    }

    @Test
    fun `save exports the source with all strokes and exposes the local file URI`() = runTest {
        val vm = viewModel()
        vm.draw(0.1f to 0.1f, 0.2f to 0.2f)
        vm.draw(0.3f to 0.3f, 0.4f to 0.4f)

        vm.save()
        assertTrue(vm.state.isSaving)
        advanceUntilIdle()

        val call = exporter.calls.single()
        assertEquals(source, call.sourceUri)
        assertEquals(vm.state.strokes, call.strokes)
        assertTrue(vm.state.savedImageUri!!.startsWith("file://"))
        assertFalse(vm.state.isSaving)
    }

    @Test
    fun `save failure shows an error, keeps the strokes and allows a retry`() = runTest {
        exporter.failure = AnnotationExportException("Couldn't save the annotated image.")
        val vm = viewModel()
        vm.draw(0.1f to 0.1f, 0.2f to 0.2f)

        vm.save()
        advanceUntilIdle()

        assertEquals("Couldn't save the annotated image.", vm.state.errorMessage)
        assertNull(vm.state.savedImageUri)
        assertEquals(1, vm.state.strokes.size)
        assertTrue(vm.state.canSave)

        exporter.failure = null
        vm.save()
        advanceUntilIdle()
        assertTrue(vm.state.savedImageUri != null)
    }

    @Test
    fun `unexpected exceptions while saving are caught`() = runTest {
        exporter.failure = IllegalStateException("disk full")
        val vm = viewModel()
        vm.draw(0.1f to 0.1f, 0.2f to 0.2f)

        vm.save()
        advanceUntilIdle()

        assertEquals("Couldn't save the annotated image.", vm.state.errorMessage)
        assertFalse(vm.state.isSaving)
    }

    @Test
    fun `save is ignored while already saving or with nothing drawn`() = runTest {
        val vm = viewModel()
        vm.save() // nothing drawn
        advanceUntilIdle()
        assertTrue(exporter.calls.isEmpty())

        exporter.gate = CompletableDeferred()
        vm.draw(0.1f to 0.1f, 0.2f to 0.2f)
        vm.save()
        vm.save()
        vm.undo() // editing is locked while saving
        advanceUntilIdle()
        exporter.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, exporter.calls.size)
        assertEquals(1, exporter.calls.single().strokes.size)
    }

    @Test
    fun `cancelling never exports anything`() = runTest {
        val vm = viewModel()
        vm.draw(0.1f to 0.1f, 0.2f to 0.2f)
        assertTrue(vm.state.hasUnsavedDrawing)

        // Cancel = the screen pops without calling save().
        advanceUntilIdle()

        assertTrue(exporter.calls.isEmpty())
        assertNull(vm.state.savedImageUri)
    }

    @Test
    fun `missing image cannot be drawn on or saved`() = runTest {
        val vm = viewModel(sourceUri = null)

        vm.draw(0.1f to 0.1f, 0.2f to 0.2f)
        vm.save()
        advanceUntilIdle()

        assertFalse(vm.state.hasImage)
        assertTrue(vm.state.strokes.isEmpty())
        assertTrue(exporter.calls.isEmpty())
    }

    @Test
    fun `image that fails to load disables drawing and saving`() = runTest {
        val vm = viewModel()
        vm.onImageLoadFailed()

        vm.draw(0.1f to 0.1f, 0.2f to 0.2f)
        vm.save()
        advanceUntilIdle()

        assertTrue(vm.state.strokes.isEmpty())
        assertTrue(exporter.calls.isEmpty())
    }

    @Test
    fun `touch positions are normalized to the image and clamped to its bounds`() {
        assertEquals(NormalizedPoint(0.5f, 0.25f), NormalizedPoint.fromPosition(100f, 50f, 200f, 200f))
        assertEquals(NormalizedPoint(1f, 0f), NormalizedPoint.fromPosition(250f, -10f, 200f, 200f))
        assertNull(NormalizedPoint.fromPosition(1f, 1f, 0f, 200f))
    }

    @Test
    fun `strokes scale with the image size so screen and export stay aligned`() {
        val stroke = Stroke(points = listOf(NormalizedPoint(0.5f, 0.5f), NormalizedPoint(1f, 0f)))

        assertEquals(listOf(200f to 100f, 400f to 0f), stroke.toPixels(400f, 200f))
        assertEquals(listOf(1000f to 500f, 2000f to 0f), stroke.toPixels(2000f, 1000f))
        assertEquals(4f, stroke.widthPx(400f), 0.001f)
        assertEquals(20f, stroke.widthPx(2000f), 0.001f)
    }

}
