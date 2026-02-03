package org.cloud.anonymous.androidb2clogin.util

import android.util.Base64
import org.cloud.anonymous.androidb2clogin.auth.AuthenticatedUser
import org.json.JSONObject

/**
 * Decodificador de JSON Web Tokens (JWT).
 * Extrae los claims del ID token de Azure AD B2C.
 */
object JwtDecoder {
    
    /**
     * Decodifica un ID token JWT y extrae los claims del usuario.
     *
     * @param idToken El ID token JWT de B2C
     * @return UserClaims con la información del usuario
     */
    fun decode(idToken: String): AuthenticatedUser.UserClaims {
        return try {
            val payload = extractPayload(idToken)
            val json = JSONObject(payload)
            
            AuthenticatedUser.UserClaims(
                givenName = json.optString("given_name").ifBlank { null },
                familyName = json.optString("family_name").ifBlank { null },
                emails = extractEmails(json),
                objectId = json.optString("oid").ifBlank { 
                    json.optString("sub").ifBlank { null } 
                },
                subject = json.optString("sub").ifBlank { null },
                name = json.optString("name").ifBlank { null },
                email = json.optString("email").ifBlank { null },
                raw = jsonToMap(json)
            )
        } catch (e: Exception) {
            // Si falla el parseo, devolver claims vacíos
            AuthenticatedUser.UserClaims(
                givenName = null,
                familyName = null,
                emails = emptyList(),
                objectId = null,
                subject = null,
                name = null,
                email = null,
                raw = emptyMap()
            )
        }
    }
    
    /**
     * Alias for decode - extracts claims from ID token.
     */
    fun extractClaims(idToken: String): AuthenticatedUser.UserClaims = decode(idToken)
    
    /**
     * Extrae el payload (segunda parte) del JWT y lo decodifica de Base64.
     */
    private fun extractPayload(jwt: String): String {
        val parts = jwt.split(".")
        require(parts.size == 3) { "JWT inválido: debe tener 3 partes" }
        
        // La segunda parte es el payload
        var payload = parts[1]
        
        // Agregar padding si es necesario (Base64 URL-safe puede omitirlo)
        val remainder = payload.length % 4
        if (remainder > 0) {
            payload += "=".repeat(4 - remainder)
        }
        
        // Reemplazar caracteres URL-safe por estándar Base64
        payload = payload.replace('-', '+').replace('_', '/')
        
        val decoded = Base64.decode(payload, Base64.DEFAULT)
        return String(decoded, Charsets.UTF_8)
    }
    
    /**
     * Extrae los emails del JSON (puede ser un array o string).
     */
    private fun extractEmails(json: JSONObject): List<String> {
        return when {
            json.has("emails") -> {
                val emailsArray = json.optJSONArray("emails")
                if (emailsArray != null) {
                    (0 until emailsArray.length()).mapNotNull { 
                        emailsArray.optString(it).ifBlank { null }
                    }
                } else {
                    listOfNotNull(json.optString("emails").ifBlank { null })
                }
            }
            json.has("email") -> listOfNotNull(json.optString("email").ifBlank { null })
            else -> emptyList()
        }
    }
    
    /**
     * Convierte un JSONObject a un Map.
     */
    private fun jsonToMap(json: JSONObject): Map<String, Any?> {
        return json.keys().asSequence().associateWith { key ->
            when (val value = json.opt(key)) {
                JSONObject.NULL -> null
                is JSONObject -> jsonToMap(value)
                else -> value
            }
        }
    }
}
