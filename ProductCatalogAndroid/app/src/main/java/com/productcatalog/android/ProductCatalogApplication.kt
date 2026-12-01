package com.productcatalog.android

import android.app.Application
import com.productcatalog.android.data.AppContainer
import com.productcatalog.android.data.DefaultAppContainer

/**
 * Application entry point. Owns the [AppContainer], a lightweight manual
 * dependency-injection container shared across the app.
 */
class ProductCatalogApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
    }
}
