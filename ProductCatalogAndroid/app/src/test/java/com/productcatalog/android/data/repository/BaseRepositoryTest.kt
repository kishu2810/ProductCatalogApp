package com.productcatalog.android.data.repository

import com.productcatalog.android.data.model.ApiResult
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class BaseRepositoryTest {

    private val dispatcher = StandardTestDispatcher()

    /** Minimal concrete repository exposing safeApiCall for testing. */
    private inner class TestRepository : BaseRepository(dispatcher) {
        suspend fun <T> call(block: suspend () -> T): ApiResult<T> = safeApiCall(block)
    }

    private val repository = TestRepository()

    @Test
    fun `successful call returns Success with data`() = runTest(dispatcher) {
        val result = repository.call { "ok" }

        assertEquals(ApiResult.Success("ok"), result)
    }

    @Test
    fun `HttpException maps to Error with status code`() = runTest(dispatcher) {
        val result = repository.call<String> {
            throw HttpException(Response.error<String>(404, "".toResponseBody()))
        }

        assertTrue(result is ApiResult.Error)
        assertEquals(404, (result as ApiResult.Error).code)
        assertEquals("The requested resource was not found.", result.message)
    }

    @Test
    fun `IOException maps to network Error without code`() = runTest(dispatcher) {
        val result = repository.call<String> { throw IOException("timeout") }

        assertTrue(result is ApiResult.Error)
        assertEquals(null, (result as ApiResult.Error).code)
        assertEquals("Network error. Please check your connection.", result.message)
    }
}
