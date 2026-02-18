package com.darmasr.charity.model

data class DeleteUserResponse(
    val success: Boolean = false,
    val message: String? = null,
    val error: String? = null
)