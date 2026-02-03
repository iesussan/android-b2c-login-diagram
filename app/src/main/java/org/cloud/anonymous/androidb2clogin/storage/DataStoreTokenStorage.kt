package org.cloud.anonymous.androidb2clogin.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.cloud.anonymous.androidb2clogin.network.TokenResponse
import javax.inject.Inject
import javax.inject.Singleton

// Extension property for DataStore singleton
private val Context.tokenDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "b2c_tokens"
)

/**
 * Modern implementation of TokenStorage using Jetpack DataStore with Android Keystore encryption.
 * 
 * @Inject constructor enables Hilt to provide this implementation.
 * @Singleton ensures a single instance throughout the app.
 * 
 * This replaces the deprecated EncryptedSharedPreferences approach:
 * - Uses DataStore for async, coroutine-based storage
 * - Uses CryptoManager for AES-256-GCM encryption via Android Keystore
 * - All sensitive data is encrypted before storage
 * - Keys are hardware-backed on supported devices
 */
@Singleton
class DataStoreTokenStorage @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val cryptoManager: CryptoManager
) : TokenStorage {
    
    private companion object {
        // Preference keys for encrypted token data
        val KEY_ACCESS_TOKEN = stringPreferencesKey("encrypted_access_token")
        val KEY_REFRESH_TOKEN = stringPreferencesKey("encrypted_refresh_token")
        val KEY_ID_TOKEN = stringPreferencesKey("encrypted_id_token")
        val KEY_EXPIRES_AT = stringPreferencesKey("encrypted_expires_at")
        val KEY_TOKEN_TYPE = stringPreferencesKey("encrypted_token_type")
        
        // Buffer of 60 seconds before actual expiration
        const val EXPIRY_BUFFER_SECONDS = 60L
    }
    
    private val dataStore = context.tokenDataStore
    
    override suspend fun saveTokens(response: TokenResponse) {
        val expiresAt = System.currentTimeMillis() + (response.effectiveExpiresIn * 1000L)
        
        dataStore.edit { preferences ->
            // Encrypt and store access token (use effective token - may be id_token if no access_token)
            cryptoManager.encrypt(response.effectiveAccessToken)?.let {
                preferences[KEY_ACCESS_TOKEN] = it
            }
            
            // Encrypt and store optional tokens
            response.refreshToken?.let { token ->
                cryptoManager.encrypt(token)?.let {
                    preferences[KEY_REFRESH_TOKEN] = it
                }
            }
            
            // Encrypt and store ID token (always present)
            cryptoManager.encrypt(response.idToken)?.let {
                preferences[KEY_ID_TOKEN] = it
            }
            
            // Encrypt and store expiration timestamp
            cryptoManager.encryptLong(expiresAt)?.let {
                preferences[KEY_EXPIRES_AT] = it
            }
            
            // Encrypt and store token type
            response.tokenType?.let { type ->
                cryptoManager.encrypt(type)?.let {
                    preferences[KEY_TOKEN_TYPE] = it
                }
            }
        }
    }
    
    override suspend fun getAccessToken(): String? {
        if (isAccessTokenExpired()) {
            return null
        }
        
        return dataStore.data.map { preferences ->
            preferences[KEY_ACCESS_TOKEN]?.let { encrypted ->
                cryptoManager.decrypt(encrypted)
            }
        }.first()
    }
    
    override suspend fun getRefreshToken(): String? {
        return dataStore.data.map { preferences ->
            preferences[KEY_REFRESH_TOKEN]?.let { encrypted ->
                cryptoManager.decrypt(encrypted)
            }
        }.first()
    }
    
    override suspend fun getIdToken(): String? {
        return dataStore.data.map { preferences ->
            preferences[KEY_ID_TOKEN]?.let { encrypted ->
                cryptoManager.decrypt(encrypted)
            }
        }.first()
    }
    
    override suspend fun hasTokens(): Boolean {
        return dataStore.data.map { preferences ->
            preferences[KEY_ACCESS_TOKEN] != null
        }.first()
    }
    
    override suspend fun isAccessTokenExpired(): Boolean {
        val expiresAt = getAccessTokenExpiry() ?: return true
        val nowWithBuffer = System.currentTimeMillis() + (EXPIRY_BUFFER_SECONDS * 1000L)
        return nowWithBuffer >= expiresAt
    }
    
    override suspend fun clearAll() {
        dataStore.edit { preferences ->
            preferences.clear()
        }
        // Optionally clear the encryption key to fully invalidate old data
        // cryptoManager.clearKey()
    }
    
    override suspend fun getAccessTokenExpiry(): Long? {
        return dataStore.data.map { preferences ->
            preferences[KEY_EXPIRES_AT]?.let { encrypted ->
                cryptoManager.decryptLong(encrypted)
            }
        }.first()
    }
}
