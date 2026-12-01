package com.productcatalog.android.data.model

import com.google.gson.annotations.SerializedName

/** Request body for DummyJSON `POST /auth/login`. */
data class LoginRequest(
    @SerializedName("username") val username: String,
    @SerializedName("password") val password: String,
)
