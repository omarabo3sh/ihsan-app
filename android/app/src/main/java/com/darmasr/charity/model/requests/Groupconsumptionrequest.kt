package com.darmasr.charity.model.requests

import com.google.gson.annotations.SerializedName

/**
 * Request for group consumption - multiple members at once
 * Now includes staff and branch tracking
 *
 * SPRINT 13B: Added fullCode support for collector and members
 */
data class GroupConsumptionRequest(
    @SerializedName("collectorId")
    val collectorId: Int,

    @SerializedName("collectorName")
    val collectorName: String,

    // SPRINT 13B: Collector's full code with prefix
    @SerializedName("collectorFullCode")
    val collectorFullCode: String? = null,

    @SerializedName("consumptionTime")
    val consumptionTime: String,

    @SerializedName("groupId")
    val groupId: Int? = null,

    @SerializedName("groupName")
    val groupName: String? = null,

    @SerializedName("members")
    val members: List<GroupMemberConsumption>,

    // ==================== Staff Tracking ====================
    @SerializedName("staffId")
    val staffId: String? = null,

    @SerializedName("staffName")
    val staffName: String? = null,

    @SerializedName("branchId")
    val branchId: String? = null,

    @SerializedName("branchName")
    val branchName: String? = null
)

/**
 * Individual member data for group consumption
 *
 * SPRINT 13B: Added fullCode field for each member
 */
data class GroupMemberConsumption(
    @SerializedName("userId")
    val userId: Int,

    @SerializedName("userName")
    val userName: String,

    // SPRINT 13B: Member's full code with prefix (e.g., "DMQ260001")
    @SerializedName("fullCode")
    val fullCode: String? = null,

    @SerializedName("mealCount")
    val mealCount: Int,

    @SerializedName("userHomeBranchId")
    val userHomeBranchId: String? = null
)