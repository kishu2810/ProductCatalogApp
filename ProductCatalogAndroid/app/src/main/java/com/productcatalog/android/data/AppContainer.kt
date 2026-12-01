package com.productcatalog.android.data

import android.content.Context
import com.productcatalog.android.data.api.ApiService
import com.productcatalog.android.data.api.NetworkModule
import com.productcatalog.android.data.image.AnnotationExporter
import com.productcatalog.android.data.image.FileAnnotationExporter
import com.productcatalog.android.data.local.KeystoreTokenManager
import com.productcatalog.android.data.local.TokenManager
import com.productcatalog.android.data.repository.AuthRepository
import com.productcatalog.android.data.repository.DefaultAuthRepository
import com.productcatalog.android.data.repository.DefaultProductRepository
import com.productcatalog.android.data.repository.ProductRepository

/**
 * Manual dependency-injection container. Holds the single shared instances of
 * the network stack, token storage and repositories.
 */
interface AppContainer {
    val tokenManager: TokenManager
    val apiService: ApiService
    val authRepository: AuthRepository
    val productRepository: ProductRepository
    val annotationExporter: AnnotationExporter
}

class DefaultAppContainer(context: Context) : AppContainer {

    override val tokenManager: TokenManager by lazy { KeystoreTokenManager(context) }

    override val apiService: ApiService by lazy {
        NetworkModule.createApiService(accessTokenProvider = { tokenManager.getAccessToken() })
    }

    override val authRepository: AuthRepository by lazy {
        DefaultAuthRepository(apiService, tokenManager)
    }

    override val productRepository: ProductRepository by lazy {
        DefaultProductRepository(apiService)
    }

    override val annotationExporter: AnnotationExporter by lazy { FileAnnotationExporter(context) }
}
