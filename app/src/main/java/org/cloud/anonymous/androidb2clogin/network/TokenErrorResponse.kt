package org.cloud.anonymous.androidb2clogin.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Respuesta de error del endpoint /token de Azure AD B2C.
 * 
 * B2C devuelve este formato cuando hay un error en el token exchange:
 * - invalid_grant: Código expirado, code_verifier incorrecto, etc.
 * - invalid_request: Parámetros faltantes o inválidos
 * - invalid_client: client_id no registrado
 */
@Serializable
data class TokenErrorResponse(
    @SerialName("error")
    val error: String,
    
    @SerialName("error_description")
    val errorDescription: String? = null,
    
    @SerialName("error_codes")
    val errorCodes: List<Int>? = null,
    
    @SerialName("timestamp")
    val timestamp: String? = null,
    
    @SerialName("trace_id")
    val traceId: String? = null,
    
    @SerialName("correlation_id")
    val correlationId: String? = null
) {
    /**
     * Mensaje de error amigable para mostrar al usuario
     */
    fun toUserMessage(): String = when (error) {
        "invalid_grant" -> "El código de autorización expiró o es inválido. Por favor, intenta iniciar sesión de nuevo."
        "invalid_request" -> "Solicitud inválida: ${errorDescription ?: "parámetros incorrectos"}"
        "invalid_client" -> "Error de configuración de la aplicación"
        "unauthorized_client" -> "La aplicación no está autorizada"
        else -> errorDescription ?: "Error de autenticación: $error"
    }
    
    /**
     * Descripción técnica para debugging
     */
    fun toTechnicalMessage(): String = buildString {
        append("B2C Token Error: $error")
        errorDescription?.let { append("\nDescription: $it") }
        errorCodes?.let { append("\nError codes: ${it.joinToString(", ")}") }
        traceId?.let { append("\nTrace ID: $it") }
        correlationId?.let { append("\nCorrelation ID: $it") }
    }
}
