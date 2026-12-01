package com.productcatalog.android.data.model

/** Authenticated user exposed to the UI layer. Contains no credentials or tokens. */
data class AuthUser(
    val id: Int,
    val username: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val image: String?,
) {
    val displayName: String
        get() = "$firstName $lastName".trim().ifEmpty { username }
}
