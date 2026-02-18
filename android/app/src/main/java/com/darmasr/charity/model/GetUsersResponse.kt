package com.darmasr.charity.model

/**
 * Response model for GetUsers API
 *
 * SPRINT 13 UPDATE: Changed from "items" to "data" to match API response
 */
data class GetUsersResponse(
    val success: Boolean = false,
    val data: List<UserModel>? = null,   // API returns "data", not "items"
    val count: Int = 0,
    val error: String? = null
) {
    /**
     * Backward compatibility - some code may still use "items"
     */
    val items: List<UserModel>?
        get() = data
}