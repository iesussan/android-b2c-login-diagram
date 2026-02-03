package org.cloud.anonymous.androidb2clogin.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Respuesta del endpoint /token de Azure AD B2C.
 * 
 * B2C returns different fields depending on the scopes requested:
 * - With API scopes: Returns access_token + expires_in
 * - Without API scopes (identity only): Returns id_token + id_token_expires_in
 * 
 * Uses kotlinx.serialization for compile-time safety and better performance.
 */
@Serializable
data class TokenResponse(
    // Access token - may be null if no API scopes requested
    @SerialName("access_token")
    val accessToken: String? = null,
    
    @SerialName("refresh_token")
    val refreshToken: String? = null,
    
    // ID token - always present for identity scopes
    @SerialName("id_token")
    val idToken: String,
    
    // Standard expires_in for access_token
    @SerialName("expires_in")
    val expiresIn: Long? = null,
    
    // B2C-specific: expires_in for id_token when no access_token
    @SerialName("id_token_expires_in")
    val idTokenExpiresIn: Long? = null,
    
    @SerialName("token_type")
    val tokenType: String? = null,
    
    @SerialName("scope")
    val scope: String? = null,
    
    // B2C-specific fields
    @SerialName("not_before")
    val notBefore: Long? = null,
    
    @SerialName("profile_info")
    val profileInfo: String? = null,
    
    @SerialName("refresh_token_expires_in")
    val refreshTokenExpiresIn: Long? = null
) {
    /**
     * Get the effective access token.
     * Falls back to id_token if no access_token (identity-only scopes).
     */
    val effectiveAccessToken: String
        get() = accessToken ?: idToken
    
    /**
     * Get the effective expiration time in seconds.
     * Uses expires_in if available, otherwise id_token_expires_in.
     */
    val effectiveExpiresIn: Long
        get() = expiresIn ?: idTokenExpiresIn ?: 3600L
}
