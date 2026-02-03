package org.cloud.anonymous.androidb2clogin.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.cloud.anonymous.androidb2clogin.storage.DataStoreTokenStorage
import org.cloud.anonymous.androidb2clogin.storage.TokenStorage
import javax.inject.Singleton

/**
 * Hilt module for storage-related bindings.
 * 
 * Uses @Binds to bind the TokenStorage interface to its implementation.
 * This is cleaner than @Provides for simple interface-to-implementation bindings.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class StorageModule {
    
    @Binds
    @Singleton
    abstract fun bindTokenStorage(impl: DataStoreTokenStorage): TokenStorage
}
