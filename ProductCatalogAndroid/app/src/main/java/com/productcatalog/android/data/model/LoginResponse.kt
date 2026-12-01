package com.productcatalog.android.data.model

import com.google.gson.annotations.SerializedName

/**
 * Response body of DummyJSON `POST /auth/login`.
 *
 * Every field is nullable on purpose: Gson does not enforce Kotlin nullability,
 * so a malformed payload must be detected explicitly (see [toAuthUser]) rather
 * than surfacing later as a NullPointerException.
 */
data class LoginResponse(
    @SerializedName("id") val id: Int?,
    @SerializedName("username") val username: String?,
    @SerializedName("email") val email: String?,
    @SerializedName("firstName") val firstName: String?,
    @SerializedName("lastName") val lastName: String?,
    @SerializedName("gender") val gender: String?,
    @SerializedName("image") val image: String?,
    @SerializedName("accessToken") val accessToken: String?,
    @SerializedName("refreshToken") val refreshToken: String?,
) {
    /** Never expose tokens through toString() (e.g. accidental logging). */
    override fun toString(): String = "LoginResponse(id=$id, username=$username)"
}

/** Maps a validated response to the app's user model, or null if required fields are missing. */
fun LoginResponse.toAuthUser(): AuthUser? {
    if (id == null || username.isNullOrBlank()) return null
    return AuthUser(
        id = id,
        username = username,
        email = email.orEmpty(),
        firstName = firstName.orEmpty(),
        lastName = lastName.orEmpty(),
        image = image,
    )
}
