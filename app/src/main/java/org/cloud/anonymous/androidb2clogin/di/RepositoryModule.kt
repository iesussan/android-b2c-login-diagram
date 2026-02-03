package org.cloud.anonymous.androidb2clogin.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.cloud.anonymous.androidb2clogin.data.repository.AuthRepository
import org.cloud.anonymous.androidb2clogin.data.repository.AuthRepositoryImpl
import javax.inject.Singleton

/**
 * Hilt module for repository bindings.
 * 
 * Following android-data-layer skill:
 * - Uses @Binds for clean interface-to-implementation binding
 * - Repository is @Singleton for consistent state across the app
 * 
 * This enables easy mocking of AuthRepository in tests.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    
    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository
}
