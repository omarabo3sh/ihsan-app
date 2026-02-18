    package com.darmasr.charity.model

    /**
     * GroupModel - Used for API communication with Google Sheets
     */
    data class GroupModel(
        val groupId: Int = 0,
        val name: String,
        val totalMeals: Int = 0,
        val createdAt: String? = null
    )

    /**
     * Response for GetGroups API call
     */
    data class GetGroupsResponse(
        val groups: List<GroupModel>? = null,
        val error: String? = null
    )

    /**
     * Response for group operations (add/update/delete)
     */
    data class GroupOperationResponse(
        val status: String? = null,
        val error: String? = null,
        val group: GroupModel? = null,
        val addedCount: Int? = null,
        val updatedCount: Int? = null
    )

    /**
     * Response for GetGroupMembers API call
     */
    data class GetGroupMembersResponse(
        val members: List<UserModel>? = null,
        val error: String? = null
    )