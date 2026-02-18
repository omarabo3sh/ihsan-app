package com.darmasr.charity.model

import com.google.gson.annotations.SerializedName

/**
 * Response from LoginUser API
 * Creates row with loginTime only (consumptionTime empty)
 */
data class LoginUserResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("userId")
    val userId: Int? = null,

    @SerializedName("loginTime")
    val loginTime: String? = null,

    @SerializedName("message")
    val message: String? = null,

    @SerializedName("hasLoggedIn")
    val hasLoggedIn: Boolean = false,

    @SerializedName("error")
    val error: String? = null
)
