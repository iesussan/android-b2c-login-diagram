package org.cloud.anonymous.androidb2clogin.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import org.cloud.anonymous.androidb2clogin.R
import org.cloud.anonymous.androidb2clogin.auth.AuthState
import org.cloud.anonymous.androidb2clogin.databinding.FragmentLoginBinding

/**
 * Fragment de login - pantalla inicial de la app.
 * 
 * @AndroidEntryPoint enables Hilt dependency injection.
 */
@AndroidEntryPoint
class LoginFragment : Fragment() {
    
    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!
    
    private val viewModel: AuthViewModel by activityViewModels()
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupUI()
        observeViewModel()
    }
    
    private fun setupUI() {
        binding.signInButton.setOnClickListener {
            viewModel.signIn()
        }
    }
    
    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Observar estado de autenticación
                launch {
                    viewModel.authState.collect { state ->
                        handleAuthState(state)
                    }
                }
                
                // Observar estado de loading
                launch {
                    viewModel.isLoading.collect { isLoading ->
                        binding.loadingIndicator.isVisible = isLoading
                        binding.signInButton.isEnabled = !isLoading
                    }
                }
                
                // Observar eventos one-time
                launch {
                    viewModel.events.collect { event ->
                        handleEvent(event)
                    }
                }
            }
        }
    }
    
    private fun handleAuthState(state: AuthState) {
        when (state) {
            is AuthState.Idle -> {
                binding.statusTextView.isVisible = false
            }
            is AuthState.Authenticating -> {
                binding.statusTextView.isVisible = false
            }
            is AuthState.Authenticated -> {
                // Navegar a Home
                findNavController().navigate(R.id.action_login_to_home)
            }
            is AuthState.Failed -> {
                binding.statusTextView.isVisible = true
                val decodedMessage = try {
                    java.net.URLDecoder.decode(state.error.userMessage, "UTF-8")
                } catch (e: Exception) {
                    state.error.userMessage
                }
                binding.statusTextView.text = decodedMessage
            }
        }
    }
    
    private fun handleEvent(event: AuthEvent) {
        when (event) {
            is AuthEvent.LoadWebView -> {
                // Navegar al WebView fragment con la URL usando Bundle
                val bundle = android.os.Bundle().apply {
                    putString("authUrl", event.url)
                }
                findNavController().navigate(R.id.action_login_to_webview, bundle)
            }
            is AuthEvent.ShowError -> {
                val decodedMessage = try {
                    java.net.URLDecoder.decode(event.message, "UTF-8")
                } catch (e: Exception) {
                    event.message
                }
                Snackbar.make(binding.root, decodedMessage, Snackbar.LENGTH_LONG).show()
            }
            is AuthEvent.AuthCancelled -> {
                Snackbar.make(binding.root, R.string.error_cancelled, Snackbar.LENGTH_SHORT).show()
            }
            is AuthEvent.PasswordResetRequired -> {
                viewModel.startPasswordReset()
            }
            else -> { /* Handled elsewhere */ }
        }
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
