package com.darmasr.charity.data.repository

/**
 * Settings Repository
 *
 * Stores app settings in Firebase /settings
 * All devices listen for changes in real-time
 *
 * DataSourceMode REMOVED — app is always hybrid:
 *   Queue → Firebase RTDB (real-time)
 *   Beneficiaries/Groups → Sheets → Room
 *   Guests → Room only
 */
interface SettingsRepository {

    /**
     * Get who last updated settings
     */
    suspend fun getLastUpdatedBy(): String?
}