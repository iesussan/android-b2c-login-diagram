package org.cloud.anonymous.androidb2clogin.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.cloud.anonymous.androidb2clogin.BuildConfig
import org.cloud.anonymous.androidb2clogin.auth.AuthManager
import org.cloud.anonymous.androidb2clogin.auth.config.B2CConfiguration
import org.cloud.anonymous.androidb2clogin.data.repository.AuthRepository
import javax.inject.Singleton

/**
 * Hilt module for providing application-wide dependencies.
 * 
 * Provides:
 * - B2CConfiguration: Azure AD B2C configuration (from BuildConfig/local.properties)
 * - AuthManager: Main authentication orchestrator (uses AuthRepository)
 * 
 * B2C secrets are loaded from local.properties → BuildConfig at compile time.
 * This keeps secrets out of the git repository.
 * 
 * Following android-data-layer skill:
 * - AuthManager now depends on AuthRepository, not TokenService/TokenStorage directly
 * - This improves testability and separation of concerns
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    
    @Provides
    @Singleton
    fun provideB2CConfiguration(): B2CConfiguration {
        // Validate configuration at runtime
        require(BuildConfig.B2C_TENANT_NAME.isNotBlank()) {
            "B2C_TENANT_NAME not configured. Check local.properties"
        }
        require(BuildConfig.B2C_CLIENT_ID.isNotBlank()) {
            "B2C_CLIENT_ID not configured. Check local.properties"
        }
        
        return B2CConfiguration(
            tenantName = BuildConfig.B2C_TENANT_NAME,
            tenantId = BuildConfig.B2C_TENANT_ID,
            clientId = BuildConfig.B2C_CLIENT_ID,
            signInPolicy = BuildConfig.B2C_SIGN_IN_POLICY,
            passwordResetPolicy = BuildConfig.B2C_PASSWORD_RESET_POLICY.ifBlank { null },
            redirectUri = BuildConfig.B2C_REDIRECT_URI,
            scopes = listOf(
                "openid",
                "profile",
                "offline_access"
            )
        )
    }
    
    @Provides
    @Singleton
    fun provideAuthManager(
        config: B2CConfiguration,
        authRepository: AuthRepository
    ): AuthManager {
        return AuthManager(
            config = config,
            authRepository = authRepository,
            enableLogging = BuildConfig.DEBUG
        )
    }
}
