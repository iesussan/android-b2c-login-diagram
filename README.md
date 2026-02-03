# Android B2C Login - Arquitectura v1.0.0

Este documento describe el flujo completo de autenticación implementado para Android, utilizando el patrón de **Inversión de Control** donde la aplicación crea y gestiona el `WebView` en lugar de delegarlo a MSAL, replicando la arquitectura de iOS.

> **Nota**: Esta implementación Android es equivalente a la versión iOS v3.1.0 que usa WKWebView + KVO.
>
> **v1.1**: Soporte para respuestas B2C sin `access_token` (identity-only scopes) y manejo robusto de errores.

---

## Arquitectura General

```
┌─────────────────────────────────────────────────────────────────────────┐
│                          B2CApplication (@HiltAndroidApp)                │
├─────────────────────────────────────────────────────────────────────────┤
│                                                                          │
│  ┌──────────────┐    ┌──────────────┐    ┌─────────────────────────┐   │
│  │ MainActivity │───▶│ LoginFragment│───▶│   WebViewFragment       │   │
│  │(@AndroidEntry)│    │(@AndroidEntry)│    │  (@AndroidEntryPoint)   │   │
│  └──────────────┘    └──────────────┘    └─────────────────────────┘   │
│         │                   │                       │                   │
│         └───────────────────┴───────────────────────┘                   │
│                             │                                            │
│                    ┌────────▼────────┐                                  │
│                    │   AuthViewModel  │  ← StateFlow + SharedFlow       │
│                    │  (@HiltViewModel)│                                  │
│                    └────────┬────────┘                                  │
│                             │                                            │
│              ┌──────────────┼──────────────┐                            │
│              ▼              ▼              ▼                            │
│     ┌────────────┐  ┌──────────────┐  ┌─────────────┐                  │
│     │ AuthManager│  │B2CWebViewClient│  │HomeFragment │                  │
│     │(Orchestrator)│  │ (pushState)   │  │(Post-Auth)  │                  │
│     └──────┬─────┘  └──────────────┘  └─────────────┘                  │
│            │                                                             │
│     ┌──────▼──────┐                                                     │
│     │AuthRepository│  ← Single Source of Truth                          │
│     │   (SSOT)    │                                                     │
│     └──────┬──────┘                                                     │
│            │                                                             │
│     ┌──────┴──────────────┐                                             │
│     ▼                     ▼                                             │
│ ┌──────────────┐   ┌─────────────────┐                                  │
│ │ TokenService │   │DataStoreStorage │                                  │
│ │  (Retrofit)  │   │ + CryptoManager │                                  │
│ └──────────────┘   └─────────────────┘                                  │
│                                                                          │
└─────────────────────────────────────────────────────────────────────────┘
```

---

## Diagrama de Secuencia Principal

```mermaid
sequenceDiagram
    autonumber
    participant App as B2CApplication
    participant Login as LoginFragment
    participant VM as AuthViewModel
    participant Auth as AuthManager
    participant WebFrag as WebViewFragment
    participant WebView as B2CWebViewClient
    participant Repo as AuthRepository
    participant Network as TokenService
    participant Storage as DataStoreStorage
    participant B2C as Azure B2C

    %% ══════════════════════════════════════════════════════════════
    %% FASE 1: INICIALIZACIÓN (Hilt DI)
    %% ══════════════════════════════════════════════════════════════
    Note over App,Storage: FASE 1: Inicialización (Hilt DI)
    App->>App: @HiltAndroidApp
    App->>Auth: Inject AuthManager
    App->>Repo: Inject AuthRepository
    App->>Storage: Inject DataStoreStorage + CryptoManager

    %% ══════════════════════════════════════════════════════════════
    %% FASE 2: CHECK SESIÓN EXISTENTE
    %% ══════════════════════════════════════════════════════════════
    Note over Login,Storage: FASE 2: Verificar Sesión Existente
    Login->>VM: onCreate (activityViewModels)
    VM->>VM: init { checkExistingAuth() }
    VM->>Auth: isAuthenticated()
    Auth->>Repo: isAuthenticated()
    Repo->>Storage: hasTokens()
    Storage-->>Repo: false
    Repo-->>Auth: false
    Auth-->>VM: false
    VM->>VM: _authState = Idle

    %% ══════════════════════════════════════════════════════════════
    %% FASE 3: USUARIO PRESIONA SIGN IN
    %% ══════════════════════════════════════════════════════════════
    Note over Login,Auth: FASE 3: Usuario Presiona "Sign In"
    Login->>VM: signIn()
    VM->>VM: _authState = Authenticating
    VM->>Auth: startAuthorizationFlow()
    Auth->>Auth: PkceManager.generateCodeVerifier()
    Auth->>Auth: PkceManager.generateCodeChallenge(S256)
    Auth->>Auth: PkceManager.generateState()
    Auth->>Auth: Build authorize URL
    Auth-->>VM: authorizationUrl
    VM->>VM: _events.emit(LoadWebView)
    VM-->>Login: AuthEvent.LoadWebView(url)

    %% ══════════════════════════════════════════════════════════════
    %% FASE 4: CREAR WEBVIEW (Inversión de Control)
    %% ══════════════════════════════════════════════════════════════
    Note over Login,WebView: FASE 4: Crear WebView (Inversión de Control)
    Login->>WebFrag: navigate(R.id.webViewFragment, authUrl)
    WebFrag->>WebFrag: B2CWebViewFactory.create()
    WebFrag->>WebView: WebView(context)
    WebFrag->>WebView: setWebViewClient(B2CWebViewClient)
    Note right of WebView: JavaScript enabled<br/>DOM Storage enabled<br/>Mixed Content allowed
    WebFrag->>WebView: loadUrl(authUrl)

    %% ══════════════════════════════════════════════════════════════
    %% FASE 5: NAVEGACIÓN B2C
    %% ══════════════════════════════════════════════════════════════
    Note over WebView,B2C: FASE 5: Navegación B2C
    WebView->>B2C: GET /authorize
    B2C-->>WebView: Login Page HTML
    WebView->>WebView: onPageStarted() → loading=true
    
    Note over WebView: Usuario ingresa credenciales
    WebView->>B2C: POST /login

    alt Error B2C Detectado (pushState)
        B2C-->>WebView: pushState → ?b2c_error_code=...
        WebView->>WebView: doUpdateVisitedHistory()
        Note right of WebView: CRÍTICO: Detecta pushState<br/>equivalente a KVO iOS
        WebView->>Auth: onB2CError(B2CCustomError)
        Auth->>VM: onAuthFailed(error)
        VM->>VM: _authState = Failed(error)
    else Éxito
        B2C-->>WebView: redirect → msauth://...?code=XXX
        WebView->>WebView: shouldOverrideUrlLoading()
        WebView->>Auth: onAuthorizationCodeReceived(code, state)
    end

    %% ══════════════════════════════════════════════════════════════
    %% FASE 6: INTERCAMBIO DE TOKENS
    %% ══════════════════════════════════════════════════════════════
    Note over VM,Storage: FASE 6: Intercambio de Tokens (OAuth 2.0 + PKCE)
    Auth->>VM: onAuthorizationCodeReceived(code)
    VM->>Auth: exchangeCodeForTokens(code)
    Auth->>Repo: exchangeCodeForTokens(code, verifier)
    Repo->>Network: POST /token (code + code_verifier)
    Network->>B2C: HTTP POST
    alt Sin API Scopes (identity-only)
        B2C-->>Network: TokenResponse (id_token, refresh_token)
        Note right of Network: Sin access_token<br/>usa id_token como fallback
    else Con API Scopes
        B2C-->>Network: TokenResponse (access_token, id_token, refresh_token)
    end
    Network-->>Repo: Response<ResponseBody>
    Repo->>Repo: parseTokenResponse() / parseB2CError()
    Repo->>Storage: saveTokens(encrypted)
    Storage->>Storage: CryptoManager.encrypt(AES-256-GCM)
    Repo->>Repo: JwtDecoder.extractClaims(idToken)
    Repo->>Repo: _currentUser.value = user
    Repo-->>Auth: Result.success(AuthenticatedUser)
    Auth-->>VM: Result.success(user)
    VM->>VM: _authState = Authenticated(user)
    VM->>VM: _events.emit(AuthSuccess)

    %% ══════════════════════════════════════════════════════════════
    %% FASE 7: NAVEGACIÓN POST-AUTH
    %% ══════════════════════════════════════════════════════════════
    Note over WebFrag,Login: FASE 7: Navegación Post-Auth
    WebFrag->>WebFrag: handleEvent(AuthSuccess)
    WebFrag->>Login: findNavController().navigate(HomeFragment)
    Login->>Login: popBackStack()
```

---

## Estructura de Paquetes

```
org.cloud.anonymous.androidb2clogin/
├── B2CApplication.kt              ← @HiltAndroidApp, DI root
├── MainActivity.kt                ← NavHost container
├── auth/
│   ├── AuthCallback.kt            ← Interface callback → ViewModel
│   ├── AuthError.kt               ← Sealed class errores tipados
│   ├── AuthManager.kt             ← Orquestador PKCE + flujos
│   ├── AuthState.kt               ← Sealed class estados UI
│   ├── AuthenticatedUser.kt       ← Data class usuario
│   ├── PkceManager.kt             ← RFC 7636 (code_verifier, S256)
│   └── config/
│       └── B2CConfiguration.kt    ← Endpoints Azure B2C
├── data/
│   └── repository/
│       ├── AuthRepository.kt      ← Interface SSOT
│       └── AuthRepositoryImpl.kt  ← Implementación con Dispatchers
├── di/
│   ├── AppModule.kt               ← Provides B2CConfiguration, AuthManager
│   ├── DispatcherModule.kt        ← @IoDispatcher, @DefaultDispatcher
│   ├── NetworkModule.kt           ← Provides OkHttp, Retrofit, TokenService
│   ├── RepositoryModule.kt        ← @Binds AuthRepository
│   └── StorageModule.kt           ← @Binds TokenStorage
├── error/
│   └── B2CCustomError.kt          ← Modelo error B2C con URL decoding
├── network/
│   ├── TokenErrorResponse.kt     ← @Serializable error response de B2C
│   ├── TokenResponse.kt           ← @Serializable (kotlinx.serialization)
│   └── TokenService.kt            ← Retrofit interface /token
├── storage/
│   ├── CryptoManager.kt           ← Android Keystore AES-256-GCM
│   ├── DataStoreTokenStorage.kt   ← DataStore + encryption
│   └── TokenStorage.kt            ← Interface
├── ui/
│   ├── AuthViewModel.kt           ← @HiltViewModel, StateFlow
│   ├── HomeFragment.kt            ← Pantalla post-auth
│   ├── LoginFragment.kt           ← Pantalla inicial
│   └── WebViewFragment.kt         ← Contiene WebView
├── util/
│   └── JwtDecoder.kt              ← Decodifica ID tokens
└── webview/
    ├── B2CWebViewClient.kt        ← pushState detection (doUpdateVisitedHistory)
    ├── B2CWebViewFactory.kt       ← Factory WebView configurado
    └── B2CWebViewListener.kt      ← Interface eventos → AuthManager
```

---

## Puntos Clave de la Arquitectura

### 1. Inversión de Control (WebView Custom)

La aplicación **crea** el WebView y configura el `WebViewClient`, en lugar de usar MSAL Android (que no soporta WebView custom).

```kotlin
// B2CWebViewFactory.kt
val webView = WebView(context).apply {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
}
val webViewClient = B2CWebViewClient(redirectUri, listener)
webView.webViewClient = webViewClient
```

### 2. Detección de pushState (Equivalente a KVO iOS)

El método `doUpdateVisitedHistory()` detecta cambios de URL por `pushState`/`replaceState` que B2C usa para errores:

```kotlin
// B2CWebViewClient.kt
override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
    super.doUpdateVisitedHistory(view, url, isReload)
    url?.let { checkForB2CErrors(it) }  // ← Detecta b2c_error_code
}
```

### 3. OAuth 2.0 + PKCE (RFC 7636)

Implementación completa de PKCE para clientes públicos (móviles):

| Componente | Descripción |
|------------|-------------|
| `code_verifier` | 64 caracteres aleatorios URL-safe |
| `code_challenge` | SHA-256 del verifier, Base64URL encoded |
| `state` | UUID para prevenir CSRF |

### 4. Manejo de Respuestas B2C (Token Exchange)

Azure B2C puede devolver diferentes formatos de respuesta dependiendo de los scopes solicitados:

| Scopes | Respuesta B2C | Campos Clave |
|--------|---------------|--------------|
| `openid profile offline_access` (identity-only) | Solo ID token | `id_token`, `id_token_expires_in`, `refresh_token` |
| `openid profile offline_access api://xxx/scope` | Access + ID tokens | `access_token`, `expires_in`, `id_token`, `refresh_token` |

**Implementación:**

```kotlin
// TokenResponse.kt - Campos opcionales para ambos casos
@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String? = null,  // Opcional
    @SerialName("id_token") val idToken: String,                   // Siempre presente
    @SerialName("expires_in") val expiresIn: Long? = null,
    @SerialName("id_token_expires_in") val idTokenExpiresIn: Long? = null,
    // ... otros campos
) {
    val effectiveAccessToken: String get() = accessToken ?: idToken
    val effectiveExpiresIn: Long get() = expiresIn ?: idTokenExpiresIn ?: 3600L
}
```

**Parseo Manual de Respuestas:**

Debido a que B2C puede retornar HTTP 200 con un JSON de error (en lugar de HTTP 4xx), usamos `Response<ResponseBody>` y parseamos manualmente:

```kotlin
// TokenService.kt
suspend fun exchangeCode(...): Response<ResponseBody>  // Raw body

// AuthRepositoryImpl.kt
val responseBody = response.body()?.string()
if (responseBody.contains("\"error\"")) {
    return Result.failure(parseB2CError(responseBody))
}
val tokenResponse = json.decodeFromString<TokenResponse>(responseBody)
```

### 5. Almacenamiento Seguro

Reemplazo de `EncryptedSharedPreferences` (deprecado) por:

| Tecnología | Uso |
|------------|-----|
| **DataStore Preferences** | Almacenamiento asíncrono (Flow-based) |
| **Android Keystore** | Claves AES-256-GCM hardware-backed |
| **CryptoManager** | Encrypt/decrypt tokens antes de guardar |

### 6. Dependency Injection (Hilt)

```kotlin
// AppModule.kt
@Provides @Singleton
fun provideAuthManager(
    config: B2CConfiguration,
    authRepository: AuthRepository
): AuthManager = AuthManager(config, authRepository)

// DispatcherModule.kt
@IoDispatcher @Provides
fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
```

---

## Estados de la Aplicación (`AuthState`)

```mermaid
stateDiagram-v2
    [*] --> Idle: App Launch
    Idle --> Authenticating: signIn()
    Authenticating --> Authenticated: Token Recibido
    Authenticating --> Failed: Error B2C
    Authenticated --> Idle: signOut()
    Failed --> Idle: cancelAuth()
    Failed --> Authenticating: Retry
```

---

## Comparación iOS vs Android

| Aspecto | iOS (v3.1) | Android (v1.0) |
|---------|------------|----------------|
| **WebView** | WKWebView | android.webkit.WebView |
| **Detección URL** | KVO `observe(\.url)` | `doUpdateVisitedHistory()` |
| **pushState** | ✅ KVO detecta | ✅ doUpdateVisitedHistory detecta |
| **Token Storage** | Keychain | DataStore + Keystore |
| **DI Framework** | (none, @Observable) | Hilt |
| **State Management** | @Observable + @State | StateFlow + SharedFlow |
| **Navigation** | NavigationStack | Navigation Component |
| **MSAL Usage** | Custom WebView injection | ❌ Bypass completo |

---

## Testing

### Dependencias de Test (JUnit 6.0.2)

```kotlin
// JUnit 6 (Jupiter)
testImplementation(platform(libs.junit.bom))
testImplementation(libs.junit.jupiter)
testRuntimeOnly(libs.junit.platform.launcher)

// Coroutines Test
testImplementation(libs.kotlinx.coroutines.test)

// MockK
testImplementation(libs.mockk)

// Turbine (Flow testing)
testImplementation(libs.turbine)

// Robolectric
testImplementation(libs.robolectric)

// Hilt Testing
testImplementation(libs.hilt.android.testing)
kspTest(libs.hilt.compiler)
```

### Tests Implementados

| Clase | Tests | Cobertura |
|-------|-------|-----------|
| `PkceManagerTest` | 17 | RFC 7636 compliance |
| `JwtDecoderTest` | 17 | JWT parsing |
| `AuthRepositoryImplTest` | 21 | SSOT operations |
| `AuthViewModelTest` | 30 | StateFlow/SharedFlow |

---

## Configuración Build

### gradle.properties

```properties
org.gradle.parallel=true
org.gradle.caching=true
org.gradle.configuration-cache=true
org.gradle.jvmargs=-Xmx4g -XX:+UseParallelGC
android.nonTransitiveRClass=true
```

### Versiones Clave

| Dependencia | Versión |
|-------------|---------|
| AGP | 9.0.0 |
| Kotlin | Built-in (AGP 9.0) |
| Hilt | 2.59 |
| KSP | 2.3.5 |
| JUnit | 6.0.2 |
| Retrofit | 3.0.0 |
| OkHttp | 5.3.0 |
| kotlinx.serialization | 1.8.0 |
| DataStore | 1.1.4 |

---

*Última actualización: 3 Febrero 2026 (v1.1)*
