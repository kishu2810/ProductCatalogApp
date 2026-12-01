package com.productcatalog.android.data.local

/**
 * Abstraction over persistent storage of authentication tokens.
 * Implementations must never log token values.
 */
interface TokenManager {
    fun saveTokens(accessToken: String, refreshToken: String?)
    fun getAccessToken(): String?
    fun getRefreshToken(): String?
    fun clearTokens()
    fun hasAccessToken(): Boolean = !getAccessToken().isNullOrBlank()
}
