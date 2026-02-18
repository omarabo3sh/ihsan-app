package com.darmasr.charity.model

sealed class AppState {
    data object Ideal: AppState()
    object Loading : AppState()
    data class Error(val message: String? = null) : AppState()
    data class Success(val data: HomeScreenModel) : AppState()

    data class UserFound(val user: BeneficiaryEntity): AppState()
}