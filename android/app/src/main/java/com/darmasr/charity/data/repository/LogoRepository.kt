package com.darmasr.charity.data.repository

import kotlinx.coroutines.flow.Flow

/**
 * Repository for managing app logo from Firebase Storage
 *
 * Firebase structure:
 * /settings/logo
 *   - url: String (Firebase Storage download URL)
 *   - lastUpdated: Long (timestamp)
 */
interface LogoRepository {

    /**
     * Get logo URL from Firebase
     * Returns null if no custom logo is set
     */
    suspend fun getLogoUrl(): String?

    /**
     * Observe logo URL changes in real-time
     */
    fun observeLogoUrl(): Flow<String?>

    /**
     * Update logo URL (Owner only)
     */
    suspend fun updateLogoUrl(url: String): Result<Unit>

    /**
     * Clear custom logo (revert to default)
     */
    suspend fun clearLogo(): Result<Unit>
}