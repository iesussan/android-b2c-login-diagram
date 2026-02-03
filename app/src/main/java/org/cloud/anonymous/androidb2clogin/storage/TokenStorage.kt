package org.cloud.anonymous.androidb2clogin.storage

import org.cloud.anonymous.androidb2clogin.network.TokenResponse

/**
 * Interfaz para almacenamiento seguro de tokens.
 * Permite implementaciones alternativas para testing.
 */
interface TokenStorage {
    
    /**
     * Guarda la respuesta completa de tokens.
     */
    suspend fun saveTokens(response: TokenResponse)
    
    /**
     * Obtiene el access token actual, o null si no existe o expiró.
     */
    suspend fun getAccessToken(): String?
    
    /**
     * Obtiene el refresh token actual, o null si no existe.
     */
    suspend fun getRefreshToken(): String?
    
    /**
     * Obtiene el ID token actual, o null si no existe.
     */
    suspend fun getIdToken(): String?
    
    /**
     * Verifica si hay tokens almacenados (posiblemente expirados).
     */
    suspend fun hasTokens(): Boolean
    
    /**
     * Verifica si el access token actual está expirado.
     */
    suspend fun isAccessTokenExpired(): Boolean
    
    /**
     * Elimina todos los tokens almacenados.
     */
    suspend fun clearAll()
    
    /**
     * Obtiene el timestamp de expiración del access token.
     */
    suspend fun getAccessTokenExpiry(): Long?
}
