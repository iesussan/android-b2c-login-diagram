package org.cloud.anonymous.androidb2clogin.data.repository

import kotlinx.coroutines.flow.StateFlow
import org.cloud.anonymous.androidb2clogin.auth.AuthenticatedUser

/**
 * Repository interface for authentication data operations.
 * 
 * Following android-data-layer skill:
 * - Single Source of Truth (SSOT) for auth state
 * - Coordinates between remote (TokenService) and local (TokenStorage) data sources
 * - Exposes data via suspend functions and Flow
 * 
 * Responsibilities:
 * - Token exchange (remote → local)
 * - Token refresh (remote → local)
 * - User session management (local)
 */
interface AuthRepository {
    
    /**
     * Observable stream of current authenticated user.
     * Uses StateFlow for proper reactivity - automatically re-emits on auth state changes.
     * Emits null when user is signed out.
     */
    val currentUserFlow: StateFlow<AuthenticatedUser?>
    
    /**
     * Exchange authorization code for tokens and save them locally.
     * 
     * @param tokenEndpoint The B2C token endpoint URL
     * @param code The authorization code received from WebView
     * @param redirectUri The registered redirect URI
     * @param clientId The application client ID
     * @param codeVerifier The PKCE code verifier
     * @return Result containing AuthenticatedUser on success, or AuthError on failure
     */
    suspend fun exchangeCodeForTokens(
        tokenEndpoint: String,
        code: String,
        redirectUri: String,
        clientId: String,
        codeVerifier: String
    ): Result<AuthenticatedUser>
    
    /**
     * Refresh access token using stored refresh token.
     * 
     * @param tokenEndpoint The B2C token endpoint URL
     * @param clientId The application client ID
     * @param scopes Space-separated list of scopes
     * @return Result containing AuthenticatedUser on success, or AuthError on failure
     */
    suspend fun refreshAccessToken(
        tokenEndpoint: String,
        clientId: String,
        scopes: String
    ): Result<AuthenticatedUser>
    
    /**
     * Get current user from local storage.
     * Returns null if no valid tokens exist.
     */
    suspend fun getCurrentUser(): AuthenticatedUser?
    
    /**
     * Check if user has valid or refreshable tokens.
     */
    suspend fun isAuthenticated(): Boolean
    
    /**
     * Check if access token is expired but refresh token is available.
     */
    suspend fun needsTokenRefresh(): Boolean
    
    /**
     * Clear all tokens and sign out the user.
     */
    suspend fun signOut()
}
