package com.darmasr.charity.ui.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.repository.LogoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for managing app logo from Firebase Storage
 *
 * Usage in Composables:
 * ```
 * val logoViewModel: LogoViewModel = hiltViewModel()
 * val logoUrl by logoViewModel.logoUrl.collectAsState()
 *
 * AppLogo(logoUrl = logoUrl)
 * ```
 */
@HiltViewModel
class LogoViewModel @Inject constructor(
    private val logoRepository: LogoRepository
) : ViewModel() {

    companion object {
        private const val TAG = "LogoViewModel"
    }

    private val _logoUrl = MutableStateFlow<String?>(null)
    val logoUrl: StateFlow<String?> = _logoUrl.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        observeLogoUrl()
    }

    /**
     * Start observing logo URL changes from Firebase
     */
    private fun observeLogoUrl() {
        viewModelScope.launch {
            logoRepository.observeLogoUrl()
                .catch { e ->
                    Log.e(TAG, "Error observing logo URL", e)
                    _error.value = e.message
                }
                .collect { url ->
                    Log.d(TAG, "Logo URL updated: ${url?.take(50) ?: "null"}")
                    _logoUrl.value = url
                }
        }
    }

    /**
     * Manually refresh logo URL
     */
    fun refreshLogoUrl() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val url = logoRepository.getLogoUrl()
                _logoUrl.value = url
                _error.value = null
            } catch (e: Exception) {
                Log.e(TAG, "Error refreshing logo URL", e)
                _error.value = e.message
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Update logo URL (Owner only)
     */
    fun updateLogoUrl(url: String) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                logoRepository.updateLogoUrl(url).onSuccess {
                    Log.d(TAG, "Logo URL updated successfully")
                    _error.value = null
                }.onFailure { e ->
                    Log.e(TAG, "Error updating logo URL", e)
                    _error.value = e.message
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Clear custom logo (revert to default)
     */
    fun clearLogo() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                logoRepository.clearLogo().onSuccess {
                    Log.d(TAG, "Logo cleared successfully")
                    _logoUrl.value = null
                    _error.value = null
                }.onFailure { e ->
                    Log.e(TAG, "Error clearing logo", e)
                    _error.value = e.message
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun clearError() {
        _error.value = null
    }
}