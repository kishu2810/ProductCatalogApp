package com.productcatalog.android.data.repository

import com.google.gson.JsonSyntaxException
import com.productcatalog.android.data.model.ApiResult
import com.productcatalog.android.testutil.FakeApiService
import com.productcatalog.android.testutil.FakeTokenManager
import com.productcatalog.android.testutil.loginResponse
import com.productcatalog.android.testutil.testUser
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

class AuthRepositoryTest {

    private val dispatcher = StandardTestDispatcher()
    private val api = FakeApiService()
    private val tokenManager = FakeTokenManager()
    private val repository = DefaultAuthRepository(api, tokenManager, dispatcher)

    private fun httpError(code: Int) = HttpException(
        Response.error<Any>(code, """{"message":"Invalid credentials"}""".toResponseBody()),
    )

    @Test
    fun `successful login returns user and stores both tokens`() = runTest(dispatcher) {
        api.loginHandler = { loginResponse() }

        val result = repository.login("  emilys ", "test-password")

        assertEquals(ApiResult.Success(testUser), result)
        assertEquals("access-123", tokenManager.storedAccessToken)
        assertEquals("refresh-456", tokenManager.storedRefreshToken)
        assertTrue(repository.isLoggedIn())
        // Username is trimmed, password is sent exactly as typed.
        assertEquals("emilys", api.loginRequests.single().username)
        assertEquals("test-password", api.loginRequests.single().password)
    }

    @Test
    fun `successful login without refresh token stores access token only`() = runTest(dispatcher) {
        api.loginHandler = { loginResponse(refreshToken = null) }

        repository.login("emilys", "test-password")

        assertEquals("access-123", tokenManager.storedAccessToken)
        assertNull(tokenManager.storedRefreshToken)
    }

    @Test
    fun `invalid credentials returns friendly error and stores nothing`() = runTest(dispatcher) {
        api.loginHandler = { throw httpError(400) }

        val result = repository.login("emilys", "wrong")

        assertEquals(
            ApiResult.Error(DefaultAuthRepository.MESSAGE_INVALID_CREDENTIALS, code = 400),
            result,
        )
        assertEquals(0, tokenManager.saveCount)
        assertFalse(repository.isLoggedIn())
    }

    @Test
    fun `network failure returns network error and stores nothing`() = runTest(dispatcher) {
        api.loginHandler = { throw IOException("no route to host") }

        val result = repository.login("emilys", "test-password")

        assertEquals(ApiResult.Error(BaseRepository.MESSAGE_NETWORK), result)
        assertEquals(0, tokenManager.saveCount)
    }

    @Test
    fun `timeout returns timeout error and stores nothing`() = runTest(dispatcher) {
        api.loginHandler = { throw SocketTimeoutException("timeout") }

        val result = repository.login("emilys", "test-password")

        assertEquals(ApiResult.Error(BaseRepository.MESSAGE_TIMEOUT), result)
        assertEquals(0, tokenManager.saveCount)
    }

    @Test
    fun `server error keeps generic server message`() = runTest(dispatcher) {
        api.loginHandler = { throw httpError(503) }

        val result = repository.login("emilys", "test-password") as ApiResult.Error

        assertEquals(503, result.code)
        assertEquals("Server error. Please try again later.", result.message)
    }

    @Test
    fun `response without access token is treated as unexpected and stores nothing`() = runTest(dispatcher) {
        api.loginHandler = { loginResponse(accessToken = null) }

        val result = repository.login("emilys", "test-password")

        assertEquals(ApiResult.Error(BaseRepository.MESSAGE_UNEXPECTED_RESPONSE), result)
        assertEquals(0, tokenManager.saveCount)
    }

    @Test
    fun `response without user id is treated as unexpected and stores nothing`() = runTest(dispatcher) {
        api.loginHandler = { loginResponse(id = null) }

        val result = repository.login("emilys", "test-password")

        assertEquals(ApiResult.Error(BaseRepository.MESSAGE_UNEXPECTED_RESPONSE), result)
        assertEquals(0, tokenManager.saveCount)
    }

    @Test
    fun `malformed JSON is treated as unexpected response`() = runTest(dispatcher) {
        api.loginHandler = { throw JsonSyntaxException("Expected BEGIN_OBJECT") }

        val result = repository.login("emilys", "test-password")

        assertEquals(ApiResult.Error(BaseRepository.MESSAGE_UNEXPECTED_RESPONSE), result)
        assertEquals(0, tokenManager.saveCount)
    }

    @Test
    fun `logout clears stored tokens`() = runTest(dispatcher) {
        tokenManager.saveTokens("access-123", "refresh-456")

        repository.logout()

        assertNull(tokenManager.storedAccessToken)
        assertNull(tokenManager.storedRefreshToken)
        assertFalse(repository.isLoggedIn())
    }
}
