package org.cloud.anonymous.androidb2clogin.auth

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/**
 * Generador de PKCE (Proof Key for Code Exchange) según RFC 7636.
 * Protege el flujo de autorización contra ataques de intercepción.
 *
 * @see <a href="https://tools.ietf.org/html/rfc7636">RFC 7636</a>
 */
class PkceManager {
    
    /**
     * Genera un code_verifier aleatorio.
     */
    fun generateCodeVerifier(): String = generateSecureRandomString(64)
    
    /**
     * Genera un state aleatorio para protección CSRF.
     */
    fun generateState(): String = UUID.randomUUID().toString()
    
    /**
     * Genera el code_challenge a partir del verifier.
     */
    fun generateCodeChallenge(verifier: String): String {
        return verifier
            .toByteArray(Charsets.US_ASCII)
            .let { MessageDigest.getInstance("SHA-256").digest(it) }
            .let { 
                Base64.encodeToString(
                    it, 
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                ) 
            }
    }
    
    /**
     * Genera un string aleatorio criptográficamente seguro.
     * Usa solo caracteres permitidos por RFC 7636: [A-Z] / [a-z] / [0-9] / "-" / "." / "_" / "~"
     */
    private fun generateSecureRandomString(length: Int): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        val random = SecureRandom()
        return buildString(length) {
            repeat(length) {
                append(chars[random.nextInt(chars.length)])
            }
        }
    }
}
