package com.darmasr.charity.model

/**
 * Authentication State sealed class
 * Used to represent different authentication states in the app
 */
sealed class AuthState {
    /**
     * Loading state - checking authentication
     */
    object Loading : AuthState()

    /**
     * Not authenticated - user needs to login
     */
    object NotAuthenticated : AuthState()

    /**
     * Authenticated - user is logged in
     */
    data class Authenticated(val staff: StaffEntity) : AuthState()

    /**
     * Error state - authentication error occurred
     */
    data class Error(val message: String) : AuthState()
}