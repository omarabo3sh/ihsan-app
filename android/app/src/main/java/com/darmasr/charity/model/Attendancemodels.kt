package com.darmasr.charity.model

import com.google.gson.annotations.SerializedName

/**
 * Response for getting today's attendance from Google Sheets
 * Uses AttendanceRecordModel to maintain consistency with existing code
 */
data class GetAttendanceResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("date")
    val date: String? = null,

    @SerializedName("records")
    val records: List<AttendanceRecordModel>? = null,

    @SerializedName("totalMembers")
    val totalMembers: Int = 0,

    @SerializedName("totalMeals")
    val totalMeals: Int = 0,

    @SerializedName("error")
    val error: String? = null
)

/**
 * Response for getting today's statistics
 * Handles both field name formats from different API versions
 */
data class GetTodayStatsResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("date")
    val date: String? = null,

    @SerializedName("totalMembers")
    val totalMembers: Int = 0,

    @SerializedName("totalMeals")
    val totalMeals: Int = 0,

    // API returns "totalLogins" - map to loggedInMembers for consistency
    @SerializedName("totalLogins")
    private val _totalLogins: Int = 0,

    // API returns "totalLoginMeals"
    @SerializedName("totalLoginMeals")
    private val _totalLoginMeals: Int = 0,

    // API returns "totalConsumptions"
    @SerializedName("totalConsumptions")
    private val _totalConsumptions: Int = 0,

    // API returns "totalConsumedMeals"
    @SerializedName("totalConsumedMeals")
    private val _totalConsumedMeals: Int = 0,

    // Alternative field names (from GetTodayStatsFromSheet)
    @SerializedName("loggedInMembers")
    private val _loggedInMembers: Int = 0,

    @SerializedName("loggedInMeals")
    private val _loggedInMeals: Int = 0,

    @SerializedName("consumedMembers")
    private val _consumedMembers: Int = 0,

    @SerializedName("consumedMeals")
    private val _consumedMeals: Int = 0,

    @SerializedName("error")
    val error: String? = null
) {
    // Computed properties that return whichever field has a value
    val loggedInMembers: Int get() = if (_loggedInMembers > 0) _loggedInMembers else _totalLogins
    val loggedInMeals: Int get() = if (_loggedInMeals > 0) _loggedInMeals else _totalLoginMeals
    val consumedMembers: Int get() = if (_consumedMembers > 0) _consumedMembers else _totalConsumptions
    val consumedMeals: Int get() = if (_consumedMeals > 0) _consumedMeals else _totalConsumedMeals

    // Keep old names for backward compatibility
    val totalLogins: Int get() = loggedInMembers
    val totalConsumptions: Int get() = consumedMembers
}

/**
 * Response for checking if a user has consumed today
 * Uses AttendanceRecordModel to maintain consistency with existing code
 */
data class CheckUserConsumedResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("userId")
    val userId: Int = 0,

    @SerializedName("hasLoggedIn")
    val hasLoggedIn: Boolean = false,

    @SerializedName("hasConsumed")
    val hasConsumed: Boolean = false,

    @SerializedName("record")
    val record: AttendanceRecordModel? = null,

    @SerializedName("error")
    val error: String? = null
)