package com.productcatalog.android.data.api

import com.productcatalog.android.data.model.HealthCheckResponse
import com.productcatalog.android.data.model.LoginRequest
import com.productcatalog.android.data.model.LoginResponse
import com.productcatalog.android.data.model.ProductCategoryDto
import com.productcatalog.android.data.model.ProductDto
import com.productcatalog.android.data.model.ProductRequest
import com.productcatalog.android.data.model.ProductResponse
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit definition of the DummyJSON API (https://dummyjson.com).
 */
interface ApiService {

    /** Real DummyJSON connectivity endpoint: GET https://dummyjson.com/test */
    @GET("test")
    suspend fun healthCheck(): HealthCheckResponse

    /** Authenticates a user. Returns HTTP 400 for invalid credentials. */
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    /** GET /products?limit={limit}&skip={skip} */
    @GET("products")
    suspend fun getProducts(
        @Query("limit") limit: Int,
        @Query("skip") skip: Int,
    ): ProductResponse

    /** GET /products/categories */
    @GET("products/categories")
    suspend fun getCategories(): List<ProductCategoryDto>

    /** GET /products/category/{slug}?limit={limit}&skip={skip} */
    @GET("products/category/{slug}")
    suspend fun getProductsByCategory(
        @Path("slug") categorySlug: String,
        @Query("limit") limit: Int,
        @Query("skip") skip: Int,
    ): ProductResponse

    /**
     * POST /products/add. DummyJSON simulates the insert: it echoes the fields
     * back with a new id (always total + 1) but does not store the product.
     */
    @POST("products/add")
    suspend fun addProduct(@Body request: ProductRequest): ProductDto

    /** PUT /products/{id}. Simulated: returns the merged product, nothing is stored. */
    @PUT("products/{id}")
    suspend fun updateProduct(@Path("id") id: Int, @Body request: ProductRequest): ProductDto

    /** DELETE /products/{id}. Simulated: returns the product with `isDeleted: true`. */
    @DELETE("products/{id}")
    suspend fun deleteProduct(@Path("id") id: Int): ProductDto
}
