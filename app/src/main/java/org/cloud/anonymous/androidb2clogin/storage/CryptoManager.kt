package org.cloud.anonymous.androidb2clogin.storage

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * CryptoManager using Android Keystore for secure encryption/decryption.
 * 
 * @Inject constructor enables Hilt to provide this class.
 * @Singleton ensures a single instance throughout the app.
 * 
 * Uses AES-256-GCM encryption with keys stored in Android Keystore,
 * which provides hardware-backed security on supported devices.
 * 
 * This is the modern replacement for the deprecated EncryptedSharedPreferences.
 */
@Singleton
class CryptoManager @Inject constructor() {
    
    companion object {
        private const val KEYSTORE_ALIAS = "b2c_token_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH = 128
        
        // Separator between IV and encrypted data in the stored string
        private const val IV_SEPARATOR = ":"
    }
    
    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply {
        load(null)
    }
    
    /**
     * Encrypts a plain text string and returns a Base64-encoded result.
     * The result contains both the IV and ciphertext for later decryption.
     * 
     * @param plainText The text to encrypt
     * @return Base64-encoded string containing IV:ciphertext, or null if encryption fails
     */
    fun encrypt(plainText: String): String? {
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            
            // Combine IV and encrypted data with separator
            val ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataBase64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
            
            "$ivBase64$IV_SEPARATOR$dataBase64"
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Decrypts a Base64-encoded encrypted string.
     * 
     * @param encryptedData Base64-encoded string containing IV:ciphertext
     * @return The decrypted plain text, or null if decryption fails
     */
    fun decrypt(encryptedData: String): String? {
        return try {
            val parts = encryptedData.split(IV_SEPARATOR)
            if (parts.size != 2) return null
            
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encryptedBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
            
            val decryptedBytes = cipher.doFinal(encryptedBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Encrypts a Long value.
     */
    fun encryptLong(value: Long): String? = encrypt(value.toString())
    
    /**
     * Decrypts to a Long value.
     */
    fun decryptLong(encryptedData: String): Long? = decrypt(encryptedData)?.toLongOrNull()
    
    /**
     * Clears the encryption key from Keystore.
     * This effectively invalidates all previously encrypted data.
     */
    fun clearKey() {
        try {
            if (keyStore.containsAlias(KEYSTORE_ALIAS)) {
                keyStore.deleteEntry(KEYSTORE_ALIAS)
            }
        } catch (e: Exception) {
            // Ignore errors during key deletion
        }
    }
    
    /**
     * Gets the existing secret key or creates a new one if it doesn't exist.
     */
    private fun getOrCreateSecretKey(): SecretKey {
        // Try to get existing key
        val existingKey = keyStore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existingKey != null) {
            return existingKey.secretKey
        }
        
        // Create new key
        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        
        val keyGenParameterSpec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(false) // No biometric required for token access
            .setRandomizedEncryptionRequired(true) // Ensures unique IV for each encryption
            .build()
        
        keyGenerator.init(keyGenParameterSpec)
        return keyGenerator.generateKey()
    }
}
