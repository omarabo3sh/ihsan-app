package com.darmasr.charity.ui.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.LoginResult
import com.darmasr.charity.model.SelectedBranch
import com.darmasr.charity.model.AuthState
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.StaffEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for authentication screens (Login, Branch Selection)
 */
@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    companion object {
        private const val TAG = "AuthViewModel"
    }

    // ==================== UI STATE ====================

    private val _loginUiState = MutableStateFlow(LoginUiState())
    val loginUiState: StateFlow<LoginUiState> = _loginUiState.asStateFlow()

    private val _branchSelectionState = MutableStateFlow(BranchSelectionState())
    val branchSelectionState: StateFlow<BranchSelectionState> = _branchSelectionState.asStateFlow()

    // ==================== AUTH STATE ====================

    val authState: StateFlow<AuthState> = authRepository.getAuthStateFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AuthState.Loading
        )

    val currentStaff: StateFlow<StaffEntity?> = authRepository.getCurrentStaffFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val selectedBranch: StateFlow<SelectedBranch?> = authRepository.getSelectedBranchFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    // ==================== LOGIN FUNCTIONS ====================

    fun onUsernameChanged(username: String) {
        _loginUiState.update { it.copy(username = username, error = null, errorAr = null) }
    }

    fun onPasswordChanged(password: String) {
        _loginUiState.update { it.copy(password = password, error = null, errorAr = null) }
    }

    fun togglePasswordVisibility() {
        _loginUiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun login() {
        val username = _loginUiState.value.username.trim()
        val password = _loginUiState.value.password

        // Validate input
        if (username.isBlank()) {
            _loginUiState.update {
                it.copy(
                    error = "Please enter username",
                    errorAr = "الرجاء إدخال اسم المستخدم"
                )
            }
            return
        }

        if (password.isBlank()) {
            _loginUiState.update {
                it.copy(
                    error = "Please enter password",
                    errorAr = "الرجاء إدخال كلمة المرور"
                )
            }
            return
        }

        viewModelScope.launch {
            _loginUiState.update { it.copy(isLoading = true, error = null, errorAr = null) }

            when (val result = authRepository.login(username, password)) {
                is LoginResult.Success -> {
                    Log.d(TAG, "Login successful: ${result.staff.displayName}")
                    _loginUiState.update {
                        it.copy(
                            isLoading = false,
                            error = null,
                            errorAr = null
                        )
                    }
                }
                is LoginResult.Error -> {
                    Log.e(TAG, "Login failed: ${result.message}")
                    _loginUiState.update {
                        it.copy(
                            isLoading = false,
                            error = result.message,
                            errorAr = result.messageAr
                        )
                    }
                }
            }
        }
    }

    // ==================== AUTH STATE CHECK ====================

    fun checkAuthState() {
        viewModelScope.launch {
            Log.d(TAG, "Checking auth state...")
            authRepository.checkAuthState()
        }
    }

    // ==================== LOGOUT ====================

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
            // Reset UI state
            _loginUiState.value = LoginUiState()
            _branchSelectionState.value = BranchSelectionState()
        }
    }

    // ==================== BRANCH SELECTION ====================

    fun loadBranches() {
        viewModelScope.launch {
            _branchSelectionState.update { it.copy(isLoading = true, error = null) }

            try {
                val branches = authRepository.getAllBranches()
                _branchSelectionState.update {
                    it.copy(
                        isLoading = false,
                        branches = branches,
                        error = null
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading branches", e)
                _branchSelectionState.update {
                    it.copy(
                        isLoading = false,
                        error = e.message
                    )
                }
            }
        }
    }

    fun selectBranch(branch: BranchEntity) {
        viewModelScope.launch {
            val selectedBranch = SelectedBranch.fromEntity(branch)
            authRepository.setSelectedBranch(selectedBranch)
            _branchSelectionState.update { it.copy(selectedBranch = branch) }
        }
    }

    fun clearError() {
        _loginUiState.update { it.copy(error = null, errorAr = null) }
        _branchSelectionState.update { it.copy(error = null) }
    }
}

/**
 * UI State for Login Screen
 */
data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val isPasswordVisible: Boolean = false,
    val error: String? = null,
    val errorAr: String? = null
)

/**
 * UI State for Branch Selection Screen
 */
data class BranchSelectionState(
    val isLoading: Boolean = false,
    val branches: List<BranchEntity> = emptyList(),
    val selectedBranch: BranchEntity? = null,
    val error: String? = null
)