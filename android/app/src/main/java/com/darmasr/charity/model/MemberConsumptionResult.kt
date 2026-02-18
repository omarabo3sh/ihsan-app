package com.darmasr.charity.model

import com.google.gson.annotations.SerializedName

data class MemberConsumptionResult(
    @SerializedName("userId")
    val userId: Int = 0,

    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("updated")
    val updated: Boolean = false,

    @SerializedName("created")
    val created: Boolean = false,

    @SerializedName("skipped")
    val skipped: Boolean = false,

    @SerializedName("error")
    val error: String? = null
)
