package org.cloud.anonymous.androidb2clogin.webview

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.cloud.anonymous.androidb2clogin.error.B2CCustomError

/**
 * WebViewClient personalizado para Azure AD B2C.
 * 
 * Características clave:
 * 1. Detecta cambios de URL vía pushState/replaceState usando doUpdateVisitedHistory()
 *    (equivalente nativo al KVO de iOS en webView.observe(\.url))
 * 2. Intercepta el redirect_uri para extraer el código de autorización
 * 3. Detecta errores B2C en query params (b2c_error_code, error_description)
 * 4. Maneja errores de red y SSL
 */
class B2CWebViewClient(
    private val redirectUri: String,
    private val listener: B2CWebViewListener
) : WebViewClient() {
    
    companion object {
        private const val PARAM_CODE = "code"
        private const val PARAM_STATE = "state"
        private const val PARAM_ERROR = "error"
        private const val PARAM_ERROR_DESCRIPTION = "error_description"
        private const val PARAM_B2C_ERROR_CODE = "b2c_error_code"
        private const val PARAM_LOADING = "loading"
        
        // Errores B2C conocidos que pueden aparecer en URLs internas
        private const val B2C_ERROR_CANCEL = "AADB2C90091" // Usuario canceló
        private const val B2C_ERROR_FORGOT_PASSWORD = "AADB2C90118" // Password reset flow
    }
    
    private var hasHandledRedirect = false
    
    // Flag para ignorar eventos después de manejar el redirect exitosamente
    private var redirectSuccessful = false
    
    /**
     * MÉTODO CRÍTICO: Detecta cambios de URL por pushState/replaceState.
     * Este es el equivalente nativo al KVO de iOS sobre webView.url.
     * 
     * B2C usa pushState para actualizar la URL con parámetros de error
     * durante los flujos internos (validación, MFA, etc.) SIN navegación real.
     */
    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
        super.doUpdateVisitedHistory(view, url, isReload)
        
        url?.let { currentUrl ->
            android.util.Log.d("B2C_WEBVIEW", ">>> doUpdateVisitedHistory (pushState): $currentUrl")
            
            val scheme = Uri.parse(currentUrl).scheme?.lowercase() ?: ""
            
            // Detectar esquemas custom (msauth://, etc.) - el redirect puede venir via JS
            if (scheme != "http" && scheme != "https" && scheme != "about" && scheme != "data" && scheme.isNotEmpty()) {
                android.util.Log.d("B2C_WEBVIEW", ">>> Custom scheme via pushState! Handling redirect...")
                handleRedirect(currentUrl)
                return
            }
            
            // Detectar redirect URI (puede venir por pushState en algunos casos)
            if (currentUrl.startsWith(redirectUri)) {
                android.util.Log.d("B2C_WEBVIEW", ">>> MATCH via pushState! Handling redirect...")
                handleRedirect(currentUrl)
                return
            }
            
            // Detectar errores B2C en URLs internas (no solo en redirect)
            checkForB2CErrors(currentUrl)
            
            // Detectar estado de carga
            checkLoadingState(currentUrl)
        }
    }
    
    /**
     * Intercepta navegación antes de que ocurra.
     * Captura el redirect_uri con el código de autorización.
     * 
     * IMPORTANTE: También interceptamos CUALQUIER esquema no-HTTP para evitar
     * que el WebView crashee al intentar cargar esquemas custom como msauth://
     */
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val url = request?.url?.toString() ?: return false
        val scheme = request?.url?.scheme?.lowercase() ?: ""
        
        android.util.Log.d("B2C_WEBVIEW", ">>> shouldOverrideUrlLoading: $url")
        android.util.Log.d("B2C_WEBVIEW", ">>> Scheme: $scheme, RedirectUri: $redirectUri")
        
        // PRIMERO: Interceptar esquemas custom (msauth://, myapp://, etc.)
        // Esto evita que el WebView crashee al intentar cargar estos esquemas
        if (scheme != "http" && scheme != "https" && scheme != "about" && scheme != "data") {
            android.util.Log.d("B2C_WEBVIEW", ">>> Custom scheme detected! Handling as redirect...")
            handleRedirect(url)
            return true // Previene navegación, ya procesamos el redirect
        }
        
        // SEGUNDO: Verificar si es nuestro redirect_uri específico (por si viene como HTTPS)
        if (url.startsWith(redirectUri)) {
            android.util.Log.d("B2C_WEBVIEW", ">>> MATCH with redirectUri! Handling redirect...")
            handleRedirect(url)
            return true // Previene navegación, ya procesamos el redirect
        }
        
        return false // Permite navegación normal para otras URLs
    }
    
    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        if (!redirectSuccessful) {
            listener.onPageStarted(url)
        }
    }
    
    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        
        // Si ya manejamos el redirect exitosamente, ignorar eventos posteriores
        if (redirectSuccessful) {
            android.util.Log.d("B2C_WEBVIEW", ">>> Ignoring onPageFinished - redirect was already successful")
            return
        }
        
        listener.onPageFinished(url)
        
        // Verificar errores B2C también cuando la página termina de cargar
        url?.let { checkForB2CErrors(it) }
    }
    
    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        super.onReceivedError(view, request, error)
        
        // Si ya manejamos el redirect exitosamente, ignorar errores posteriores
        if (redirectSuccessful) {
            android.util.Log.d("B2C_WEBVIEW", ">>> Ignoring onReceivedError - redirect was already successful")
            return
        }
        
        // Solo reportar errores del frame principal
        if (request?.isForMainFrame == true) {
            val errorCode = error?.errorCode ?: -1
            val description = error?.description?.toString() ?: "Unknown error"
            listener.onNetworkError(errorCode, description)
        }
    }
    
    /**
     * Maneja el crash del proceso de renderizado del WebView.
     * Esto puede ocurrir por uso excesivo de memoria o errores internos.
     * 
     * @return true si la app manejó el crash, false para comportamiento por defecto (crash de app)
     */
    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
        android.util.Log.e("B2C_WEBVIEW", ">>> Renderer process gone! didCrash=${detail?.didCrash()}, redirectSuccessful=$redirectSuccessful")
        
        // Si ya manejamos el redirect exitosamente, ignorar el crash
        // (el WebView puede crashear después de que ya procesamos el código)
        if (redirectSuccessful) {
            android.util.Log.d("B2C_WEBVIEW", ">>> Ignoring crash - redirect was already successful")
            view?.destroy()
            return true
        }
        
        // Limpiar el WebView crasheado
        view?.destroy()
        
        // Notificar al listener como error de red para que pueda mostrar UI apropiada
        listener.onNetworkError(
            -1,
            "WebView renderer crashed. Please try again."
        )
        
        // Retornar true para indicar que manejamos el crash y evitar crash de la app
        return true
    }
    
    /**
     * Procesa el redirect_uri con el código de autorización o error OAuth.
     */
    private fun handleRedirect(url: String) {
        if (hasHandledRedirect) return
        hasHandledRedirect = true
        
        android.util.Log.d("B2C_WEBVIEW", ">>> handleRedirect: $url")
        
        val uri = Uri.parse(url)
        
        // Verificar si hay error OAuth estándar
        val error = uri.getQueryParameter(PARAM_ERROR)
        val errorDescription = uri.getQueryParameter(PARAM_ERROR_DESCRIPTION)
        
        if (error != null) {
            listener.onOAuthError(error, errorDescription ?: "No description")
            return
        }
        
        // Extraer código de autorización y state
        val code = uri.getQueryParameter(PARAM_CODE)
        val state = uri.getQueryParameter(PARAM_STATE)
        
        if (code != null && state != null) {
            android.util.Log.d("B2C_WEBVIEW", ">>> Code received! Marking redirect as successful")
            // Marcar como exitoso ANTES de notificar para ignorar crashes posteriores
            redirectSuccessful = true
            listener.onAuthorizationCodeReceived(code, state)
        } else {
            listener.onOAuthError(
                "missing_params",
                "Missing code or state in redirect"
            )
        }
    }
    
    /**
     * Detecta errores B2C en los query params de la URL actual.
     * Esto captura errores de validación, MFA, etc. que B2C reporta
     * actualizando la URL con pushState.
     */
    private fun checkForB2CErrors(url: String) {
        val uri = Uri.parse(url)
        
        val b2cErrorCode = uri.getQueryParameter(PARAM_B2C_ERROR_CODE)
        val errorDescription = uri.getQueryParameter(PARAM_ERROR_DESCRIPTION)
        
        if (b2cErrorCode != null) {
            val b2cError = B2CCustomError(
                code = b2cErrorCode,
                description = errorDescription ?: "B2C error occurred",
                originalUrl = url
            )
            
            // Errores especiales que requieren acción diferente
            when (b2cErrorCode) {
                B2C_ERROR_CANCEL -> {
                    listener.onUserCancelled()
                }
                B2C_ERROR_FORGOT_PASSWORD -> {
                    listener.onPasswordResetRequired()
                }
                else -> {
                    listener.onB2CError(b2cError)
                }
            }
        }
    }
    
    /**
     * Detecta si B2C está mostrando un indicador de carga.
     * Útil para mostrar/ocultar spinners en la UI.
     */
    private fun checkLoadingState(url: String) {
        val uri = Uri.parse(url)
        val loading = uri.getQueryParameter(PARAM_LOADING)
        
        if (loading != null) {
            val isLoading = loading.equals("true", ignoreCase = true)
            listener.onLoadingStateChanged(isLoading)
        }
    }
    
    /**
     * Permite resetear el estado para reiniciar el flujo.
     */
    fun reset() {
        hasHandledRedirect = false
    }
}

/**
 * Interface para callbacks del WebView B2C.
 * Implementada por el AuthManager o ViewModel.
 */
interface B2CWebViewListener {
    /**
     * Código de autorización recibido exitosamente.
     */
    fun onAuthorizationCodeReceived(code: String, state: String)
    
    /**
     * Error OAuth estándar en el redirect.
     */
    fun onOAuthError(error: String, description: String)
    
    /**
     * Error específico de B2C detectado en la URL.
     */
    fun onB2CError(error: B2CCustomError)
    
    /**
     * Usuario canceló el flujo (AADB2C90091).
     */
    fun onUserCancelled()
    
    /**
     * Se requiere flujo de password reset (AADB2C90118).
     */
    fun onPasswordResetRequired()
    
    /**
     * Error de red o conectividad.
     */
    fun onNetworkError(errorCode: Int, description: String)
    
    /**
     * Página empezó a cargar.
     */
    fun onPageStarted(url: String?)
    
    /**
     * Página terminó de cargar.
     */
    fun onPageFinished(url: String?)
    
    /**
     * B2C cambió su estado de loading interno.
     */
    fun onLoadingStateChanged(isLoading: Boolean)
}
