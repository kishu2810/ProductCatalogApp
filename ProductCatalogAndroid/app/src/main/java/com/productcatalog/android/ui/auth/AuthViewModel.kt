package com.productcatalog.android.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.productcatalog.android.ProductCatalogApplication
import com.productcatalog.android.data.model.AuthUser
import com.productcatalog.android.data.repository.AuthRepository
import com.productcatalog.android.utils.UiState
import com.productcatalog.android.utils.toUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the login screen renders. */
data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val usernameError: String? = null,
    val passwordError: String? = null,
    val loginState: UiState<AuthUser> = UiState.Idle,
) {
    val isLoading: Boolean get() = loginState is UiState.Loading
}

/**
 * Owns authentication state for the app.
 *
 * - [uiState] drives the login form (input, validation, Loading/Success/Error).
 * - [isAuthenticated] is the session flag navigation reacts to.
 */
class AuthViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private val _isAuthenticated = MutableStateFlow(authRepository.isLoggedIn())
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    fun onUsernameChange(value: String) {
        _uiState.update { it.copy(username = value, usernameError = null, loginState = it.clearedError()) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, passwordError = null, loginState = it.clearedError()) }
    }

    fun login() {
        val current = _uiState.value
        if (current.isLoading) return // Ignore repeated submissions.

        val validation = LoginValidator.validate(current.username, current.password)
        if (!validation.isValid) {
            _uiState.update {
                it.copy(usernameError = validation.usernameError, passwordError = validation.passwordError)
            }
            return
        }

        _uiState.update { it.copy(loginState = UiState.Loading) }
        viewModelScope.launch {
            val state = authRepository.login(current.username, current.password).toUiState()
            _uiState.update { it.copy(loginState = state) }
            if (state is UiState.Success) _isAuthenticated.value = true
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
            _uiState.value = LoginUiState()
            _isAuthenticated.value = false
        }
    }

    private fun LoginUiState.clearedError(): UiState<AuthUser> =
        if (loginState is UiState.Error) UiState.Idle else loginState

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ProductCatalogApplication
                AuthViewModel(app.container.authRepository)
            }
        }
    }
}
