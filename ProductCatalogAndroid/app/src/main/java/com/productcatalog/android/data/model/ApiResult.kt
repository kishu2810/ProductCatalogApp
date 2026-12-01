package com.productcatalog.android.data.model

/**
 * Outcome of a data-layer operation, returned by repositories.
 * Keeps Retrofit/IO exceptions from leaking into the UI layer.
 */
sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Error(val message: String, val code: Int? = null) : ApiResult<Nothing>
}
