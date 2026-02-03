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
import org.cloud.anonymous.androidb2clogin.auth.AuthenticatedUser
import org.cloud.anonymous.androidb2clogin.databinding.FragmentHomeBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Fragment de Home - muestra información del usuario autenticado.
 * 
 * @AndroidEntryPoint enables Hilt dependency injection.
 */
@AndroidEntryPoint
class HomeFragment : Fragment() {
    
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    
    private val viewModel: AuthViewModel by activityViewModels()
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupUI()
        observeViewModel()
    }
    
    private fun setupUI() {
        binding.refreshTokenButton.setOnClickListener {
            viewModel.refreshToken()
        }
        
        binding.signOutButton.setOnClickListener {
            viewModel.signOut()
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
                
                // Observar loading
                launch {
                    viewModel.isLoading.collect { isLoading ->
                        binding.loadingIndicator.isVisible = isLoading
                        binding.refreshTokenButton.isEnabled = !isLoading
                        binding.signOutButton.isEnabled = !isLoading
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
    
    private fun handleAuthState(state: AuthState) {
        when (state) {
            is AuthState.Authenticated -> {
                displayUserInfo(state.user)
            }
            is AuthState.Idle -> {
                // Usuario deslogueado, navegar a login
                findNavController().navigate(R.id.action_home_to_login)
            }
            is AuthState.Failed -> {
                Snackbar.make(binding.root, state.error.userMessage, Snackbar.LENGTH_LONG).show()
            }
            else -> { /* Ignore */ }
        }
    }
    
    private fun displayUserInfo(user: AuthenticatedUser) {
        // Nombre del usuario
        val displayName = user.claims.displayName
        binding.userNameTextView.text = displayName
        
        // Email
        binding.userEmailTextView.text = user.claims.primaryEmail ?: "No email"
        
        // Token status
        val tokenStatus = if (user.isAccessTokenValid) {
            "Access token is valid"
        } else {
            "Access token expired - refresh needed"
        }
        binding.tokenStatusTextView.text = tokenStatus
        
        // Subject ID (truncado)
        val subjectId = user.claims.subject?.take(20)?.let { "$it..." } 
            ?: user.claims.objectId?.take(20)?.let { "$it..." }
            ?: "Unknown"
        binding.subjectIdTextView.text = "Subject: $subjectId"
    }
    
    private fun handleEvent(event: AuthEvent) {
        when (event) {
            is AuthEvent.SignedOut -> {
                findNavController().navigate(R.id.action_home_to_login)
            }
            is AuthEvent.ShowError -> {
                Snackbar.make(binding.root, event.message, Snackbar.LENGTH_LONG).show()
            }
            else -> { /* Handled elsewhere */ }
        }
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
