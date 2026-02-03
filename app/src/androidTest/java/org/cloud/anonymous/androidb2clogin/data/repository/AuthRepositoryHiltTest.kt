package org.cloud.anonymous.androidb2clogin.data.repository

import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.mockk.coEvery
import io.mockk.coVerify
import kotlinx.coroutines.test.runTest
import org.cloud.anonymous.androidb2clogin.network.TokenResponse
import org.cloud.anonymous.androidb2clogin.network.TokenService
import org.cloud.anonymous.androidb2clogin.storage.TokenStorage
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

/**
 * Hilt integration test for AuthRepository.
 * 
 * Following android-testing skill:
 * - @HiltAndroidTest enables Hilt DI in tests
 * - @HiltAndroidRule manages Hilt component lifecycle
 * - Uses injected dependencies (mocked via TestAppModule)
 * 
 * This tests the integration between Repository, Service, and Storage
 * using Hilt's dependency injection graph with mock replacements.
 */
@HiltAndroidTest
class AuthRepositoryHiltTest {
    
    @get:Rule
    val hiltRule = HiltAndroidRule(this)
    
    @Inject
    lateinit var repository: AuthRepository
    
    @Inject
    lateinit var tokenService: TokenService
    
    @Inject
    lateinit var tokenStorage: TokenStorage
    
    // Test JWT with valid structure
    private val testIdToken = "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9." +
        "eyJnaXZlbl9uYW1lIjoiSm9obiIsImZhbWlseV9uYW1lIjoiRG9lIiwiZW1haWxzIjpbImpvaG5AdGVzdC5jb20iXSwib2lkIjoidXNlci0xMjMiLCJzdWIiOiJzdWJqZWN0LTEyMyJ9." +
        "signature"
    
    private val testTokenResponse = TokenResponse(
        accessToken = "access_token_hilt_test",
        refreshToken = "refresh_token_hilt_test",
        idToken = testIdToken,
        expiresIn = 3600,
        tokenType = "Bearer",
        scope = "openid profile"
    )
    
    @Before
    fun setUp() {
        hiltRule.inject()
    }
    
    @Test
    fun repositoryIsInjected() {
        assertNotNull(repository)
    }
    
    @Test
    fun exchangeCodeForTokens_Success() = runTest {
        // Given
        coEvery {
            tokenService.exchangeCode(any(), any(), any(), any(), any())
        } returns testTokenResponse
        
        // When
        val result = repository.exchangeCodeForTokens(
            tokenEndpoint = "https://test.endpoint/token",
            code = "test_code",
            redirectUri = "msauth://test/callback",
            clientId = "test-client-id",
            codeVerifier = "test_verifier_12345678901234567890123456789012345678901234"
        )
        
        // Then
        assertTrue(result.isSuccess)
        coVerify { tokenStorage.saveTokens(testTokenResponse) }
    }
    
    @Test
    fun signOut_ClearsStorage() = runTest {
        // When
        repository.signOut()
        
        // Then
        coVerify { tokenStorage.clearAll() }
    }
}
