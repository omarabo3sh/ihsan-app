package com.darmasr.charity.model.requests

/**
 * Request models for Group operations
 */

data class AddGroupRequest(
    val name: String,
    val totalMeals: Int = 0
)

data class UpdateGroupRequest(
    val groupId: Int,
    val name: String? = null,
    val totalMeals: Int? = null
)

data class DeleteGroupRequest(
    val groupId: Int
)

data class SyncGroupsRequest(
    val groups: List<com.darmasr.charity.model.GroupModel>
)

data class AddMemberToGroupRequest(
    val userId: Int,
    val groupId: Int,
    val groupName: String? = null
)

data class RemoveMemberFromGroupRequest(
    val userId: Int
)

data class SyncGroupMembersRequest(
    val members: List<com.darmasr.charity.model.UserModel>
)