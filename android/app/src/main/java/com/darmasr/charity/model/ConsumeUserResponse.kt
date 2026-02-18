package com.darmasr.charity.model

import com.google.gson.annotations.SerializedName

data class ConsumeUserResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("userId")
    val userId: Int? = null,

    @SerializedName("loginTime")
    val loginTime: String? = null,

    @SerializedName("consumptionTime")
    val consumptionTime: String? = null,

    @SerializedName("autoLogin")
    val autoLogin: Boolean = false,

    @SerializedName("message")
    val message: String? = null,

    @SerializedName("hasConsumed")
    val hasConsumed: Boolean = false,

    @SerializedName("error")
    val error: String? = null
)
