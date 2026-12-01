package com.productcatalog.android.utils

import com.productcatalog.android.data.model.ApiResult

/**
 * Generic screen state exposed by ViewModels through StateFlow.
 */
sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

/** Maps a repository [ApiResult] into a [UiState] for the UI layer. */
fun <T> ApiResult<T>.toUiState(): UiState<T> = when (this) {
    is ApiResult.Success -> UiState.Success(data)
    is ApiResult.Error -> UiState.Error(message)
}
