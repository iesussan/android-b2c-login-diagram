package org.cloud.anonymous.androidb2clogin.webview

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView

/**
 * Factory para crear y configurar WebViews para Azure AD B2C.
 * Aplica configuraciones de seguridad y compatibilidad.
 */
object B2CWebViewFactory {
    
    /**
     * Crea un WebView configurado para flujos de autenticación B2C.
     * 
     * @param context Contexto de la Activity
     * @param redirectUri El redirect URI para interceptar
     * @param listener Listener para eventos del WebView
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun create(
        context: Context,
        redirectUri: String,
        listener: B2CWebViewListener
    ): Pair<WebView, B2CWebViewClient> {
        val webView = WebView(context).apply {
            settings.apply {
                // JavaScript es requerido por las páginas de B2C
                javaScriptEnabled = true
                
                // DOM Storage para la UI de B2C
                domStorageEnabled = true
                
                // Permitir acceso a archivos (algunos flujos B2C pueden necesitarlo)
                allowFileAccess = false
                allowContentAccess = false
                
                // Cache mode - usar cache cuando sea posible para reducir memoria
                // LOAD_NO_CACHE causaba re-descarga constante y uso excesivo de memoria
                cacheMode = WebSettings.LOAD_DEFAULT
                
                // User agent (algunos IdPs lo verifican)
                userAgentString = settings.userAgentString + " AndroidB2CLogin/1.0"
                
                // Configuraciones de seguridad
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                
                // Zoom (generalmente no necesario para login)
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                
                // Optimizaciones de memoria para evitar crash del renderer
                // Reducir uso de memoria en tiles de renderizado
                setRenderPriority(WebSettings.RenderPriority.HIGH)
            }
            
            // Habilitar hardware acceleration para mejor rendimiento
            setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
        }
        
        val client = B2CWebViewClient(redirectUri, listener)
        webView.webViewClient = client
        
        return Pair(webView, client)
    }
    
    /**
     * Limpia todas las cookies del WebView.
     * Útil para logout o para forzar nuevo login.
     */
    fun clearCookies() {
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies(null)
        cookieManager.flush()
    }
    
    /**
     * Limpia el cache del WebView.
     */
    fun clearCache(webView: WebView) {
        webView.clearCache(true)
        webView.clearHistory()
        webView.clearFormData()
    }
    
    /**
     * Destruye el WebView liberando recursos.
     * Llamar cuando la Activity/Fragment se destruye.
     */
    fun destroy(webView: WebView) {
        webView.stopLoading()
        webView.clearHistory()
        webView.clearCache(true)
        webView.loadUrl("about:blank")
        webView.removeAllViews()
        webView.destroy()
    }
}
