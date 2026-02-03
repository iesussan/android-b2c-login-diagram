package org.cloud.anonymous.androidb2clogin.auth

import android.net.Uri
import org.cloud.anonymous.androidb2clogin.auth.config.B2CConfiguration
import org.cloud.anonymous.androidb2clogin.data.repository.AuthRepository
import org.cloud.anonymous.androidb2clogin.error.B2CCustomError
import org.cloud.anonymous.androidb2clogin.webview.B2CWebViewListener

/**
 * AuthManager: Orquestador principal del flujo de autenticación B2C.
 * 
 * Responsabilidades:
 * 1. Generar y validar parámetros PKCE
 * 2. Construir URLs de autorización
 * 3. Delegar operaciones de datos a AuthRepository
 * 4. Implementar el listener del WebView
 * 
 * Following android-data-layer skill:
 * - Data operations are delegated to AuthRepository (SSOT)
 * - AuthManager focuses on orchestration, not data management
 */
class AuthManager(
    private val config: B2CConfiguration,
    private val authRepository: AuthRepository,
    private val enableLogging: Boolean = false
) : B2CWebViewListener {
    
    private val pkceManager = PkceManager()
    
    // Estado PKCE actual (válido solo durante un flujo activo)
    private var currentCodeVerifier: String? = null
    private var currentState: String? = null
    
    // Callback para notificar resultados al ViewModel
    private var authCallback: AuthCallback? = null
    
    /**
     * Inicia el flujo de autenticación generando la URL de autorización.
     * 
     * @return La URL que debe cargarse en el WebView
     */
    fun startAuthorizationFlow(): String {
        // Generar nuevos parámetros PKCE
        currentCodeVerifier = pkceManager.generateCodeVerifier()
        currentState = pkceManager.generateState()
        val codeChallenge = pkceManager.generateCodeChallenge(currentCodeVerifier!!)
        
        // Construir URL de autorización
        val authUrl = Uri.parse(config.authorizeEndpoint).buildUpon().apply {
            appendQueryParameter("response_type", "code")
            appendQueryParameter("client_id", config.clientId)
            appendQueryParameter("redirect_uri", config.redirectUri)
            appendQueryParameter("scope", config.scopes.joinToString(" "))
            appendQueryParameter("state", currentState)
            appendQueryParameter("code_challenge", codeChallenge)
            appendQueryParameter("code_challenge_method", "S256")
            appendQueryParameter("response_mode", "query")
        }.build().toString()

        android.util.Log.e("B2C_DEBUG", ">>> URL GENERADA: $authUrl")
        android.util.Log.e("B2C_DEBUG", ">>> REDIRECT URI CONFIG: ${config.redirectUri}")
        
        return authUrl
    }
    
    /**
     * Genera la URL para el flujo de password reset.
     */
    fun startPasswordResetFlow(): String? {
        val resetPolicy = config.passwordResetPolicy ?: return null
        
        currentCodeVerifier = pkceManager.generateCodeVerifier()
        currentState = pkceManager.generateState()
        val codeChallenge = pkceManager.generateCodeChallenge(currentCodeVerifier!!)
        
        val resetEndpoint = config.authorizeEndpoint.replace(
            config.signInPolicy,
            resetPolicy
        )
        
        return Uri.parse(resetEndpoint).buildUpon().apply {
            appendQueryParameter("response_type", "code")
            appendQueryParameter("client_id", config.clientId)
            appendQueryParameter("redirect_uri", config.redirectUri)
            appendQueryParameter("scope", config.scopes.joinToString(" "))
            appendQueryParameter("state", currentState)
            appendQueryParameter("code_challenge", codeChallenge)
            appendQueryParameter("code_challenge_method", "S256")
            appendQueryParameter("response_mode", "query")
        }.build().toString()
    }
    
    /**
     * Intercambia el código de autorización por tokens.
     * Delegates to AuthRepository for actual data operations.
     */
    suspend fun exchangeCodeForTokens(code: String): Result<AuthenticatedUser> {
        val codeVerifier = currentCodeVerifier
            ?: return Result.failure(AuthError.Configuration("No code verifier found"))
        
        val result = authRepository.exchangeCodeForTokens(
            tokenEndpoint = config.tokenEndpoint,
            code = code,
            redirectUri = config.redirectUri,
            clientId = config.clientId,
            codeVerifier = codeVerifier
        )
        
        if (result.isSuccess) {
            clearPkceState()
        }
        
        return result
    }
    
    /**
     * Refresca el access token usando el refresh token almacenado.
     * Delegates to AuthRepository for actual data operations.
     */
    suspend fun refreshAccessToken(): Result<AuthenticatedUser> {
        return authRepository.refreshAccessToken(
            tokenEndpoint = config.tokenEndpoint,
            clientId = config.clientId,
            scopes = config.scopes.joinToString(" ")
        )
    }
    
    /**
     * Obtiene el usuario actual si hay tokens válidos.
     * Delegates to AuthRepository.
     */
    suspend fun getCurrentUser(): AuthenticatedUser? {
        return authRepository.getCurrentUser()
    }
    
    /**
     * Cierra la sesión eliminando todos los tokens.
     */
    suspend fun signOut() {
        authRepository.signOut()
        clearPkceState()
    }
    
    /**
     * Verifica si el usuario está autenticado (tiene tokens válidos o refrescables).
     * Delegates to AuthRepository.
     */
    suspend fun isAuthenticated(): Boolean {
        return authRepository.isAuthenticated()
    }
    
    /**
     * Verifica si se necesita refresh del access token.
     * Delegates to AuthRepository.
     */
    suspend fun needsTokenRefresh(): Boolean {
        return authRepository.needsTokenRefresh()
    }
    
    /**
     * Registra el callback para eventos de autenticación.
     */
    fun setAuthCallback(callback: AuthCallback) {
        this.authCallback = callback
    }
    
    /**
     * El redirect_uri para configurar el WebView.
     */
    fun getRedirectUri(): String = config.redirectUri
    
    // ===== B2CWebViewListener Implementation =====
    
    override fun onAuthorizationCodeReceived(code: String, state: String) {
        android.util.Log.d("B2C_AUTH", ">>> onAuthorizationCodeReceived")
        android.util.Log.d("B2C_AUTH", ">>> Received state: $state")
        android.util.Log.d("B2C_AUTH", ">>> Expected state: $currentState")
        
        // Validar state para prevenir CSRF
        if (state != currentState) {
            android.util.Log.e("B2C_AUTH", ">>> STATE MISMATCH! Authentication failed")
            authCallback?.onAuthFailed(
                AuthError.StateMismatch("State mismatch: expected $currentState, got $state")
            )
            return
        }
        
        android.util.Log.d("B2C_AUTH", ">>> State validated! Proceeding with code exchange")
        authCallback?.onAuthorizationCodeReceived(code)
    }
    
    override fun onOAuthError(error: String, description: String) {
        authCallback?.onAuthFailed(AuthError.OAuth(error, description))
    }
    
    override fun onB2CError(error: B2CCustomError) {
        authCallback?.onAuthFailed(AuthError.Custom(error))
    }
    
    override fun onUserCancelled() {
        authCallback?.onAuthCancelled()
    }
    
    override fun onPasswordResetRequired() {
        authCallback?.onPasswordResetRequired()
    }
    
    override fun onNetworkError(errorCode: Int, description: String) {
        authCallback?.onAuthFailed(
            AuthError.Network("Network error ($errorCode): $description", null)
        )
    }
    
    override fun onPageStarted(url: String?) {
        authCallback?.onLoadingStateChanged(true)
    }
    
    override fun onPageFinished(url: String?) {
        authCallback?.onLoadingStateChanged(false)
    }
    
    override fun onLoadingStateChanged(isLoading: Boolean) {
        authCallback?.onLoadingStateChanged(isLoading)
    }
    
    // ===== Private Helpers =====
    
    private fun clearPkceState() {
        currentCodeVerifier = null
        currentState = null
    }
}

/**
 * Callback para eventos del AuthManager.
 */
interface AuthCallback {
    fun onAuthorizationCodeReceived(code: String)
    fun onAuthFailed(error: AuthError)
    fun onAuthCancelled()
    fun onPasswordResetRequired()
    fun onLoadingStateChanged(isLoading: Boolean)
}
