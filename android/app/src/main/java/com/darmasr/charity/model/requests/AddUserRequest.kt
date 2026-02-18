package com.darmasr.charity.model.requests

import com.darmasr.charity.model.UserModel

data class AddUserRequest(
    val users: List<UserModel>
)