package com.ihsan.app.model

data class DeleteUserResponse(
    val success: Boolean = false,
    val message: String? = null,
    val error: String? = null
)