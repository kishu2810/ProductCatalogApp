package com.productcatalog.android.ui.auth

/** Pure, framework-free validation of login input. */
object LoginValidator {

    const val ERROR_USERNAME_REQUIRED = "Username is required."
    const val ERROR_PASSWORD_REQUIRED = "Password is required."

    data class Result(val usernameError: String?, val passwordError: String?) {
        val isValid: Boolean get() = usernameError == null && passwordError == null
    }

    fun validate(username: String, password: String): Result = Result(
        usernameError = if (username.isBlank()) ERROR_USERNAME_REQUIRED else null,
        passwordError = if (password.isEmpty()) ERROR_PASSWORD_REQUIRED else null,
    )
}
