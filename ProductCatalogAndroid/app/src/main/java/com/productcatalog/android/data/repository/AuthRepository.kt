package com.productcatalog.android.data.repository

import com.productcatalog.android.data.api.ApiService
import com.productcatalog.android.data.local.TokenManager
import com.productcatalog.android.data.model.ApiResult
import com.productcatalog.android.data.model.AuthUser
import com.productcatalog.android.data.model.LoginRequest
import com.productcatalog.android.data.model.toAuthUser
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface AuthRepository {
    suspend fun login(username: String, password: String): ApiResult<AuthUser>
    suspend fun logout()
    fun isLoggedIn(): Boolean
}

class DefaultAuthRepository(
    private val apiService: ApiService,
    private val tokenManager: TokenManager,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BaseRepository(ioDispatcher), AuthRepository {

    override suspend fun login(username: String, password: String): ApiResult<AuthUser> {
        val result = safeApiCall {
            apiService.login(LoginRequest(username = username.trim(), password = password))
        }

        val response = when (result) {
            is ApiResult.Error -> return result.toLoginError()
            is ApiResult.Success -> result.data
        }

        val accessToken = response.accessToken
        val user = response.toAuthUser()
        if (accessToken.isNullOrBlank() || user == null) {
            return ApiResult.Error(MESSAGE_UNEXPECTED_RESPONSE)
        }

        // Tokens are persisted only once the response is fully validated.
        return try {
            withContext(ioDispatcher) {
                tokenManager.saveTokens(accessToken, response.refreshToken)
            }
            ApiResult.Success(user)
        } catch (e: Exception) {
            ApiResult.Error(MESSAGE_STORAGE_FAILURE)
        }
    }

    override suspend fun logout() {
        withContext(ioDispatcher) { tokenManager.clearTokens() }
    }

    override fun isLoggedIn(): Boolean = tokenManager.hasAccessToken()

    /** DummyJSON answers bad credentials with HTTP 400 (and 401 in some cases). */
    private fun ApiResult.Error.toLoginError(): ApiResult.Error =
        if (code == 400 || code == 401) copy(message = MESSAGE_INVALID_CREDENTIALS) else this

    companion object {
        const val MESSAGE_INVALID_CREDENTIALS = "Invalid username or password."
        const val MESSAGE_STORAGE_FAILURE = "Could not save your session securely. Please try again."
    }
}
