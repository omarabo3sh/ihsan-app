package com.darmasr.charity.model

import com.google.gson.annotations.SerializedName

/**
 * Response from CheckUserStatusToday API
 * Checks if user has logged in and/or consumed TODAY
 * Now includes staff and branch tracking info
 *
 * SPRINT 13B: Added fullCode field
 */
data class CheckUserStatusResponse(
    @SerializedName("hasLoggedIn")
    val hasLoggedIn: Boolean = false,

    @SerializedName("hasConsumed")
    val hasConsumed: Boolean = false,

    @SerializedName("loginTime")
    val loginTime: String? = null,

    @SerializedName("consumptionTime")
    val consumptionTime: String? = null,

    @SerializedName("mealsConsumed")
    val mealsConsumed: Int = 0,

    @SerializedName("error")
    val error: String? = null,

    // ==================== SPRINT 13B - PREFIX CODE ====================
    @SerializedName("fullCode")
    val fullCode: String? = null,

    // ==================== Login Tracking ====================
    @SerializedName("loggedByStaffId")
    val loggedByStaffId: String? = null,

    @SerializedName("loggedByStaffName")
    val loggedByStaffName: String? = null,

    @SerializedName("loggedAtBranchId")
    val loggedAtBranchId: String? = null,

    @SerializedName("loggedAtBranchName")
    val loggedAtBranchName: String? = null,

    // ==================== Consumption Tracking ====================
    @SerializedName("consumedByStaffId")
    val consumedByStaffId: String? = null,

    @SerializedName("consumedByStaffName")
    val consumedByStaffName: String? = null,

    @SerializedName("consumedAtBranchId")
    val consumedAtBranchId: String? = null,

    @SerializedName("consumedAtBranchName")
    val consumedAtBranchName: String? = null,

    // ==================== Collector Info ====================
    @SerializedName("collectedById")
    val collectedById: Int? = null,

    @SerializedName("collectedByName")
    val collectedByName: String? = null
)