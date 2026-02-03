package org.cloud.anonymous.androidb2clogin.data.repository

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.cloud.anonymous.androidb2clogin.auth.AuthError
import org.cloud.anonymous.androidb2clogin.network.TokenResponse
import org.cloud.anonymous.androidb2clogin.network.TokenService
import org.cloud.anonymous.androidb2clogin.storage.TokenStorage
import org.junit.jupiter.api.Assertions.assertEquals
import retrofit2.Response
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/**
 * Unit tests for AuthRepositoryImpl.
 * 
 * Following android-testing skill with JUnit 6.0.2 (Jupiter):
 * - @Nested for grouping related tests
 * - @DisplayName for readable test names
 * - MockK for mocking dependencies
 * - StandardTestDispatcher for coroutine testing
 * - CancellationException rethrow verification
 */
@OptIn(ExperimentalCoroutinesApi::class)
@DisplayName("AuthRepositoryImpl")
class AuthRepositoryImplTest {
    
    // ===== Test Dependencies =====
    private lateinit var tokenService: TokenService
    private lateinit var tokenStorage: TokenStorage
    private val testDispatcher = StandardTestDispatcher()
    private val testJson = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private lateinit var repository: AuthRepositoryImpl
    
    // ===== Test Data =====
    private val testTokenEndpoint = "https://tenant.b2clogin.com/tenant.onmicrosoft.com/B2C_1_susi/oauth2/v2.0/token"
    private val testCode = "authorization_code_123"
    private val testRedirectUri = "msauth://org.cloud.anonymous.androidb2clogin/callback"
    private val testClientId = "test-client-id"
    private val testCodeVerifier = "test_code_verifier_12345678901234567890123456789012345678901234"
    private val testScopes = "openid profile offline_access"
    
    // Valid JWT for testing (header.payload.signature structure)
    // Payload: {"given_name":"John","family_name":"Doe","emails":["john@test.com"],"oid":"user-123","sub":"subject-123"}
    private val testIdToken = "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9." +
        "eyJnaXZlbl9uYW1lIjoiSm9obiIsImZhbWlseV9uYW1lIjoiRG9lIiwiZW1haWxzIjpbImpvaG5AdGVzdC5jb20iXSwib2lkIjoidXNlci0xMjMiLCJzdWIiOiJzdWJqZWN0LTEyMyJ9." +
        "signature"
    
    private val testTokenResponse = TokenResponse(
        accessToken = "access_token_123",
        refreshToken = "refresh_token_456",
        idToken = testIdToken,
        expiresIn = 3600,
        tokenType = "Bearer",
        scope = testScopes
    )
    
    @BeforeEach
    fun setUp() {
        tokenService = mockk()
        tokenStorage = mockk(relaxed = true)
        repository = AuthRepositoryImpl(
            tokenService = tokenService,
            tokenStorage = tokenStorage,
            json = testJson,
            ioDispatcher = testDispatcher
        )
    }
    
    // Helper to create successful Response
    private fun <T> successResponse(body: T): Response<T> = Response.success(body)
    
    // Helper to create error Response
    private fun <T> errorResponse(code: Int, errorJson: String): Response<T> = 
        Response.error(code, errorJson.toResponseBody("application/json".toMediaType()))
    
    // ═══════════════════════════════════════════════════════════════════════════
    // exchangeCodeForTokens Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("exchangeCodeForTokens")
    inner class ExchangeCodeForTokensTests {
        
        @Test
        @DisplayName("should return AuthenticatedUser on successful token exchange")
        fun successfulExchange() = runTest(testDispatcher) {
            // Given
            coEvery {
                tokenService.exchangeCode(
                    url = testTokenEndpoint,
                    grantType = any(),
                    code = testCode,
                    redirectUri = testRedirectUri,
                    clientId = testClientId,
                    codeVerifier = testCodeVerifier
                )
            } returns successResponse(testTokenResponse)
            
            // When
            val result = repository.exchangeCodeForTokens(
                tokenEndpoint = testTokenEndpoint,
                code = testCode,
                redirectUri = testRedirectUri,
                clientId = testClientId,
                codeVerifier = testCodeVerifier
            )
            
            // Then
            assertTrue(result.isSuccess)
            val user = result.getOrNull()
            assertNotNull(user)
            assertEquals("access_token_123", user?.accessToken)
            assertEquals(testIdToken, user?.idToken)
        }
        
        @Test
        @DisplayName("should save tokens to storage after successful exchange")
        fun savesTokensToStorage() = runTest(testDispatcher) {
            // Given
            coEvery {
                tokenService.exchangeCode(any(), any(), any(), any(), any(), any())
            } returns successResponse(testTokenResponse)
            
            // When
            repository.exchangeCodeForTokens(
                tokenEndpoint = testTokenEndpoint,
                code = testCode,
                redirectUri = testRedirectUri,
                clientId = testClientId,
                codeVerifier = testCodeVerifier
            )
            
            // Then
            coVerify { tokenStorage.saveTokens(testTokenResponse) }
        }
        
        @Test
        @DisplayName("should update currentUserFlow after successful exchange")
        fun updatesCurrentUserFlow() = runTest(testDispatcher) {
            // Given
            coEvery {
                tokenService.exchangeCode(any(), any(), any(), any(), any(), any())
            } returns successResponse(testTokenResponse)
            
            // Initially null
            assertNull(repository.currentUserFlow.value)
            
            // When
            repository.exchangeCodeForTokens(
                tokenEndpoint = testTokenEndpoint,
                code = testCode,
                redirectUri = testRedirectUri,
                clientId = testClientId,
                codeVerifier = testCodeVerifier
            )
            
            // Then - user should be updated
            assertNotNull(repository.currentUserFlow.value)
            assertEquals("access_token_123", repository.currentUserFlow.value?.accessToken)
        }
        
        @Test
        @DisplayName("should return Network error on exception")
        fun returnsNetworkErrorOnException() = runTest(testDispatcher) {
            // Given
            coEvery {
                tokenService.exchangeCode(any(), any(), any(), any(), any(), any())
            } throws RuntimeException("Network failure")
            
            // When
            val result = repository.exchangeCodeForTokens(
                tokenEndpoint = testTokenEndpoint,
                code = testCode,
                redirectUri = testRedirectUri,
                clientId = testClientId,
                codeVerifier = testCodeVerifier
            )
            
            // Then
            assertTrue(result.isFailure)
            val error = result.exceptionOrNull()
            assertInstanceOf(AuthError.Network::class.java, error)
            assertEquals("Network failure", (error as AuthError.Network).message)
        }
        
        @Test
        @DisplayName("should rethrow CancellationException for structured concurrency")
        fun rethrowsCancellationException() = runTest(testDispatcher) {
            // Given
            coEvery {
                tokenService.exchangeCode(any(), any(), any(), any(), any(), any())
            } throws CancellationException("Job cancelled")
            
            // When/Then - should propagate CancellationException
            assertThrows<CancellationException> {
                repository.exchangeCodeForTokens(
                    tokenEndpoint = testTokenEndpoint,
                    code = testCode,
                    redirectUri = testRedirectUri,
                    clientId = testClientId,
                    codeVerifier = testCodeVerifier
                )
            }
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // refreshAccessToken Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("refreshAccessToken")
    inner class RefreshAccessTokenTests {
        
        @Test
        @DisplayName("should return AuthenticatedUser on successful refresh")
        fun successfulRefresh() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.getRefreshToken() } returns "refresh_token_456"
            coEvery {
                tokenService.refreshToken(
                    url = testTokenEndpoint,
                    refreshToken = "refresh_token_456",
                    clientId = testClientId,
                    scope = testScopes
                )
            } returns successResponse(testTokenResponse)
            
            // When
            val result = repository.refreshAccessToken(
                tokenEndpoint = testTokenEndpoint,
                clientId = testClientId,
                scopes = testScopes
            )
            
            // Then
            assertTrue(result.isSuccess)
            val user = result.getOrNull()
            assertNotNull(user)
            assertEquals("access_token_123", user?.accessToken)
        }
        
        @Test
        @DisplayName("should return NoRefreshToken error when refresh token is missing")
        fun returnsErrorWhenNoRefreshToken() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.getRefreshToken() } returns null
            
            // When
            val result = repository.refreshAccessToken(
                tokenEndpoint = testTokenEndpoint,
                clientId = testClientId,
                scopes = testScopes
            )
            
            // Then
            assertTrue(result.isFailure)
            val error = result.exceptionOrNull()
            assertInstanceOf(AuthError.NoRefreshToken::class.java, error)
        }
        
        @Test
        @DisplayName("should save new tokens after successful refresh")
        fun savesNewTokensAfterRefresh() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.getRefreshToken() } returns "old_refresh_token"
            coEvery {
                tokenService.refreshToken(any(), any(), any(), any())
            } returns successResponse(testTokenResponse)
            
            // When
            repository.refreshAccessToken(
                tokenEndpoint = testTokenEndpoint,
                clientId = testClientId,
                scopes = testScopes
            )
            
            // Then
            coVerify { tokenStorage.saveTokens(testTokenResponse) }
        }
        
        @Test
        @DisplayName("should rethrow CancellationException for structured concurrency")
        fun rethrowsCancellationException() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.getRefreshToken() } returns "refresh_token"
            coEvery {
                tokenService.refreshToken(any(), any(), any(), any())
            } throws CancellationException("Job cancelled")
            
            // When/Then
            assertThrows<CancellationException> {
                repository.refreshAccessToken(
                    tokenEndpoint = testTokenEndpoint,
                    clientId = testClientId,
                    scopes = testScopes
                )
            }
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // getCurrentUser Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("getCurrentUser")
    inner class GetCurrentUserTests {
        
        @Test
        @DisplayName("should return null when no ID token stored")
        fun returnsNullWhenNoIdToken() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.getIdToken() } returns null
            
            // When
            val user = repository.getCurrentUser()
            
            // Then
            assertNull(user)
        }
        
        @Test
        @DisplayName("should return AuthenticatedUser when tokens exist")
        fun returnsUserWhenTokensExist() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.getIdToken() } returns testIdToken
            coEvery { tokenStorage.getAccessToken() } returns "access_token_123"
            
            // When
            val user = repository.getCurrentUser()
            
            // Then
            assertNotNull(user)
            assertEquals("access_token_123", user?.accessToken)
            assertEquals(testIdToken, user?.idToken)
        }
        
        @Test
        @DisplayName("should return user with empty access token when only ID token exists")
        fun returnsUserWithEmptyAccessTokenWhenOnlyIdToken() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.getIdToken() } returns testIdToken
            coEvery { tokenStorage.getAccessToken() } returns null
            
            // When
            val user = repository.getCurrentUser()
            
            // Then
            assertNotNull(user)
            assertEquals("", user?.accessToken)
            assertFalse(user?.isAccessTokenValid ?: true)
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // isAuthenticated Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("isAuthenticated")
    inner class IsAuthenticatedTests {
        
        @Test
        @DisplayName("should return true when tokens exist")
        fun returnsTrueWhenTokensExist() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.hasTokens() } returns true
            
            // When
            val result = repository.isAuthenticated()
            
            // Then
            assertTrue(result)
        }
        
        @Test
        @DisplayName("should return false when no tokens exist")
        fun returnsFalseWhenNoTokens() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.hasTokens() } returns false
            
            // When
            val result = repository.isAuthenticated()
            
            // Then
            assertFalse(result)
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // needsTokenRefresh Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("needsTokenRefresh")
    inner class NeedsTokenRefreshTests {
        
        @Test
        @DisplayName("should return true when access token expired and refresh token exists")
        fun returnsTrueWhenExpiredAndHasRefreshToken() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.isAccessTokenExpired() } returns true
            coEvery { tokenStorage.getRefreshToken() } returns "refresh_token"
            
            // When
            val result = repository.needsTokenRefresh()
            
            // Then
            assertTrue(result)
        }
        
        @Test
        @DisplayName("should return false when access token not expired")
        fun returnsFalseWhenNotExpired() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.isAccessTokenExpired() } returns false
            coEvery { tokenStorage.getRefreshToken() } returns "refresh_token"
            
            // When
            val result = repository.needsTokenRefresh()
            
            // Then
            assertFalse(result)
        }
        
        @Test
        @DisplayName("should return false when no refresh token available")
        fun returnsFalseWhenNoRefreshToken() = runTest(testDispatcher) {
            // Given
            coEvery { tokenStorage.isAccessTokenExpired() } returns true
            coEvery { tokenStorage.getRefreshToken() } returns null
            
            // When
            val result = repository.needsTokenRefresh()
            
            // Then
            assertFalse(result)
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // signOut Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("signOut")
    inner class SignOutTests {
        
        @Test
        @DisplayName("should clear all tokens from storage")
        fun clearsAllTokens() = runTest(testDispatcher) {
            // When
            repository.signOut()
            
            // Then
            coVerify { tokenStorage.clearAll() }
        }
        
        @Test
        @DisplayName("should set currentUserFlow to null")
        fun setsCurrentUserFlowToNull() = runTest(testDispatcher) {
            // Given - simulate authenticated user first
            coEvery {
                tokenService.exchangeCode(any(), any(), any(), any(), any(), any())
            } returns successResponse(testTokenResponse)
            repository.exchangeCodeForTokens(
                tokenEndpoint = testTokenEndpoint,
                code = testCode,
                redirectUri = testRedirectUri,
                clientId = testClientId,
                codeVerifier = testCodeVerifier
            )
            assertNotNull(repository.currentUserFlow.value)
            
            // When
            repository.signOut()
            
            // Then
            assertNull(repository.currentUserFlow.value)
        }
    }
}
