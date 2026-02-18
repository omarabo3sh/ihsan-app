package com.darmasr.charity.model

import com.darmasr.charity.data.repository.GroupMealStatus
import com.darmasr.charity.data.repository.MemberMealStatus

sealed class GroupState {
    object Idle : GroupState()
    object Loading : GroupState()
    data class Error(val message: String) : GroupState()
    data class GroupCreated(val group: GroupEntity) : GroupState()
    data class MembersUpdated(val members: List<BeneficiaryEntity>) : GroupState()
    data class GroupLoaded(val group: GroupEntity, val members: List<BeneficiaryEntity>) : GroupState()
    data class GroupStatus(
        val group: GroupEntity,
        val members: List<BeneficiaryEntity>,
        val mealStatus: GroupMealStatus,
        val memberStatuses: List<MemberMealStatus>
    ) : GroupState()
    data class PickupSuccess(val pickup: GroupMealPickupEntity, val message: String) : GroupState()
    data class MemberAdded(val user: BeneficiaryEntity) : GroupState()
    object LeftGroup : GroupState()
    object MealsAllocated : GroupState()

    // NEW: Add this for flexible consumption
    data class ConsumptionSuccess(
        val collectorName: String,
        val quantity: Int,
        val consumptionType: String,
        val message: String
    ) : GroupState()
}