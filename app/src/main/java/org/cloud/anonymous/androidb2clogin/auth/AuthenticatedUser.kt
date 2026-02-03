package org.cloud.anonymous.androidb2clogin.auth

import java.util.Date

/**
 * Representa un usuario autenticado con sus claims del ID token.
 * Equivalente a ios/v3/SwiftB2CLogin/Core/AuthState.swift (AuthenticatedUser)
 */
data class AuthenticatedUser(
    val accessToken: String,
    val idToken: String?,
    val refreshToken: String? = null,
    val expiresOn: Date? = null,
    val claims: UserClaims,
    val isAccessTokenValid: Boolean = true
) {
    /**
     * Claims extraídos del ID token.
     */
    data class UserClaims(
        val givenName: String?,
        val familyName: String?,
        val emails: List<String>,
        val objectId: String?,
        val subject: String? = null,
        val name: String? = null,
        val email: String? = null,
        val raw: Map<String, Any?>
    ) {
        val displayName: String
            get() = name ?: listOfNotNull(givenName, familyName)
                .joinToString(" ")
                .ifBlank { emails.firstOrNull() ?: "Usuario" }
        
        val primaryEmail: String?
            get() = email ?: emails.firstOrNull()
    }
    
    /**
     * Verifica si el access token ha expirado.
     */
    val isExpired: Boolean
        get() = expiresOn?.let { Date().after(it) } ?: false
    
    /**
     * Nombre para mostrar del usuario.
     */
    val displayName: String
        get() = claims.displayName
}
