package com.productcatalog.android.ui.auth

import com.productcatalog.android.data.model.ApiResult
import com.productcatalog.android.testutil.FakeAuthRepository
import com.productcatalog.android.testutil.MainDispatcherRule
import com.productcatalog.android.testutil.testUser
import com.productcatalog.android.utils.UiState
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AuthViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAuthRepository()
    private val viewModel = AuthViewModel(repository)

    private fun enterCredentials() {
        viewModel.onUsernameChange("emilys")
        viewModel.onPasswordChange("test-password")
    }

    @Test
    fun `initial state is idle and unauthenticated`() {
        assertEquals(UiState.Idle, viewModel.uiState.value.loginState)
        assertFalse(viewModel.isAuthenticated.value)
    }

    @Test
    fun `restored session starts authenticated`() {
        val restored = AuthViewModel(FakeAuthRepository(loggedIn = true))

        assertTrue(restored.isAuthenticated.value)
    }

    @Test
    fun `missing credentials show validation errors and do not call repository`() = runTest {
        viewModel.login()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LoginValidator.ERROR_USERNAME_REQUIRED, state.usernameError)
        assertEquals(LoginValidator.ERROR_PASSWORD_REQUIRED, state.passwordError)
        assertEquals(UiState.Idle, state.loginState)
        assertEquals(0, repository.loginCalls)
    }

    @Test
    fun `editing a field clears its validation error`() {
        viewModel.login()

        viewModel.onUsernameChange("e")

        assertEquals(null, viewModel.uiState.value.usernameError)
        assertEquals(LoginValidator.ERROR_PASSWORD_REQUIRED, viewModel.uiState.value.passwordError)
    }

    @Test
    fun `successful login transitions Idle to Loading to Success and authenticates`() = runTest {
        enterCredentials()

        viewModel.login()
        assertEquals(UiState.Loading, viewModel.uiState.value.loginState)
        assertFalse(viewModel.isAuthenticated.value)

        repository.pendingLogin.complete(ApiResult.Success(testUser))
        advanceUntilIdle()

        assertEquals(UiState.Success(testUser), viewModel.uiState.value.loginState)
        assertTrue(viewModel.isAuthenticated.value)
    }

    @Test
    fun `failed login transitions Loading to Error and stays unauthenticated`() = runTest {
        enterCredentials()

        viewModel.login()
        assertTrue(viewModel.uiState.value.isLoading)

        repository.pendingLogin.complete(ApiResult.Error("Invalid username or password.", 400))
        advanceUntilIdle()

        assertEquals(UiState.Error("Invalid username or password."), viewModel.uiState.value.loginState)
        assertFalse(viewModel.isAuthenticated.value)
    }

    @Test
    fun `repeated submissions while loading trigger a single request`() = runTest {
        enterCredentials()

        viewModel.login()
        advanceUntilIdle()
        viewModel.login()
        viewModel.login()
        advanceUntilIdle()

        assertEquals(1, repository.loginCalls)
    }

    @Test
    fun `editing after an error clears the error message`() = runTest {
        enterCredentials()
        viewModel.login()
        repository.pendingLogin.complete(ApiResult.Error("Invalid username or password.", 400))
        advanceUntilIdle()

        viewModel.onPasswordChange("another")

        assertEquals(UiState.Idle, viewModel.uiState.value.loginState)
    }

    @Test
    fun `logout clears session and resets the form`() = runTest {
        enterCredentials()
        viewModel.login()
        repository.pendingLogin.complete(ApiResult.Success(testUser))
        advanceUntilIdle()
        assertTrue(viewModel.isAuthenticated.value)

        viewModel.logout()
        advanceUntilIdle()

        assertEquals(1, repository.logoutCalls)
        assertFalse(repository.isLoggedIn())
        assertFalse(viewModel.isAuthenticated.value)
        assertEquals(LoginUiState(), viewModel.uiState.value)
    }
}
