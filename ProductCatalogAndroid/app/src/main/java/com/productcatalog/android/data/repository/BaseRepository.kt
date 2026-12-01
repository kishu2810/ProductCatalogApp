package com.productcatalog.android.data.repository

import com.google.gson.JsonParseException
import com.google.gson.stream.MalformedJsonException
import com.productcatalog.android.data.model.ApiResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Shared foundation for repositories. Runs API calls off the main thread and
 * maps failures into [ApiResult.Error] with a user-presentable message.
 */
abstract class BaseRepository(
    protected val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    protected suspend fun <T> safeApiCall(apiCall: suspend () -> T): ApiResult<T> =
        withContext(ioDispatcher) {
            try {
                ApiResult.Success(apiCall())
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                ApiResult.Error(message = httpErrorMessage(e.code()), code = e.code())
            } catch (e: SocketTimeoutException) {
                ApiResult.Error(message = MESSAGE_TIMEOUT)
            } catch (e: MalformedJsonException) {
                // Subclass of IOException, so it must be caught before IOException.
                ApiResult.Error(message = MESSAGE_UNEXPECTED_RESPONSE)
            } catch (e: JsonParseException) {
                ApiResult.Error(message = MESSAGE_UNEXPECTED_RESPONSE)
            } catch (e: IOException) {
                ApiResult.Error(message = MESSAGE_NETWORK)
            } catch (e: Exception) {
                ApiResult.Error(message = MESSAGE_GENERIC)
            }
        }

    private fun httpErrorMessage(code: Int): String = when (code) {
        400 -> "Invalid request."
        401 -> "Your session has expired. Please log in again."
        403 -> "You don't have permission to do that."
        404 -> "The requested resource was not found."
        in 500..599 -> "Server error. Please try again later."
        else -> "Unexpected error (HTTP $code)."
    }

    companion object {
        const val MESSAGE_TIMEOUT = "The request timed out. Please try again."
        const val MESSAGE_NETWORK = "Network error. Please check your connection."
        const val MESSAGE_UNEXPECTED_RESPONSE = "Unexpected response from server."
        const val MESSAGE_GENERIC = "Something went wrong. Please try again."
    }
}
