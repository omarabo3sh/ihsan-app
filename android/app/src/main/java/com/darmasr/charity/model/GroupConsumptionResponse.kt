package com.darmasr.charity.model

import com.google.gson.annotations.SerializedName

data class GroupConsumptionResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("collectorId")
    val collectorId: Int? = null,

    @SerializedName("collectorName")
    val collectorName: String? = null,

    @SerializedName("groupId")
    val groupId: Int? = null,

    @SerializedName("groupName")
    val groupName: String? = null,

    @SerializedName("totalMealsConsumed")
    val totalMealsConsumed: Int = 0,

    @SerializedName("membersProcessed")
    val membersProcessed: Int = 0,

    @SerializedName("results")
    val results: List<MemberConsumptionResult> = emptyList(),

    @SerializedName("consumptionTime")
    val consumptionTime: String? = null,

    @SerializedName("error")
    val error: String? = null
)