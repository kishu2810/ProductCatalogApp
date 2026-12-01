package com.productcatalog.android.data.api

import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthInterceptorTest {

    private val request = Request.Builder().url("https://dummyjson.com/auth/me").build()

    @Test
    fun `adds bearer header when token is stored`() {
        val result = AuthInterceptor { "access-123" }.authorize(request)

        assertEquals("Bearer access-123", result.header("Authorization"))
    }

    @Test
    fun `does not add header when token is null`() {
        val result = AuthInterceptor { null }.authorize(request)

        assertNull(result.header("Authorization"))
    }

    @Test
    fun `does not add header when token is blank`() {
        val result = AuthInterceptor { "  " }.authorize(request)

        assertNull(result.header("Authorization"))
    }

    @Test
    fun `keeps an explicitly provided authorization header`() {
        val explicit = request.newBuilder().header("Authorization", "Bearer other").build()

        val result = AuthInterceptor { "access-123" }.authorize(explicit)

        assertEquals("Bearer other", result.header("Authorization"))
    }
}
