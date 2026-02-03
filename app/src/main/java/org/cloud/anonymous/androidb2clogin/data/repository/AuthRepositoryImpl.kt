package org.cloud.anonymous.androidb2clogin.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.cloud.anonymous.androidb2clogin.auth.AuthError
import org.cloud.anonymous.androidb2clogin.auth.AuthenticatedUser
import org.cloud.anonymous.androidb2clogin.di.IoDispatcher
import org.cloud.anonymous.androidb2clogin.network.TokenErrorResponse
import org.cloud.anonymous.androidb2clogin.network.TokenResponse
import org.cloud.anonymous.androidb2clogin.network.TokenService
import org.cloud.anonymous.androidb2clogin.storage.TokenStorage
import org.cloud.anonymous.androidb2clogin.util.JwtDecoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of AuthRepository following android-data-layer skill.
 * 
 * This class is the Single Source of Truth (SSOT) for authentication data:
 * - Coordinates between TokenService (remote) and TokenStorage (local)
 * - All data operations go through this repository
 * - Handles B2C error responses properly
 * - Dispatcher is injected for testability
 * 
 * @Inject constructor enables Hilt to provide dependencies automatically.
 * @Singleton ensures a single instance throughout the app lifecycle.
 */
@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val tokenService: TokenService,
    private val tokenStorage: TokenStorage,
    private val json: Json,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : AuthRepository {
    
    /**
     * Observable stream of current user state.
     * Uses MutableStateFlow for proper reactivity - re-emits on every auth state change.
     * 
     * Following android-coroutines skill:
     * - StateFlow for observable state (hot stream)
     * - Private mutable, public immutable exposure
     */
    private val _currentUser = MutableStateFlow<AuthenticatedUser?>(null)
    override val currentUserFlow: StateFlow<AuthenticatedUser?> = _currentUser.asStateFlow()
    
    override suspend fun exchangeCodeForTokens(
        tokenEndpoint: String,
        code: String,
        redirectUri: String,
        clientId: String,
        codeVerifier: String
    ): Result<AuthenticatedUser> = withContext(ioDispatcher) {
        try {
            android.util.Log.d("B2C_REPO", ">>> exchangeCodeForTokens")
            android.util.Log.d("B2C_REPO", ">>> Endpoint: $tokenEndpoint")
            android.util.Log.d("B2C_REPO", ">>> RedirectUri: $redirectUri")
            android.util.Log.d("B2C_REPO", ">>> ClientId: $clientId")
            android.util.Log.d("B2C_REPO", ">>> CodeVerifier length: ${codeVerifier.length}")
            android.util.Log.d("B2C_REPO", ">>> Code length: ${code.length}")
            
            val response = tokenService.exchangeCode(
                url = tokenEndpoint,
                grantType = "authorization_code",
                code = code,
                redirectUri = redirectUri,
                clientId = clientId,
                codeVerifier = codeVerifier
            )
            
            android.util.Log.d("B2C_REPO", ">>> HTTP Response code: ${response.code()}")
            
            // Get raw response body
            val responseBodyString = response.body()?.string()
                ?: response.errorBody()?.string()
                ?: return@withContext Result.failure(
                    AuthError.Network("Empty response from B2C", null)
                )
            
            android.util.Log.d("B2C_REPO", ">>> Response body: $responseBodyString")
            
            // Try to parse as TokenResponse first
            parseTokenResponse(responseBodyString, response.code())
        } catch (e: CancellationException) {
            throw e  // Rethrow to respect structured concurrency
        } catch (e: Exception) {
            android.util.Log.e("B2C_REPO", ">>> Exchange failed: ${e.javaClass.simpleName}: ${e.message}")
            e.printStackTrace()
            Result.failure(AuthError.Network(e.message ?: "Token exchange failed", e))
        }
    }
    
    override suspend fun refreshAccessToken(
        tokenEndpoint: String,
        clientId: String,
        scopes: String
    ): Result<AuthenticatedUser> = withContext(ioDispatcher) {
        val refreshToken = tokenStorage.getRefreshToken()
            ?: return@withContext Result.failure(
                AuthError.NoRefreshToken("No refresh token available")
            )
        
        try {
            val response = tokenService.refreshToken(
                url = tokenEndpoint,
                refreshToken = refreshToken,
                clientId = clientId,
                scope = scopes
            )
            
            // Get raw response body
            val responseBodyString = response.body()?.string()
                ?: response.errorBody()?.string()
                ?: return@withContext Result.failure(
                    AuthError.Network("Empty response from B2C", null)
                )
            
            parseTokenResponse(responseBodyString, response.code())
        } catch (e: CancellationException) {
            throw e  // Rethrow to respect structured concurrency
        } catch (e: Exception) {
            Result.failure(AuthError.Network(e.message ?: "Token refresh failed", e))
        }
    }
    
    override suspend fun getCurrentUser(): AuthenticatedUser? = withContext(ioDispatcher) {
        val idToken = tokenStorage.getIdToken() ?: return@withContext null
        val accessToken = tokenStorage.getAccessToken()
        
        try {
            val claims = JwtDecoder.extractClaims(idToken)
            AuthenticatedUser(
                accessToken = accessToken ?: "",
                idToken = idToken,
                claims = claims,
                isAccessTokenValid = accessToken != null
            )
        } catch (e: CancellationException) {
            throw e  // Rethrow to respect structured concurrency
        } catch (e: Exception) {
            null
        }
    }
    
    override suspend fun isAuthenticated(): Boolean = 
        withContext(ioDispatcher) { tokenStorage.hasTokens() }
    
    override suspend fun needsTokenRefresh(): Boolean = withContext(ioDispatcher) {
        tokenStorage.isAccessTokenExpired() && tokenStorage.getRefreshToken() != null
    }
    
    override suspend fun signOut() = withContext(ioDispatcher) {
        tokenStorage.clearAll()
        _currentUser.value = null  // Clear user state on sign out
    }
    
    /**
     * Extract AuthenticatedUser from TokenResponse.
     * Uses ID token for user claims.
     * Uses effectiveAccessToken which falls back to id_token if no access_token.
     */
    private fun extractUserFromTokens(response: TokenResponse): AuthenticatedUser {
        val idToken = response.idToken
        val claims = JwtDecoder.extractClaims(idToken)
        
        return AuthenticatedUser(
            accessToken = response.effectiveAccessToken,
            idToken = idToken,
            claims = claims,
            isAccessTokenValid = response.accessToken != null
        )
    }
    
    /**
     * Parse the response body and determine if it's a token or error response.
     * B2C may return HTTP 200 with an error JSON, so we need to check the content.
     */
    private suspend fun parseTokenResponse(responseBody: String, httpCode: Int): Result<AuthenticatedUser> {
        // First, check if it looks like an error response (has "error" field)
        if (responseBody.contains("\"error\"")) {
            android.util.Log.e("B2C_REPO", ">>> Response contains error field")
            return Result.failure(parseB2CError(responseBody, httpCode))
        }
        
        // Try to parse as TokenResponse
        return try {
            val tokenResponse = json.decodeFromString<TokenResponse>(responseBody)
            
            android.util.Log.d("B2C_REPO", ">>> Token response SUCCESS!")
            android.util.Log.d("B2C_REPO", ">>> AccessToken present: ${tokenResponse.accessToken != null}")
            android.util.Log.d("B2C_REPO", ">>> IdToken length: ${tokenResponse.idToken.length}")
            android.util.Log.d("B2C_REPO", ">>> EffectiveAccessToken length: ${tokenResponse.effectiveAccessToken.length}")
            
            // Save tokens to local storage (SSOT)
            tokenStorage.saveTokens(tokenResponse)
            
            // Extract user and update StateFlow
            val user = extractUserFromTokens(tokenResponse)
            _currentUser.value = user
            
            Result.success(user)
        } catch (e: Exception) {
            android.util.Log.e("B2C_REPO", ">>> Failed to parse token response: ${e.message}")
            android.util.Log.e("B2C_REPO", ">>> Raw response: $responseBody")
            
            // Maybe it was an error response after all
            Result.failure(parseB2CError(responseBody, httpCode))
        }
    }
    
    /**
     * Parse B2C error response into AuthError.
     * B2C returns structured JSON errors that we can parse for better UX.
     */
    private fun parseB2CError(errorBody: String?, httpCode: Int): AuthError {
        if (errorBody.isNullOrBlank()) {
            return AuthError.Network("B2C error (HTTP $httpCode)", null)
        }
        
        return try {
            val errorResponse = json.decodeFromString<TokenErrorResponse>(errorBody)
            android.util.Log.e("B2C_REPO", ">>> Parsed B2C error: ${errorResponse.error}")
            android.util.Log.e("B2C_REPO", ">>> Description: ${errorResponse.errorDescription}")
            
            when (errorResponse.error) {
                "invalid_grant" -> AuthError.TokenExpired(
                    errorResponse.toUserMessage()
                )
                "invalid_request" -> AuthError.Configuration(
                    errorResponse.toUserMessage()
                )
                "invalid_client" -> AuthError.Configuration(
                    "Client ID not registered: ${errorResponse.errorDescription}"
                )
                else -> AuthError.OAuth(
                    errorResponse.error,
                    errorResponse.errorDescription ?: "Unknown B2C error"
                )
            }
        } catch (e: Exception) {
            android.util.Log.e("B2C_REPO", ">>> Failed to parse error JSON: $errorBody")
            AuthError.Network("B2C error: $errorBody", e)
        }
    }
}
