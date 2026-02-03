package org.cloud.anonymous.androidb2clogin.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import io.mockk.mockk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import org.cloud.anonymous.androidb2clogin.network.TokenService
import org.cloud.anonymous.androidb2clogin.storage.TokenStorage
import javax.inject.Singleton

/**
 * Test module that replaces production dependencies with mocks for Hilt tests.
 * 
 * Following android-testing skill:
 * - @TestInstallIn replaces production modules in test builds
 * - Provides mock implementations for testing
 * - StandardTestDispatcher for coroutine testing
 */
@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [NetworkModule::class, StorageModule::class, DispatcherModule::class]
)
object TestAppModule {
    
    // ===== Mock Dependencies =====
    
    @Provides
    @Singleton
    fun provideTokenService(): TokenService = mockk(relaxed = true)
    
    @Provides
    @Singleton
    fun provideTokenStorage(): TokenStorage = mockk(relaxed = true)
    
    // ===== Test Dispatchers =====
    
    private val testDispatcher = StandardTestDispatcher()
    
    @IoDispatcher
    @Provides
    fun provideIoDispatcher(): CoroutineDispatcher = testDispatcher
    
    @DefaultDispatcher
    @Provides
    fun provideDefaultDispatcher(): CoroutineDispatcher = testDispatcher
    
    @MainDispatcher
    @Provides
    fun provideMainDispatcher(): CoroutineDispatcher = testDispatcher
}
