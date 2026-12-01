package com.productcatalog.android.data.model

import com.google.gson.annotations.SerializedName

/** Response body of DummyJSON's `GET /test` endpoint. */
data class HealthCheckResponse(
    @SerializedName("status") val status: String,
    @SerializedName("method") val method: String,
)
