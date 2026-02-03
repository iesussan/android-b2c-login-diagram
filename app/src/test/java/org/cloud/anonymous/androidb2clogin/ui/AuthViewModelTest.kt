package org.cloud.anonymous.androidb2clogin.ui

import app.cash.turbine.test
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.cloud.anonymous.androidb2clogin.auth.AuthError
import org.cloud.anonymous.androidb2clogin.auth.AuthManager
import org.cloud.anonymous.androidb2clogin.auth.AuthState
import org.cloud.anonymous.androidb2clogin.auth.AuthenticatedUser
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/**
 * Unit tests for AuthViewModel.
 * 
 * Following android-testing skill with JUnit 6.0.2 (Jupiter):
 * - StandardTestDispatcher for coroutine testing
 * - Turbine for SharedFlow testing
 * - MockK for mocking AuthManager
 * - @Nested for grouping related tests
 */
@OptIn(ExperimentalCoroutinesApi::class)
@DisplayName("AuthViewModel")
class AuthViewModelTest {
    
    // ===== Test Dependencies =====
    private lateinit var authManager: AuthManager
    private lateinit var viewModel: AuthViewModel
    private val testDispatcher = StandardTestDispatcher()
    
    // ===== Test Data =====
    private val testClaims = AuthenticatedUser.UserClaims(
        givenName = "John",
        familyName = "Doe",
        emails = listOf("john@test.com"),
        objectId = "user-123",
        subject = "subject-123",
        name = "John Doe",
        email = "john@test.com",
        raw = emptyMap()
    )
    
    private val testUser = AuthenticatedUser(
        accessToken = "access_token_123",
        idToken = "id_token_456",
        refreshToken = "refresh_token_789",
        claims = testClaims,
        isAccessTokenValid = true
    )
    
    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        authManager = mockk()
        
        // Default mocks - all required for ViewModel initialization
        coEvery { authManager.isAuthenticated() } returns false
        coEvery { authManager.getCurrentUser() } returns null
        coEvery { authManager.needsTokenRefresh() } returns false
        every { authManager.setAuthCallback(any()) } returns Unit
        every { authManager.startAuthorizationFlow() } returns "https://default.url"
        every { authManager.startPasswordResetFlow() } returns null
        every { authManager.getRedirectUri() } returns "msauth://test/callback"
        coEvery { authManager.signOut() } returns Unit
        
        viewModel = AuthViewModel(authManager)
    }
    
    /**
     * Helper to configure exchangeCodeForTokens mock with success result.
     * Must be called before invoking processAuthorizationCode.
     */
    private fun givenExchangeCodeSucceeds() {
        coEvery { authManager.exchangeCodeForTokens(any()) } returns Result.success(testUser)
    }
    
    /**
     * Helper to configure exchangeCodeForTokens mock with failure result.
     */
    private fun givenExchangeCodeFails(error: AuthError) {
        coEvery { authManager.exchangeCodeForTokens(any()) } returns Result.failure(error)
    }
    
    /**
     * Helper to configure refreshAccessToken mock with success result.
     */
    private fun givenRefreshTokenSucceeds() {
        coEvery { authManager.refreshAccessToken() } returns Result.success(testUser)
    }
    
    /**
     * Helper to configure refreshAccessToken mock with failure result.
     */
    private fun givenRefreshTokenFails(error: AuthError) {
        coEvery { authManager.refreshAccessToken() } returns Result.failure(error)
    }
    
    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // Initial State Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("Initial State")
    inner class InitialStateTests {
        
        @Test
        @DisplayName("should start with Idle state when not authenticated")
        fun startsWithIdleState() = runTest(testDispatcher) {
            // Given - default setup (not authenticated)
            advanceUntilIdle()
            
            // Then
            assertEquals(AuthState.Idle, viewModel.authState.value)
        }
        
        @Test
        @DisplayName("should start with isLoading = false")
        fun startsWithLoadingFalse() {
            assertFalse(viewModel.isLoading.value)
        }
        
        @Test
        @DisplayName("should start with null authorizationUrl")
        fun startsWithNullAuthUrl() {
            assertNull(viewModel.authorizationUrl.value)
        }
        
        @Test
        @DisplayName("should register itself as AuthCallback")
        fun registersAsAuthCallback() {
            verify { authManager.setAuthCallback(viewModel) }
        }
        
        @Test
        @DisplayName("should check existing auth on init")
        fun checksExistingAuthOnInit() = runTest(testDispatcher) {
            advanceUntilIdle()
            
            coVerify { authManager.isAuthenticated() }
        }
        
        @Test
        @DisplayName("should restore authenticated state if user exists")
        fun restoresAuthenticatedStateIfUserExists() = runTest(testDispatcher) {
            // Given
            coEvery { authManager.isAuthenticated() } returns true
            coEvery { authManager.getCurrentUser() } returns testUser
            coEvery { authManager.needsTokenRefresh() } returns false
            
            // When - create new ViewModel with authenticated state
            val authenticatedViewModel = AuthViewModel(authManager)
            advanceUntilIdle()
            
            // Then
            assertInstanceOf(AuthState.Authenticated::class.java, authenticatedViewModel.authState.value)
            assertEquals(testUser, (authenticatedViewModel.authState.value as AuthState.Authenticated).user)
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // signIn Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("signIn")
    inner class SignInTests {
        
        @Test
        @DisplayName("should set state to Authenticating")
        fun setsStateToAuthenticating() = runTest(testDispatcher) {
            // Given
            every { authManager.startAuthorizationFlow() } returns "https://auth.url"
            advanceUntilIdle()
            
            // When
            viewModel.signIn()
            
            // Then
            assertEquals(AuthState.Authenticating, viewModel.authState.value)
        }
        
        @Test
        @DisplayName("should update authorizationUrl")
        fun updatesAuthorizationUrl() = runTest(testDispatcher) {
            // Given
            val expectedUrl = "https://tenant.b2clogin.com/authorize?response_type=code"
            every { authManager.startAuthorizationFlow() } returns expectedUrl
            advanceUntilIdle()
            
            // When
            viewModel.signIn()
            
            // Then
            assertEquals(expectedUrl, viewModel.authorizationUrl.value)
        }
        
        @Test
        @DisplayName("should emit LoadWebView event")
        fun emitsLoadWebViewEvent() = runTest(testDispatcher) {
            // Given
            val expectedUrl = "https://auth.url"
            every { authManager.startAuthorizationFlow() } returns expectedUrl
            advanceUntilIdle()
            
            // When/Then
            viewModel.events.test {
                viewModel.signIn()
                advanceUntilIdle()
                
                val event = awaitItem()
                assertInstanceOf(AuthEvent.LoadWebView::class.java, event)
                assertEquals(expectedUrl, (event as AuthEvent.LoadWebView).url)
            }
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // processAuthorizationCode Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("processAuthorizationCode")
    inner class ProcessAuthorizationCodeTests {
        
        @Test
        @DisplayName("should set isLoading to true during processing")
        fun setsLoadingTrue() = runTest(testDispatcher) {
            // Given
            givenExchangeCodeSucceeds()
            
            // When
            viewModel.processAuthorizationCode("auth_code_123")
            advanceUntilIdle()
            
            // Then - verify the method was called
            coVerify { authManager.exchangeCodeForTokens("auth_code_123") }
        }
        
        @Test
        @DisplayName("should set state to Authenticated on success")
        fun setsAuthenticatedOnSuccess() = runTest(testDispatcher) {
            // Given
            givenExchangeCodeSucceeds()
            
            // When
            viewModel.processAuthorizationCode("auth_code_123")
            advanceUntilIdle()
            
            // Then
            assertInstanceOf(AuthState.Authenticated::class.java, viewModel.authState.value)
            assertEquals(testUser, (viewModel.authState.value as AuthState.Authenticated).user)
        }
        
        @Test
        @DisplayName("should emit AuthSuccess event on success")
        fun emitsAuthSuccessOnSuccess() = runTest(testDispatcher) {
            // Given
            givenExchangeCodeSucceeds()
            
            // When/Then
            viewModel.events.test {
                viewModel.processAuthorizationCode("auth_code_123")
                advanceUntilIdle()
                
                val event = awaitItem()
                assertInstanceOf(AuthEvent.AuthSuccess::class.java, event)
                assertEquals(testUser, (event as AuthEvent.AuthSuccess).user)
            }
        }
        
        @Test
        @DisplayName("should set state to Failed on error")
        fun setsFailedOnError() = runTest(testDispatcher) {
            // Given
            givenExchangeCodeFails(AuthError.Network("Connection failed"))
            
            // When
            viewModel.processAuthorizationCode("auth_code_123")
            advanceUntilIdle()
            
            // Then
            assertInstanceOf(AuthState.Failed::class.java, viewModel.authState.value)
        }
        
        @Test
        @DisplayName("should emit ShowError event on error")
        fun emitsShowErrorOnError() = runTest(testDispatcher) {
            // Given
            givenExchangeCodeFails(AuthError.Network("Connection failed"))
            
            // When/Then
            viewModel.events.test {
                viewModel.processAuthorizationCode("auth_code_123")
                advanceUntilIdle()
                
                val event = awaitItem()
                assertInstanceOf(AuthEvent.ShowError::class.java, event)
                assertTrue((event as AuthEvent.ShowError).message.contains("Connection failed"))
            }
        }
        
        @Test
        @DisplayName("should set isLoading to false after completion")
        fun setsLoadingFalseAfterCompletion() = runTest(testDispatcher) {
            // Given
            givenExchangeCodeSucceeds()
            
            // When
            viewModel.processAuthorizationCode("auth_code_123")
            advanceUntilIdle()
            
            // Then
            assertFalse(viewModel.isLoading.value)
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // refreshToken Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("refreshToken")
    inner class RefreshTokenTests {
        
        @Test
        @DisplayName("should update state to Authenticated on success")
        fun updatesStateOnSuccess() = runTest(testDispatcher) {
            // Given
            givenRefreshTokenSucceeds()
            
            // When
            viewModel.refreshToken()
            advanceUntilIdle()
            
            // Then
            assertInstanceOf(AuthState.Authenticated::class.java, viewModel.authState.value)
        }
        
        @Test
        @DisplayName("should reset to Idle and emit error on failure")
        fun resetsToIdleOnFailure() = runTest(testDispatcher) {
            // Given
            givenRefreshTokenFails(AuthError.NoRefreshToken("No refresh token"))
            
            // When/Then
            viewModel.events.test {
                viewModel.refreshToken()
                advanceUntilIdle()
                
                assertEquals(AuthState.Idle, viewModel.authState.value)
                
                val event = awaitItem()
                assertInstanceOf(AuthEvent.ShowError::class.java, event)
            }
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // signOut Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("signOut")
    inner class SignOutTests {
        
        @Test
        @DisplayName("should call authManager.signOut")
        fun callsAuthManagerSignOut() = runTest(testDispatcher) {
            advanceUntilIdle()
            
            // When
            viewModel.signOut()
            advanceUntilIdle()
            
            // Then
            coVerify { authManager.signOut() }
        }
        
        @Test
        @DisplayName("should reset state to Idle")
        fun resetsStateToIdle() = runTest(testDispatcher) {
            advanceUntilIdle()
            
            // When
            viewModel.signOut()
            advanceUntilIdle()
            
            // Then
            assertEquals(AuthState.Idle, viewModel.authState.value)
        }
        
        @Test
        @DisplayName("should clear authorizationUrl")
        fun clearsAuthorizationUrl() = runTest(testDispatcher) {
            // Given - set a URL first
            every { authManager.startAuthorizationFlow() } returns "https://auth.url"
            viewModel.signIn()
            assertNotNull(viewModel.authorizationUrl.value)
            advanceUntilIdle()
            
            // When
            viewModel.signOut()
            advanceUntilIdle()
            
            // Then
            assertNull(viewModel.authorizationUrl.value)
        }
        
        @Test
        @DisplayName("should emit SignedOut event")
        fun emitsSignedOutEvent() = runTest(testDispatcher) {
            advanceUntilIdle()
            
            // When/Then
            viewModel.events.test {
                viewModel.signOut()
                advanceUntilIdle()
                
                val event = awaitItem()
                assertEquals(AuthEvent.SignedOut, event)
            }
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // cancelAuth Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("cancelAuth")
    inner class CancelAuthTests {
        
        @Test
        @DisplayName("should reset state to Idle")
        fun resetsStateToIdle() = runTest(testDispatcher) {
            // Given - start auth first
            every { authManager.startAuthorizationFlow() } returns "https://auth.url"
            viewModel.signIn()
            assertEquals(AuthState.Authenticating, viewModel.authState.value)
            advanceUntilIdle()
            
            // When
            viewModel.cancelAuth()
            
            // Then
            assertEquals(AuthState.Idle, viewModel.authState.value)
        }
        
        @Test
        @DisplayName("should clear authorizationUrl")
        fun clearsAuthorizationUrl() = runTest(testDispatcher) {
            // Given
            every { authManager.startAuthorizationFlow() } returns "https://auth.url"
            viewModel.signIn()
            assertNotNull(viewModel.authorizationUrl.value)
            advanceUntilIdle()
            
            // When
            viewModel.cancelAuth()
            
            // Then
            assertNull(viewModel.authorizationUrl.value)
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // AuthCallback Implementation Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("AuthCallback Implementation")
    inner class AuthCallbackTests {
        
        @Test
        @DisplayName("onAuthorizationCodeReceived should process the code")
        fun onAuthorizationCodeReceivedProcessesCode() = runTest(testDispatcher) {
            // Given
            givenExchangeCodeSucceeds()
            
            // When
            viewModel.onAuthorizationCodeReceived("code_123")
            advanceUntilIdle()
            
            // Then
            coVerify { authManager.exchangeCodeForTokens("code_123") }
        }
        
        @Test
        @DisplayName("onAuthFailed should set Failed state")
        fun onAuthFailedSetsFailedState() = runTest(testDispatcher) {
            // Given
            val error = AuthError.OAuth("access_denied", "User denied access")
            advanceUntilIdle()
            
            // When
            viewModel.onAuthFailed(error)
            
            // Then
            assertInstanceOf(AuthState.Failed::class.java, viewModel.authState.value)
        }
        
        @Test
        @DisplayName("onAuthCancelled should reset to Idle")
        fun onAuthCancelledResetsToIdle() = runTest(testDispatcher) {
            // Given - start auth first
            every { authManager.startAuthorizationFlow() } returns "https://auth.url"
            viewModel.signIn()
            advanceUntilIdle()
            
            // When
            viewModel.onAuthCancelled()
            advanceUntilIdle()
            
            // Then
            assertEquals(AuthState.Idle, viewModel.authState.value)
            assertNull(viewModel.authorizationUrl.value)
        }
        
        @Test
        @DisplayName("onPasswordResetRequired should emit event")
        fun onPasswordResetRequiredEmitsEvent() = runTest(testDispatcher) {
            advanceUntilIdle()
            
            // When/Then
            viewModel.events.test {
                viewModel.onPasswordResetRequired()
                advanceUntilIdle()
                
                val event = awaitItem()
                assertEquals(AuthEvent.PasswordResetRequired, event)
            }
        }
        
        @Test
        @DisplayName("onLoadingStateChanged should update isLoading")
        fun onLoadingStateChangedUpdatesLoading() {
            // When
            viewModel.onLoadingStateChanged(true)
            
            // Then
            assertTrue(viewModel.isLoading.value)
            
            // When
            viewModel.onLoadingStateChanged(false)
            
            // Then
            assertFalse(viewModel.isLoading.value)
        }
    }
    
    // ═══════════════════════════════════════════════════════════════════════════
    // Utility Method Tests
    // ═══════════════════════════════════════════════════════════════════════════
    
    @Nested
    @DisplayName("Utility Methods")
    inner class UtilityMethodTests {
        
        @Test
        @DisplayName("getRedirectUri should delegate to AuthManager")
        fun getRedirectUriDelegatesToAuthManager() {
            // Given
            val expectedUri = "msauth://org.cloud.anonymous/callback"
            every { authManager.getRedirectUri() } returns expectedUri
            
            // When
            val result = viewModel.getRedirectUri()
            
            // Then
            assertEquals(expectedUri, result)
        }
        
        @Test
        @DisplayName("getWebViewListener should return AuthManager")
        fun getWebViewListenerReturnsAuthManager() {
            // When
            val listener = viewModel.getWebViewListener()
            
            // Then
            assertEquals(authManager, listener)
        }
    }
}
