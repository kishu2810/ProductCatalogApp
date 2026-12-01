package com.productcatalog.android.data.api

import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/**
 * Attaches `Authorization: Bearer <accessToken>` to outgoing requests when a
 * token is stored. Requests are left untouched when there is no token, or when
 * the caller already set an Authorization header explicitly.
 */
class AuthInterceptor(
    private val accessTokenProvider: () -> String?,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(authorize(chain.request()))

    fun authorize(request: Request): Request {
        if (request.header(HEADER_AUTHORIZATION) != null) return request
        val token = accessTokenProvider()
        if (token.isNullOrBlank()) return request
        return request.newBuilder()
            .header(HEADER_AUTHORIZATION, "Bearer $token")
            .build()
    }

    companion object {
        const val HEADER_AUTHORIZATION = "Authorization"
    }
}
