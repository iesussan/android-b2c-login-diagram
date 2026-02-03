package org.cloud.anonymous.androidb2clogin.ui

import org.cloud.anonymous.androidb2clogin.auth.AuthCallback
import org.cloud.anonymous.androidb2clogin.auth.AuthError
import org.cloud.anonymous.androidb2clogin.auth.AuthenticatedUser
import org.cloud.anonymous.androidb2clogin.auth.AuthManager
import org.cloud.anonymous.androidb2clogin.auth.config.B2CConfiguration
import org.cloud.anonymous.androidb2clogin.data.repository.AuthRepository
import org.cloud.anonymous.androidb2clogin.error.B2CCustomError
import org.cloud.anonymous.androidb2clogin.webview.B2CWebViewListener

/**
 * Fake implementation of AuthManager for testing.
 * 
 * Using a Fake instead of MockK because:
 * - MockK cannot handle Kotlin's Result<T> (inline/value class) properly
 * - ClassCastException occurs when mocking functions returning Result<T>
 * 
 * This follows android-testing best practices:
 * - Fakes provide predictable, controllable behavior
 * - No reflection or bytecode manipulation issues
 * - Full control over test scenarios
 */
class FakeAuthManager : B2CWebViewListener {
    
    // ===== Configurable Results =====
    var exchangeCodeResult: Result<AuthenticatedUser> = Result.failure(AuthError.Configuration("Not configured"))
    var refreshTokenResult: Result<AuthenticatedUser> = Result.failure(AuthError.NoRefreshToken("Not configured"))
    var isAuthenticatedResult: Boolean = false
    var currentUserResult: AuthenticatedUser? = null
    var needsTokenRefreshResult: Boolean = false
    
    // ===== Tracking =====
    var exchangeCodeCalled: Boolean = false
    var exchangeCodeCalledWith: String? = null
    var refreshTokenCalled: Boolean = false
    var signOutCalled: Boolean = false
    
    // ===== Callback =====
    private var authCallback: AuthCallback? = null
    
    // ===== AuthManager Methods =====
    
    fun setAuthCallback(callback: AuthCallback) {
        this.authCallback = callback
    }
    
    fun startAuthorizationFlow(): String {
        return "https://test.b2clogin.com/authorize"
    }
    
    fun startPasswordResetFlow(): String? {
        return "https://test.b2clogin.com/password-reset"
    }
    
    suspend fun exchangeCodeForTokens(code: String): Result<AuthenticatedUser> {
        exchangeCodeCalled = true
        exchangeCodeCalledWith = code
        return exchangeCodeResult
    }
    
    suspend fun refreshAccessToken(): Result<AuthenticatedUser> {
        refreshTokenCalled = true
        return refreshTokenResult
    }
    
    suspend fun getCurrentUser(): AuthenticatedUser? {
        return currentUserResult
    }
    
    suspend fun signOut() {
        signOutCalled = true
    }
    
    suspend fun isAuthenticated(): Boolean {
        return isAuthenticatedResult
    }
    
    suspend fun needsTokenRefresh(): Boolean {
        return needsTokenRefreshResult
    }
    
    fun getRedirectUri(): String = "msauth://test/callback"
    
    // ===== B2CWebViewListener Implementation =====
    
    override fun onAuthorizationCodeReceived(code: String, state: String) {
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
        authCallback?.onAuthFailed(AuthError.Network("Network error: $description"))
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
    
    // ===== Helper Methods =====
    
    fun reset() {
        exchangeCodeResult = Result.failure(AuthError.Configuration("Not configured"))
        refreshTokenResult = Result.failure(AuthError.NoRefreshToken("Not configured"))
        isAuthenticatedResult = false
        currentUserResult = null
        needsTokenRefreshResult = false
        exchangeCodeCalled = false
        exchangeCodeCalledWith = null
        refreshTokenCalled = false
        signOutCalled = false
    }
}
