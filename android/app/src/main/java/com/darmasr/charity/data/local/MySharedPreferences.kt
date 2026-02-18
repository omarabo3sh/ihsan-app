package com.darmasr.charity.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class SharedPreferencesHandler(private val context: Context) {

    companion object {
        private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "COUNTS_FILE")
        private val TOTAL_MEALS_KEY = intPreferencesKey("TOTAL_MEALS")
        private val TOTAL_MEMBERS_KEY = intPreferencesKey("TOTAL_MEMBERS")
        private val TOTAL_LOGIN_MEMBERS_KEY = intPreferencesKey("TOTAL_MEMBERS_LOGIN_COUNT")
        private val TOTAL_LOGIN_MEALS_KEY = intPreferencesKey("TOTAL_MEALS_LOGIN_COUNT")
        private val TOTAL_CONSUMPTION_MEMBERS_KEY = intPreferencesKey("TOTAL_MEMBERS_CONSUMPTION_COUNT")
        private val TOTAL_CONSUMPTION_MEALS_KEY = intPreferencesKey("TOTAL_MEALS_CONSUMPTION_COUNT")

        // Language preference
        private val LANGUAGE_KEY = stringPreferencesKey("LANGUAGE")
        private val IS_ARABIC_KEY = booleanPreferencesKey("IS_ARABIC")

        // Last attendance date key for day change detection
        private val LAST_ATTENDANCE_DATE_KEY = stringPreferencesKey("LAST_ATTENDANCE_DATE")

        // ==================== DELETED GROUPS FIX ====================
        // Track deleted group IDs to prevent them from being recreated by sync
        private val DELETED_GROUP_IDS_KEY = stringPreferencesKey("DELETED_GROUP_IDS")

        // ==================== DARK MODE ====================
        private val IS_DARK_MODE_KEY = booleanPreferencesKey("IS_DARK_MODE")
        // "system" | "light" | "dark"
        private val THEME_MODE_KEY = stringPreferencesKey("THEME_MODE")

        const val LANG_ENGLISH = "en"
        const val LANG_ARABIC = "ar"
    }

    // ==================== DELETED GROUPS TRACKING (FIX) ====================

    /**
     * Get the set of deleted group IDs
     * These groups were intentionally deleted and should NOT be recreated by sync
     */
    suspend fun getDeletedGroupIds(): Set<Int> {
        val stored = context.dataStore.data.first()[DELETED_GROUP_IDS_KEY] ?: ""
        if (stored.isBlank()) return emptySet()
        return stored.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    }

    /**
     * Add a group ID to the deleted list
     * Call this when user deletes a group
     */
    suspend fun addDeletedGroupId(groupId: Int) {
        val current = getDeletedGroupIds().toMutableSet()
        current.add(groupId)
        saveDeletedGroupIds(current)
    }

    /**
     * Remove a group ID from the deleted list
     * Call this if user creates a new group with the same ID
     */
    suspend fun removeDeletedGroupId(groupId: Int) {
        val current = getDeletedGroupIds().toMutableSet()
        current.remove(groupId)
        saveDeletedGroupIds(current)
    }

    /**
     * Check if a group ID is in the deleted list
     */
    suspend fun isGroupDeleted(groupId: Int): Boolean {
        return getDeletedGroupIds().contains(groupId)
    }

    /**
     * Clear all deleted group IDs
     * Call this on day change or manual reset
     */
    suspend fun clearDeletedGroupIds() {
        context.dataStore.edit { preferences ->
            preferences[DELETED_GROUP_IDS_KEY] = ""
        }
    }

    private suspend fun saveDeletedGroupIds(ids: Set<Int>) {
        context.dataStore.edit { preferences ->
            preferences[DELETED_GROUP_IDS_KEY] = ids.joinToString(",")
        }
    }

    // ==================== Language Methods ====================

    val currentLanguage: Flow<String> = context.dataStore.data
        .map { preferences -> preferences[LANGUAGE_KEY] ?: LANG_ARABIC }

    val isArabic: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[IS_ARABIC_KEY] ?: true }

    suspend fun setLanguage(languageCode: String) {
        context.dataStore.edit { preferences ->
            preferences[LANGUAGE_KEY] = languageCode
            preferences[IS_ARABIC_KEY] = languageCode == LANG_ARABIC
        }
    }

    suspend fun toggleLanguage(): String {
        val current = context.dataStore.data.first()[LANGUAGE_KEY] ?: LANG_ARABIC
        val newLang = if (current == LANG_ARABIC) LANG_ENGLISH else LANG_ARABIC
        setLanguage(newLang)
        return newLang
    }

    suspend fun getCurrentLanguageSync(): String {
        return context.dataStore.data.first()[LANGUAGE_KEY] ?: LANG_ARABIC
    }

    // ==================== Generic String Methods ====================

    /**
     * Get a string value from DataStore
     */
    suspend fun getString(key: String, defaultValue: String): String {
        val prefKey = stringPreferencesKey(key)
        return context.dataStore.data.first()[prefKey] ?: defaultValue
    }

    /**
     * Put a string value into DataStore
     */
    suspend fun putString(key: String, value: String) {
        val prefKey = stringPreferencesKey(key)
        context.dataStore.edit { preferences ->
            preferences[prefKey] = value
        }
    }

    // ==================== Generic Int Methods ====================

    /**
     * Get an int value from DataStore
     */
    suspend fun getInt(key: String, defaultValue: Int): Int {
        val prefKey = intPreferencesKey(key)
        return context.dataStore.data.first()[prefKey] ?: defaultValue
    }

    /**
     * Put an int value into DataStore
     */
    suspend fun putInt(key: String, value: Int) {
        val prefKey = intPreferencesKey(key)
        context.dataStore.edit { preferences ->
            preferences[prefKey] = value
        }
    }

    // ==================== Generic Long Methods ====================

    /**
     * Get a long value from DataStore
     */
    suspend fun getLong(key: String, defaultValue: Long): Long {
        val prefKey = longPreferencesKey(key)
        return context.dataStore.data.first()[prefKey] ?: defaultValue
    }

    /**
     * Put a long value into DataStore
     */
    suspend fun putLong(key: String, value: Long) {
        val prefKey = longPreferencesKey(key)
        context.dataStore.edit { preferences ->
            preferences[prefKey] = value
        }
    }

    // ==================== Generic Boolean Methods ====================

    /**
     * Get a boolean value from DataStore
     */
    suspend fun getBoolean(key: String, defaultValue: Boolean): Boolean {
        val prefKey = booleanPreferencesKey(key)
        return context.dataStore.data.first()[prefKey] ?: defaultValue
    }

    /**
     * Put a boolean value into DataStore
     */
    suspend fun putBoolean(key: String, value: Boolean) {
        val prefKey = booleanPreferencesKey(key)
        context.dataStore.edit { preferences ->
            preferences[prefKey] = value
        }
    }

    // ==================== Last Attendance Date Methods ====================

    /**
     * Get the last attendance date
     */
    suspend fun getLastAttendanceDate(): String {
        return context.dataStore.data.first()[LAST_ATTENDANCE_DATE_KEY] ?: ""
    }

    /**
     * Set the last attendance date
     */
    suspend fun setLastAttendanceDate(date: String) {
        context.dataStore.edit { preferences ->
            preferences[LAST_ATTENDANCE_DATE_KEY] = date
        }
    }

    /**
     * Flow for last attendance date
     */
    val lastAttendanceDate: Flow<String> = context.dataStore.data
        .map { preferences -> preferences[LAST_ATTENDANCE_DATE_KEY] ?: "" }

    // ==================== Count Methods ====================

    suspend fun updateTotalBeneficiariesCounts(totalMembersCount: Int, totalMealsCount: Int) {
        context.dataStore.edit { preferences ->
            preferences[TOTAL_MEALS_KEY] = totalMealsCount
            preferences[TOTAL_MEMBERS_KEY] = totalMembersCount
        }
    }

    suspend fun increaseBeneficiariesCounts(totalMembersCount: Int, totalMealsCount: Int) {
        context.dataStore.edit { preferences ->
            preferences[TOTAL_MEALS_KEY] = (preferences[TOTAL_MEALS_KEY] ?: 0) + totalMealsCount
            preferences[TOTAL_MEMBERS_KEY] = (preferences[TOTAL_MEMBERS_KEY] ?: 0) + totalMembersCount
        }
    }

    /**
     * Decrease beneficiaries counts (used when deleting a user)
     */
    suspend fun decreaseBeneficiariesCounts(membersCount: Int, mealsCount: Int) {
        context.dataStore.edit { preferences ->
            val currentMeals = preferences[TOTAL_MEALS_KEY] ?: 0
            val currentMembers = preferences[TOTAL_MEMBERS_KEY] ?: 0

            preferences[TOTAL_MEALS_KEY] = maxOf(0, currentMeals - mealsCount)
            preferences[TOTAL_MEMBERS_KEY] = maxOf(0, currentMembers - membersCount)
        }
    }

    suspend fun updateLoginBeneficiariesCounts(loginMealsCount: Int) {
        context.dataStore.edit { preferences ->
            val membersLoginCount = preferences[TOTAL_LOGIN_MEMBERS_KEY] ?: 0
            val mealsLoginCount = preferences[TOTAL_LOGIN_MEALS_KEY] ?: 0

            preferences[TOTAL_LOGIN_MEMBERS_KEY] = membersLoginCount + 1
            preferences[TOTAL_LOGIN_MEALS_KEY] = mealsLoginCount + loginMealsCount
        }
    }

    suspend fun updateConsumptionBeneficiariesCounts(consumptionMealsCount: Int) {
        context.dataStore.edit { preferences ->
            val membersConsumptionCount = preferences[TOTAL_CONSUMPTION_MEMBERS_KEY] ?: 0
            val mealsConsumptionCount = preferences[TOTAL_CONSUMPTION_MEALS_KEY] ?: 0

            preferences[TOTAL_CONSUMPTION_MEMBERS_KEY] = membersConsumptionCount + 1
            preferences[TOTAL_CONSUMPTION_MEALS_KEY] = mealsConsumptionCount + consumptionMealsCount
        }
    }

    /**
     * Set attendance counts directly (used when syncing from sheets)
     */
    suspend fun setAttendanceCounts(
        loginMembers: Int,
        loginMeals: Int,
        consumptionMembers: Int,
        consumptionMeals: Int
    ) {
        context.dataStore.edit { preferences ->
            preferences[TOTAL_LOGIN_MEMBERS_KEY] = loginMembers
            preferences[TOTAL_LOGIN_MEALS_KEY] = loginMeals
            preferences[TOTAL_CONSUMPTION_MEMBERS_KEY] = consumptionMembers
            preferences[TOTAL_CONSUMPTION_MEALS_KEY] = consumptionMeals
        }
    }

    val totalMealsCount: Flow<Int> = context.dataStore.data
        .map { preferences -> preferences[TOTAL_MEALS_KEY] ?: 0 }

    val totalMembersCount: Flow<Int> = context.dataStore.data
        .map { preferences -> preferences[TOTAL_MEMBERS_KEY] ?: 0 }

    val totalLoginMealsCount: Flow<Int> = context.dataStore.data
        .map { preferences -> preferences[TOTAL_LOGIN_MEALS_KEY] ?: 0 }

    val totalLoginMembersCount: Flow<Int> = context.dataStore.data
        .map { preferences -> preferences[TOTAL_LOGIN_MEMBERS_KEY] ?: 0 }

    val totalConsumptionMealsCount: Flow<Int> = context.dataStore.data
        .map { preferences -> preferences[TOTAL_CONSUMPTION_MEALS_KEY] ?: 0 }

    val totalConsumptionMembersCount: Flow<Int> = context.dataStore.data
        .map { preferences -> preferences[TOTAL_CONSUMPTION_MEMBERS_KEY] ?: 0 }

    suspend fun clearAttendanceCounts() {
        context.dataStore.edit { preferences ->
            preferences[TOTAL_LOGIN_MEMBERS_KEY] = 0
            preferences[TOTAL_LOGIN_MEALS_KEY] = 0
            preferences[TOTAL_CONSUMPTION_MEMBERS_KEY] = 0
            preferences[TOTAL_CONSUMPTION_MEALS_KEY] = 0
        }
    }

    // ==================== DARK MODE ====================

    /**
     * Get theme mode: "system" (default), "light", or "dark"
     */
    suspend fun getThemeMode(): String {
        return context.dataStore.data.first()[THEME_MODE_KEY] ?: "system"
    }

    /**
     * Observable theme mode flow
     */
    val themeModeFlow: Flow<String> = context.dataStore.data
        .map { preferences -> preferences[THEME_MODE_KEY] ?: "system" }

    /**
     * Set theme mode: "system", "light", or "dark"
     */
    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[THEME_MODE_KEY] = mode
        }
    }
}