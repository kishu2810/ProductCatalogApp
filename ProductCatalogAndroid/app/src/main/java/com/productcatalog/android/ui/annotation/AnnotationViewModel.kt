package com.productcatalog.android.ui.annotation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.productcatalog.android.ProductCatalogApplication
import com.productcatalog.android.data.image.AnnotationExportException
import com.productcatalog.android.data.image.AnnotationExporter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

data class AnnotationUiState(
    /** Image being annotated. Null or blank means there is nothing to draw on. */
    val sourceUri: String?,
    /** Finished strokes, oldest first. */
    val strokes: List<Stroke> = emptyList(),
    /** Stroke currently being drawn (finger still down). */
    val activeStroke: Stroke? = null,
    val imageLoadFailed: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    /** Set once the annotated image has been written; the screen returns it to the form. */
    val savedImageUri: String? = null,
) {
    val hasImage: Boolean get() = !sourceUri.isNullOrBlank() && !imageLoadFailed
    val canUndo: Boolean get() = strokes.isNotEmpty() && !isSaving
    val canClear: Boolean get() = strokes.isNotEmpty() && !isSaving
    val canSave: Boolean get() = hasImage && strokes.isNotEmpty() && !isSaving && savedImageUri == null
    val hasUnsavedDrawing: Boolean get() = strokes.isNotEmpty() && savedImageUri == null
}

/**
 * Freehand annotation editor. Strokes live here (so they survive rotation);
 * [save] renders them onto the image through [exporter].
 *
 * Cancelling never touches the source image or writes anything: the form keeps
 * its original image unless a save succeeds.
 */
class AnnotationViewModel(
    sourceUri: String?,
    private val exporter: AnnotationExporter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnnotationUiState(sourceUri = sourceUri))
    val uiState: StateFlow<AnnotationUiState> = _uiState.asStateFlow()

    fun startStroke(point: NormalizedPoint) {
        if (!_uiState.value.hasImage || _uiState.value.isSaving) return
        _uiState.update { it.copy(activeStroke = Stroke(points = listOf(point)), errorMessage = null) }
    }

    fun extendStroke(point: NormalizedPoint) = _uiState.update { state ->
        val active = state.activeStroke ?: return@update state
        state.copy(activeStroke = active.copy(points = active.points + point))
    }

    fun endStroke() = _uiState.update { state ->
        val active = state.activeStroke ?: return@update state
        state.copy(strokes = state.strokes + active, activeStroke = null)
    }

    /** Removes only the most recent stroke. */
    fun undo() = _uiState.update { state ->
        if (!state.canUndo) state else state.copy(strokes = state.strokes.dropLast(1))
    }

    fun clear() = _uiState.update { state ->
        if (!state.canClear) state else state.copy(strokes = emptyList(), activeStroke = null)
    }

    fun onImageLoadFailed() = _uiState.update { it.copy(imageLoadFailed = true, activeStroke = null) }

    fun save() {
        val state = _uiState.value
        val source = state.sourceUri
        if (!state.canSave || source == null) return
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }

        viewModelScope.launch {
            val outcome = try {
                Result.success(exporter.export(source, state.strokes))
            } catch (e: CancellationException) {
                throw e
            } catch (e: AnnotationExportException) {
                Result.failure(e)
            } catch (e: Exception) {
                // Out-of-memory-like or unexpected I/O failures must not crash the editor.
                Result.failure(AnnotationExportException("Couldn't save the annotated image.", e))
            }
            _uiState.update {
                outcome.fold(
                    onSuccess = { uri -> it.copy(isSaving = false, savedImageUri = uri) },
                    onFailure = { e -> it.copy(isSaving = false, errorMessage = e.message ?: "Couldn't save the image.") },
                )
            }
        }
    }

    fun onErrorShown() = _uiState.update { it.copy(errorMessage = null) }

    companion object {
        fun factory(sourceUri: String?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ProductCatalogApplication
                AnnotationViewModel(sourceUri, app.container.annotationExporter)
            }
        }
    }
}
