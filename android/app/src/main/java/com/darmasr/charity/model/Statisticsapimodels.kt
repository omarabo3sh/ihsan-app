package com.darmasr.charity.model.response

import com.google.gson.annotations.SerializedName

/**
 * Sprint 16: API Response Models for Statistics
 *
 * These models are used to parse responses from Google Sheets API
 * Updated with type, crossBranch, and fullCode filter support
 */

/**
 * Statistics response for a single date
 */
data class StatisticsResponse(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("date") val date: String? = null,
    @SerializedName("branchId") val branchId: String? = null,
    @SerializedName("branchName") val branchName: String? = null,

    // Login stats
    @SerializedName("loginCount") val loginCount: Int? = 0,
    @SerializedName("loginMeals") val loginMeals: Int? = 0,

    // Consumption stats
    @SerializedName("consumedCount") val consumedCount: Int? = 0,
    @SerializedName("consumedMeals") val consumedMeals: Int? = 0,

    // Guest stats
    @SerializedName("guestCount") val guestCount: Int? = 0,
    @SerializedName("guestMeals") val guestMeals: Int? = 0,

    // Group stats
    @SerializedName("groupCount") val groupCount: Int? = 0,
    @SerializedName("groupMeals") val groupMeals: Int? = 0,

    // Cross-branch stats (when crossBranch filter is used)
    @SerializedName("homeBranchCount") val homeBranchCount: Int? = null,
    @SerializedName("crossBranchCount") val crossBranchCount: Int? = null,

    // Matched records (when fullCode filter is used)
    @SerializedName("matchedRecords") val matchedRecords: List<MatchedRecord>? = null,

    // Applied filters info
    @SerializedName("filters") val filters: AppliedFilters? = null,

    @SerializedName("error") val error: String? = null
)

/**
 * Record matched when filtering by fullCode
 */
data class MatchedRecord(
    @SerializedName("fullCode") val fullCode: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("mealCount") val mealCount: Int? = null,
    @SerializedName("loginTime") val loginTime: String? = null,
    @SerializedName("consumptionTime") val consumptionTime: String? = null,
    @SerializedName("loggedByStaffName") val loggedByStaffName: String? = null,
    @SerializedName("consumedByStaffName") val consumedByStaffName: String? = null,
    @SerializedName("branchId") val branchId: String? = null,
    @SerializedName("branchName") val branchName: String? = null,
    @SerializedName("isHomeBranch") val isHomeBranch: Boolean? = null
)

/**
 * Applied filters returned in response
 */
data class AppliedFilters(
    @SerializedName("date") val date: String? = null,
    @SerializedName("branchId") val branchId: String? = null,
    @SerializedName("staffName") val staffName: String? = null,
    @SerializedName("mealCount") val mealCount: Int? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("crossBranch") val crossBranch: String? = null,
    @SerializedName("fullCode") val fullCode: String? = null
)

/**
 * Branch comparison response
 */
data class BranchComparisonResponse(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("date") val date: String? = null,
    @SerializedName("branches") val branches: List<BranchStatsData>? = null,
    @SerializedName("error") val error: String? = null
)

data class BranchStatsData(
    @SerializedName("branchId") val branchId: String? = null,
    @SerializedName("branchName") val branchName: String? = null,
    @SerializedName("branchNameAr") val branchNameAr: String? = null,
    @SerializedName("loginCount") val loginCount: Int? = 0,
    @SerializedName("loginMeals") val loginMeals: Int? = 0,
    @SerializedName("consumedCount") val consumedCount: Int? = 0,
    @SerializedName("consumedMeals") val consumedMeals: Int? = 0,
    @SerializedName("guestCount") val guestCount: Int? = 0,
    @SerializedName("guestMeals") val guestMeals: Int? = 0
)

/**
 * Staff performance response
 */
data class StaffPerformanceResponse(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("date") val date: String? = null,
    @SerializedName("staff") val staff: List<StaffStatsData>? = null,
    @SerializedName("error") val error: String? = null
)

data class StaffStatsData(
    @SerializedName("staffId") val staffId: String? = null,
    @SerializedName("staffName") val staffName: String? = null,
    @SerializedName("branchId") val branchId: String? = null,
    @SerializedName("branchName") val branchName: String? = null,
    @SerializedName("loginCount") val loginCount: Int? = 0,
    @SerializedName("consumeCount") val consumeCount: Int? = 0,
    @SerializedName("guestCount") val guestCount: Int? = 0
)

/**
 * Guest stats response
 */
data class GuestStatsResponse(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("guestCount") val guestCount: Int? = 0,
    @SerializedName("guestMeals") val guestMeals: Int? = 0,
    @SerializedName("error") val error: String? = null
)