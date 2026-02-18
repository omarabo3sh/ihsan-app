    package com.darmasr.charity.model

    import com.darmasr.charity.ui.screens.InputType

    /**
     * Group-related intents (actions)
     */
    sealed class GroupIntent {
        // Group Management
        data class CreateGroupWithAdmin(val name: String, val adminNationalIdOrQr: String) : GroupIntent()
        data class CreateGroup(val name: String, val adminUserId: Int) : GroupIntent()
        data class AddMembers(val groupId: Int, val userIds: List<Int>) : GroupIntent()
        data class AddMemberByQr(val groupId: Int, val qrCode: Int) : GroupIntent()
        // Updated: Add member with specific search type
        data class AddMemberBySearchType(val groupId: Int, val value: String, val inputType: InputType) : GroupIntent()
        // Keep for backward compatibility with QR scanning
        data class AddMemberByNationalId(val groupId: Int, val nationalId: String) : GroupIntent()

//        data class AddMemberByNationalId(val groupId: Int, val nationalIdOrQr: String) : GroupIntent()
        data class AddMemberById(val groupId: Int, val userId: Int) : GroupIntent()
        data class RemoveMember(val groupId: Int, val userId: Int) : GroupIntent()
        data class LeaveGroup(val userId: Int) : GroupIntent()

        // Permissions
        data class SetPickupPermission(
            val groupId: Int,
            val userId: Int,
            val canPickupForGroup: Boolean,
            val canPickupForMembers: List<Int>
        ) : GroupIntent()

        // Loading
        data class LoadGroupStatus(val groupId: Int) : GroupIntent()
        data class LoadUserGroup(val userId: Int) : GroupIntent()

        // Meal Operations (legacy)
        data class PickupGroupMeal(val userId: Int, val quantity: Int) : GroupIntent()
        data class PickupForMember(val pickerId: Int, val forUserId: Int) : GroupIntent()
        data class AllocateGroupMeals(val groupId: Int, val date: String, val quantity: Int) : GroupIntent()

        // Flexible consumption options
        data class ConsumeOwnMeals(val groupId: Int, val userId: Int) : GroupIntent()
        data class ConsumeAllGroupMeals(val groupId: Int, val collectorId: Int) : GroupIntent()
        data class ConsumeCustomAmount(val groupId: Int, val collectorId: Int, val quantity: Int) : GroupIntent()

        // Consume for selected members only
        data class ConsumeSelectedMembers(
            val groupId: Int,
            val collectorId: Int,
            val selectedMemberIds: List<Int>
        ) : GroupIntent()

        // Reset
        object ResetState : GroupIntent()
    }