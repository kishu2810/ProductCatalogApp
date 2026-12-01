package com.productcatalog.android.data.api

import com.productcatalog.android.BuildConfig
import com.productcatalog.android.utils.Constants
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Builds the app's OkHttp/Retrofit stack. Called once by the AppContainer so
 * the whole app shares a single Retrofit instance.
 */
object NetworkModule {

    fun createApiService(accessTokenProvider: () -> String?): ApiService {
        // BASIC logs only method, URL, status and timing. Bodies are never logged
        // because login requests/responses contain passwords and tokens.
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
            redactHeader(AuthInterceptor.HEADER_AUTHORIZATION)
        }

        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(accessTokenProvider))
            .addInterceptor(loggingInterceptor)
            .connectTimeout(Constants.NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(Constants.NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(Constants.NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
