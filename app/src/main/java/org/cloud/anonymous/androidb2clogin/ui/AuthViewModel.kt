package org.cloud.anonymous.androidb2clogin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.cloud.anonymous.androidb2clogin.auth.AuthCallback
import org.cloud.anonymous.androidb2clogin.auth.AuthError
import org.cloud.anonymous.androidb2clogin.auth.AuthManager
import org.cloud.anonymous.androidb2clogin.auth.AuthState
import org.cloud.anonymous.androidb2clogin.auth.AuthenticatedUser
import javax.inject.Inject

/**
 * ViewModel para la pantalla de autenticación.
 * 
 * @HiltViewModel enables Hilt to provide this ViewModel with constructor injection.
 * No more manual Factory needed!
 * 
 * Sigue el patrón recomendado:
 * - StateFlow para UI state (observable)
 * - SharedFlow para one-time events (navigation, snackbars)
 */
@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authManager: AuthManager
) : ViewModel(), AuthCallback {
    
    // ===== UI State =====
    
    private val _authState = MutableStateFlow<AuthState>(AuthState.Idle)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()
    
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    
    private val _authorizationUrl = MutableStateFlow<String?>(null)
    val authorizationUrl: StateFlow<String?> = _authorizationUrl.asStateFlow()
    
    // ===== One-time Events =====
    
    private val _events = MutableSharedFlow<AuthEvent>()
    val events: SharedFlow<AuthEvent> = _events.asSharedFlow()
    
    init {
        authManager.setAuthCallback(this)
        checkExistingAuth()
    }
    
    /**
     * Verifica si hay una sesión existente al iniciar.
     */
    private fun checkExistingAuth() {
        viewModelScope.launch {
            if (authManager.isAuthenticated()) {
                // Intentar obtener usuario actual
                val user = authManager.getCurrentUser()
                if (user != null) {
                    if (authManager.needsTokenRefresh()) {
                        // Token expirado, intentar refresh
                        refreshToken()
                    } else {
                        _authState.update { AuthState.Authenticated(user) }
                    }
                } else {
                    _authState.update { AuthState.Idle }
                }
            }
        }
    }
    
    /**
     * Inicia el flujo de sign-in.
     */
    fun signIn() {
        _authState.update { AuthState.Authenticating }
        val url = authManager.startAuthorizationFlow()
        _authorizationUrl.update { url }
        
        viewModelScope.launch {
            _events.emit(AuthEvent.LoadWebView(url))
        }
    }
    
    /**
     * Inicia el flujo de password reset.
     */
    fun startPasswordReset() {
        val url = authManager.startPasswordResetFlow()
        if (url != null) {
            _authorizationUrl.update { url }
            viewModelScope.launch {
                _events.emit(AuthEvent.LoadWebView(url))
            }
        } else {
            viewModelScope.launch {
                _events.emit(AuthEvent.ShowError("Password reset not configured"))
            }
        }
    }
    
    /**
     * Procesa el código de autorización recibido del WebView.
     */
    fun processAuthorizationCode(code: String) {
        android.util.Log.d("B2C_VIEWMODEL", ">>> processAuthorizationCode called")
        android.util.Log.d("B2C_VIEWMODEL", ">>> Code length: ${code.length}")
        
        viewModelScope.launch {
            _isLoading.update { true }
            
            android.util.Log.d("B2C_VIEWMODEL", ">>> Calling exchangeCodeForTokens...")
            val result = authManager.exchangeCodeForTokens(code)
            
            android.util.Log.d("B2C_VIEWMODEL", ">>> Exchange result: isSuccess=${result.isSuccess}")
            
            result.fold(
                onSuccess = { user ->
                    android.util.Log.d("B2C_VIEWMODEL", ">>> SUCCESS! User: ${user.claims.displayName}")
                    _authState.update { AuthState.Authenticated(user) }
                    _events.emit(AuthEvent.AuthSuccess(user))
                },
                onFailure = { error ->
                    android.util.Log.e("B2C_VIEWMODEL", ">>> FAILURE: ${error.message}")
                    val authError = error as? AuthError ?: AuthError.Unknown(error.message ?: "Unknown error")
                    _authState.update { AuthState.Failed(authError) }
                    _events.emit(AuthEvent.ShowError(authError.userMessage))
                }
            )
            
            _isLoading.update { false }
        }
    }
    
    /**
     * Refresca el access token.
     */
    fun refreshToken() {
        viewModelScope.launch {
            _isLoading.update { true }
            
            val result = authManager.refreshAccessToken()
            
            result.fold(
                onSuccess = { user ->
                    _authState.update { AuthState.Authenticated(user) }
                },
                onFailure = { error ->
                    // Refresh falló, necesita re-autenticar
                    _authState.update { AuthState.Idle }
                    _events.emit(AuthEvent.ShowError("Session expired. Please sign in again."))
                }
            )
            
            _isLoading.update { false }
        }
    }
    
    /**
     * Cierra la sesión.
     */
    fun signOut() {
        viewModelScope.launch {
            authManager.signOut()
            _authState.update { AuthState.Idle }
            _authorizationUrl.update { null }
            _events.emit(AuthEvent.SignedOut)
        }
    }
    
    /**
     * Cancela el flujo de autenticación actual.
     */
    fun cancelAuth() {
        _authState.update { AuthState.Idle }
        _authorizationUrl.update { null }
    }
    
    /**
     * Obtiene el redirect URI para configurar el WebView.
     */
    fun getRedirectUri(): String = authManager.getRedirectUri()
    
    /**
     * Obtiene el AuthManager como listener del WebView.
     */
    fun getWebViewListener() = authManager
    
    // ===== AuthCallback Implementation =====
    
    override fun onAuthorizationCodeReceived(code: String) {
        processAuthorizationCode(code)
    }
    
    override fun onAuthFailed(error: AuthError) {
        _authState.update { AuthState.Failed(error) }
        viewModelScope.launch {
            _events.emit(AuthEvent.ShowError(error.userMessage))
        }
    }
    
    override fun onAuthCancelled() {
        _authState.update { AuthState.Idle }
        _authorizationUrl.update { null }
        viewModelScope.launch {
            _events.emit(AuthEvent.AuthCancelled)
        }
    }
    
    override fun onPasswordResetRequired() {
        viewModelScope.launch {
            _events.emit(AuthEvent.PasswordResetRequired)
        }
    }
    
    override fun onLoadingStateChanged(isLoading: Boolean) {
        _isLoading.update { isLoading }
    }
}

/**
 * Eventos de un solo uso para la UI.
 */
sealed class AuthEvent {
    data class LoadWebView(val url: String) : AuthEvent()
    data class AuthSuccess(val user: AuthenticatedUser) : AuthEvent()
    data class ShowError(val message: String) : AuthEvent()
    data object AuthCancelled : AuthEvent()
    data object PasswordResetRequired : AuthEvent()
    data object SignedOut : AuthEvent()
}
