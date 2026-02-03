package org.cloud.anonymous.androidb2clogin.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import org.cloud.anonymous.androidb2clogin.R
import org.cloud.anonymous.androidb2clogin.databinding.FragmentWebviewBinding
import org.cloud.anonymous.androidb2clogin.webview.B2CWebViewFactory

/**
 * Fragment que contiene el WebView para el flujo de autenticación B2C.
 * 
 * @AndroidEntryPoint enables Hilt dependency injection.
 * 
 * Implementa:
 * - Creación del WebView con la configuración correcta
 * - Carga de la URL de autorización
 * - Manejo del botón de cancelar
 * - Limpieza adecuada del WebView en onDestroyView
 */
@AndroidEntryPoint
class WebViewFragment : Fragment() {
    
    private var _binding: FragmentWebviewBinding? = null
    private val binding get() = _binding!!
    
    private val authUrl: String by lazy {
        requireArguments().getString("authUrl") ?: ""
    }
    private val viewModel: AuthViewModel by activityViewModels()
    
    private var webView: WebView? = null
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWebviewBinding.inflate(inflater, container, false)
        return binding.root
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupWebView()
        setupUI()
        observeViewModel()
        
        // Cargar la URL de autorización
        webView?.loadUrl(authUrl)
    }
    
    private fun setupWebView() {
        val (createdWebView, _) = B2CWebViewFactory.create(
            context = requireContext(),
            redirectUri = viewModel.getRedirectUri(),
            listener = viewModel.getWebViewListener()
        )
        
        webView = createdWebView
        binding.webViewContainer.addView(webView)
    }
    
    private fun setupUI() {
        binding.closeButton.setOnClickListener {
            viewModel.cancelAuth()
            findNavController().popBackStack()
        }
    }
    
    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Observar loading
                launch {
                    viewModel.isLoading.collect { isLoading ->
                        binding.loadingOverlay.isVisible = isLoading
                    }
                }
                
                // Observar eventos
                launch {
                    viewModel.events.collect { event ->
                        handleEvent(event)
                    }
                }
            }
        }
    }
    
    private fun handleEvent(event: AuthEvent) {
        when (event) {
            is AuthEvent.AuthSuccess -> {
                // Navegar a Home
                findNavController().navigate(R.id.action_webview_to_home)
            }
            is AuthEvent.AuthCancelled, is AuthEvent.ShowError -> {
                // Volver al login
                findNavController().popBackStack()
            }
            is AuthEvent.PasswordResetRequired -> {
                // Cargar URL de password reset si está disponible
                viewModel.startPasswordReset()
                viewModel.authorizationUrl.value?.let { url ->
                    webView?.loadUrl(url)
                }
            }
            else -> { /* Handled elsewhere */ }
        }
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        
        // Limpieza crítica del WebView
        webView?.let {
            binding.webViewContainer.removeView(it)
            B2CWebViewFactory.destroy(it)
        }
        webView = null
        _binding = null
    }
}
