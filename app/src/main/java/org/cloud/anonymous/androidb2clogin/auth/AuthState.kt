package org.cloud.anonymous.androidb2clogin.auth

/**
 * Estados posibles del flujo de autenticación.
 * Equivalente a ios/v3/SwiftB2CLogin/Core/AuthState.swift
 */
sealed class AuthState {
    
    /**
     * Estado inicial. Sin sesión activa.
     */
    data object Idle : AuthState()
    
    /**
     * Autenticación en progreso (WebView visible).
     */
    data object Authenticating : AuthState()
    
    /**
     * Usuario autenticado exitosamente.
     */
    data class Authenticated(val user: AuthenticatedUser) : AuthState()
    
    /**
     * Autenticación fallida con error.
     */
    data class Failed(val error: AuthError) : AuthState()
    
    // ══════════════════════════════════════════════════════════════════════════
    // Helpers
    // ══════════════════════════════════════════════════════════════════════════
    
    val isAuthenticated: Boolean
        get() = this is Authenticated
    
    val isAuthenticating: Boolean
        get() = this is Authenticating
    
    val userOrNull: AuthenticatedUser?
        get() = (this as? Authenticated)?.user
    
    val errorOrNull: AuthError?
        get() = (this as? Failed)?.error
}
