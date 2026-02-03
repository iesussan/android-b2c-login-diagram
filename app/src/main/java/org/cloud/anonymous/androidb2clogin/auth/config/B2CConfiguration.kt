package org.cloud.anonymous.androidb2clogin.auth.config

/**
 * Configuración de Azure AD B2C.
 * Equivalente a ios/v3/SwiftB2CLogin/B2C/B2CConfiguration.swift
 */
data class B2CConfiguration(
    val tenantName: String,
    val tenantId: String,
    val clientId: String,
    val signInPolicy: String,
    val passwordResetPolicy: String? = null,
    val redirectUri: String,
    val scopes: List<String> = listOf("openid", "profile", "offline_access")
) {
    // ══════════════════════════════════════════════════════════════════════════
    // ENDPOINTS B2C (Generados automáticamente)
    // ══════════════════════════════════════════════════════════════════════════
    
    val baseUrl: String
        get() = "https://$tenantName.b2clogin.com/$tenantName.onmicrosoft.com/$signInPolicy/"
    
    val authorizeEndpoint: String
        get() = "${baseUrl}oauth2/v2.0/authorize"
    
    val tokenEndpoint: String
        get() = "${baseUrl}oauth2/v2.0/token"
    
    val logoutEndpoint: String
        get() = "${baseUrl}oauth2/v2.0/logout"
    
    // ══════════════════════════════════════════════════════════════════════════
    // DEBUG
    // ══════════════════════════════════════════════════════════════════════════
    
    val debugDescription: String
        get() = """
            |B2CConfiguration:
            |  Tenant: $tenantName
            |  Policy: $signInPolicy
            |  ClientID: $clientId
            |  RedirectURI: $redirectUri
            |  Scopes: ${scopes.joinToString(", ")}
            |  AuthorizeEndpoint: $authorizeEndpoint
            |  TokenEndpoint: $tokenEndpoint
        """.trimMargin()
}
