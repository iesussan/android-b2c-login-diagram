package org.cloud.anonymous.androidb2clogin.auth

import org.cloud.anonymous.androidb2clogin.error.B2CCustomError

/**
 * Errores del flujo de autenticación.
 * Equivalente a ios/v3/SwiftB2CLogin/Core/AuthError.swift
 */
sealed class AuthError : Exception() {
    
    // ══════════════════════════════════════════════════════════════════════════
    // Errores de Configuración
    // ══════════════════════════════════════════════════════════════════════════
    
    /**
     * Error de configuración (ej: client_id inválido, redirect_uri mal formado).
     */
    data class Configuration(override val message: String) : AuthError()
    
    /**
     * Servicio no inicializado.
     */
    data object NotInitialized : AuthError() {
        override val message: String = "AuthManager no ha sido inicializado"
    }
    
    // ══════════════════════════════════════════════════════════════════════════
    // Errores de Flujo OAuth
    // ══════════════════════════════════════════════════════════════════════════
    
    /**
     * El parámetro 'state' no coincide (posible ataque CSRF).
     */
    data class StateMismatch(override val message: String) : AuthError()
    
    /**
     * El usuario canceló el flujo de autenticación.
     */
    data object UserCancelled : AuthError() {
        override val message: String = "Autenticación cancelada por el usuario"
    }
    
    /**
     * No se recibió código de autorización.
     */
    data object NoAuthorizationCode : AuthError() {
        override val message: String = "No se recibió código de autorización"
    }
    
    /**
     * No hay refresh token disponible.
     */
    data class NoRefreshToken(override val message: String) : AuthError()
    
    /**
     * Token o código de autorización expirado.
     * Indica que el usuario debe volver a autenticarse.
     */
    data class TokenExpired(override val message: String) : AuthError()
    
    /**
     * Error OAuth estándar.
     */
    data class OAuth(val error: String, val errorDescription: String) : AuthError() {
        override val message: String = "$error: $errorDescription"
    }
    
    // ══════════════════════════════════════════════════════════════════════════
    // Errores de B2C
    // ══════════════════════════════════════════════════════════════════════════
    
    /**
     * Error personalizado de Azure AD B2C.
     */
    data class Custom(val b2cError: B2CCustomError) : AuthError() {
        override val message: String = b2cError.message
    }
    
    // ══════════════════════════════════════════════════════════════════════════
    // Errores de Red
    // ══════════════════════════════════════════════════════════════════════════
    
    /**
     * Error de red durante el intercambio de tokens.
     */
    data class Network(override val message: String, override val cause: Throwable? = null) : AuthError()
    
    /**
     * Error desconocido.
     */
    data class Unknown(override val message: String) : AuthError()
    
    // ══════════════════════════════════════════════════════════════════════════
    // Helpers
    // ══════════════════════════════════════════════════════════════════════════
    
    /**
     * Mensaje amigable para mostrar al usuario.
     */
    val userMessage: String
        get() = when (this) {
            is Configuration -> "Error de configuración: $message"
            is NotInitialized -> "El servicio de autenticación no está listo"
            is StateMismatch -> "Error de seguridad. Por favor, intenta de nuevo."
            is UserCancelled -> "Autenticación cancelada"
            is NoAuthorizationCode -> "No se pudo completar la autenticación"
            is NoRefreshToken -> "Sesión expirada. Por favor, inicia sesión de nuevo."
            is TokenExpired -> message
            is OAuth -> "Error de autenticación: $errorDescription"
            is Custom -> b2cError.userFriendlyMessage
            is Network -> "Error de conexión. Verifica tu internet."
            is Unknown -> message
        }
    
    /**
     * Indica si el error es recuperable (el usuario puede reintentar).
     */
    val isRetryable: Boolean
        get() = when (this) {
            is Configuration -> false
            is NotInitialized -> false
            is StateMismatch -> true
            is UserCancelled -> true
            is NoAuthorizationCode -> true
            is NoRefreshToken -> false
            is TokenExpired -> true  // User can try logging in again
            is OAuth -> true
            is Custom -> b2cError.isRetryable
            is Network -> true
            is Unknown -> true
        }
}
