package org.cloud.anonymous.androidb2clogin.error

import java.net.URLDecoder

/**
 * Representa un error personalizado de Azure AD B2C.
 * Equivalente a ios/v3/SwiftB2CLogin/B2C/B2CCustomError.swift
 *
 * Estos errores vienen en los query parameters de la URL:
 * - b2c_error_code: Código de error (ej: AADB2C90118)
 * - error_description: Mensaje descriptivo
 */
data class B2CCustomError(
    val code: String,
    val description: String,
    val originalUrl: String? = null,
    val status: String = "400"
) {
    // Alias for compatibility
    val errorCode: String get() = code
    val message: String get() = description
    
    // Decoded message (URL decode)
    private val decodedMessage: String
        get() = try {
            URLDecoder.decode(description, "UTF-8")
        } catch (e: Exception) {
            description
        }
    
    /**
     * Indica si el error es recuperable (el usuario puede reintentar).
     * Ej: Contraseña incorrecta vs. Cuenta bloqueada.
     */
    val isRetryable: Boolean
        get() = when {
            // Contraseña olvidada - el usuario puede usar "Forgot password"
            errorCode == "AADB2C90118" -> true
            // Email ya registrado - puede usar "Sign in" en vez de "Sign up"
            errorCode == "AADB2C99002" -> true
            // Cancelado por el usuario
            errorCode == "AADB2C90091" -> true
            // Otros errores generalmente son reintentables
            else -> true
        }
    
    /**
     * Mensaje amigable para mostrar al usuario.
     */
    val userFriendlyMessage: String
        get() = when (errorCode) {
            "AADB2C90118" -> "Has solicitado restablecer tu contraseña."
            "AADB2C90091" -> "Operación cancelada."
            "AADB2C99002" -> "Este correo ya está registrado. Inicia sesión."
            else -> decodedMessage.ifBlank { "Error de autenticación: $errorCode" }
        }
    
    companion object {
        /**
         * Códigos de error B2C conocidos.
         */
        const val PASSWORD_RESET = "AADB2C90118"
        const val USER_CANCELLED = "AADB2C90091"
        const val EMAIL_EXISTS = "AADB2C99002"
    }
}
