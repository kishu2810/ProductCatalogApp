package com.productcatalog.android.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginValidatorTest {

    @Test
    fun `blank username and empty password are both reported`() {
        val result = LoginValidator.validate(username = "   ", password = "")

        assertFalse(result.isValid)
        assertEquals(LoginValidator.ERROR_USERNAME_REQUIRED, result.usernameError)
        assertEquals(LoginValidator.ERROR_PASSWORD_REQUIRED, result.passwordError)
    }

    @Test
    fun `filled credentials are valid`() {
        val result = LoginValidator.validate(username = "user", password = "secret")

        assertTrue(result.isValid)
        assertNull(result.usernameError)
        assertNull(result.passwordError)
    }
}
