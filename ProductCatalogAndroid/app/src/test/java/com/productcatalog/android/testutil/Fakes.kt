package com.productcatalog.android.testutil

import com.productcatalog.android.data.api.ApiService
import com.productcatalog.android.data.local.TokenManager
import com.productcatalog.android.data.model.ApiResult
import com.productcatalog.android.data.model.AuthUser
import com.productcatalog.android.data.model.HealthCheckResponse
import com.productcatalog.android.data.model.LoginRequest
import com.productcatalog.android.data.model.LoginResponse
import com.productcatalog.android.data.model.ProductCategoryDto
import com.productcatalog.android.data.model.ProductDto
import com.productcatalog.android.data.model.ProductRequest
import com.productcatalog.android.data.model.ProductResponse
import com.productcatalog.android.data.repository.AuthRepository
import kotlinx.coroutines.CompletableDeferred

/** In-memory TokenManager for JVM tests (the real one needs the Android Keystore). */
class FakeTokenManager : TokenManager {
    var storedAccessToken: String? = null
    var storedRefreshToken: String? = null
    var saveCount = 0

    override fun saveTokens(accessToken: String, refreshToken: String?) {
        saveCount++
        storedAccessToken = accessToken
        storedRefreshToken = refreshToken
    }

    override fun getAccessToken(): String? = storedAccessToken
    override fun getRefreshToken(): String? = storedRefreshToken
    override fun clearTokens() {
        storedAccessToken = null
        storedRefreshToken = null
    }
}

/** Test double for ApiService whose login behaviour is supplied per test. */
class FakeApiService(
    var loginHandler: suspend (LoginRequest) -> LoginResponse = { error("login not stubbed") },
) : ApiService {
    val loginRequests = mutableListOf<LoginRequest>()

    override suspend fun healthCheck() = HealthCheckResponse(status = "ok", method = "GET")

    override suspend fun login(request: LoginRequest): LoginResponse {
        loginRequests += request
        return loginHandler(request)
    }

    var productsHandler: suspend (limit: Int, skip: Int) -> ProductResponse = { _, _ -> error("not stubbed") }
    var categoryProductsHandler: suspend (slug: String, limit: Int, skip: Int) -> ProductResponse =
        { _, _, _ -> error("not stubbed") }
    var categoriesHandler: suspend () -> List<ProductCategoryDto> = { error("not stubbed") }

    override suspend fun getProducts(limit: Int, skip: Int) = productsHandler(limit, skip)

    override suspend fun getCategories() = categoriesHandler()

    override suspend fun getProductsByCategory(categorySlug: String, limit: Int, skip: Int) =
        categoryProductsHandler(categorySlug, limit, skip)

    var addHandler: suspend (ProductRequest) -> ProductDto = { error("not stubbed") }
    var updateHandler: suspend (id: Int, ProductRequest) -> ProductDto = { _, _ -> error("not stubbed") }
    var deleteHandler: suspend (id: Int) -> ProductDto = { error("not stubbed") }

    override suspend fun addProduct(request: ProductRequest) = addHandler(request)
    override suspend fun updateProduct(id: Int, request: ProductRequest) = updateHandler(id, request)
    override suspend fun deleteProduct(id: Int) = deleteHandler(id)
}

/** AuthRepository double; [pendingLogin] lets tests observe the Loading state. */
class FakeAuthRepository(
    private var loggedIn: Boolean = false,
) : AuthRepository {
    var pendingLogin = CompletableDeferred<ApiResult<AuthUser>>()
    var loginCalls = 0
    var logoutCalls = 0

    override suspend fun login(username: String, password: String): ApiResult<AuthUser> {
        loginCalls++
        return pendingLogin.await().also { if (it is ApiResult.Success) loggedIn = true }
    }

    override suspend fun logout() {
        logoutCalls++
        loggedIn = false
    }

    override fun isLoggedIn(): Boolean = loggedIn
}

fun loginResponse(
    accessToken: String? = "access-123",
    refreshToken: String? = "refresh-456",
    id: Int? = 1,
    username: String? = "emilys",
) = LoginResponse(
    id = id,
    username = username,
    email = "emily@example.com",
    firstName = "Emily",
    lastName = "Johnson",
    gender = "female",
    image = null,
    accessToken = accessToken,
    refreshToken = refreshToken,
)

val testUser = AuthUser(
    id = 1,
    username = "emilys",
    email = "emily@example.com",
    firstName = "Emily",
    lastName = "Johnson",
    image = null,
)
