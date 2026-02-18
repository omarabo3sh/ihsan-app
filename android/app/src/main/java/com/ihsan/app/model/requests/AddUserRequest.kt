package com.ihsan.app.model.requests

import com.ihsan.app.model.UserModel

data class AddUserRequest(
    val users: List<UserModel>
)