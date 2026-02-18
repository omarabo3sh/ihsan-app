package com.darmasr.charity.data.repository

import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.model.GroupMealPickupEntity
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for Group operations
 *
 * SPRINT 13B: Updated GroupMemberForConsumption to include fullCode
 * UPDATED: Added getAllGroupsFlow for real-time observation
 */
interface GroupRepository {
    // ==================== Group Management ====================
    suspend fun createGroupWithAdmin(name: String, adminNationalIdOrQr: String): GroupEntity
    suspend fun createGroup(name: String): GroupEntity
    suspend fun getAllGroups(): List<GroupEntity>

    /**
     * Flow to observe all groups - UI automatically updates when groups change
     */
    fun getAllGroupsFlow(): Flow<List<GroupEntity>>

    suspend fun getGroup(groupId: Int): GroupEntity?
    suspend fun updateGroup(group: GroupEntity)
    suspend fun deleteGroup(groupId: Int)

    // ==================== Member Management ====================
    suspend fun addMembersToGroup(groupId: Int, userIds: List<Int>)
    suspend fun addMemberToGroup(groupId: Int, userId: Int): BeneficiaryEntity
    suspend fun addMemberByNationalIdOrQr(groupId: Int, nationalIdOrQr: String): BeneficiaryEntity
    suspend fun findUserByNationalIdOrQr(nationalIdOrQr: String): BeneficiaryEntity?
    suspend fun removeMemberFromGroup(groupId: Int, userId: Int)
    suspend fun leaveGroup(userId: Int)
    suspend fun getGroupMembers(groupId: Int): List<BeneficiaryEntity>
    suspend fun getUserGroup(userId: Int): GroupEntity?
    suspend fun isUserInGroup(userId: Int): Boolean

    // ==================== Permissions ====================
    suspend fun setMemberGroupPickupPermission(groupId: Int, userId: Int, canPickup: Boolean)
    suspend fun setMemberDelegatePermissions(groupId: Int, userId: Int, canPickupFor: List<Int>)
    suspend fun canUserPickupForGroup(userId: Int): Boolean
    suspend fun canUserPickupForMember(pickerId: Int, targetUserId: Int): Boolean
    suspend fun getMemberPickupPermissions(groupId: Int, userId: Int): List<Int>

    // ==================== Meal Operations ====================
    suspend fun allocateGroupMeals(groupId: Int, date: String, quantity: Int)
    suspend fun autoAllocateGroupMeals(groupId: Int, date: String): Int
    suspend fun pickupGroupMeal(userId: Int, quantity: Int): GroupMealPickupEntity
    suspend fun pickupMemberMeal(pickerId: Int, forUserId: Int): GroupMealPickupEntity
    suspend fun pickupOwnMeal(userId: Int): GroupMealPickupEntity

    // ==================== Flexible Consumption ====================
    suspend fun consumeOwnMeals(groupId: Int, userId: Int): ConsumptionResult
    suspend fun consumeAllGroupMeals(groupId: Int, collectorId: Int): ConsumptionResult
    suspend fun consumeCustomAmount(groupId: Int, collectorId: Int, quantity: Int): ConsumptionResult

    // ==================== Status & Reporting ====================
    suspend fun getGroupMealStatus(groupId: Int, date: String): GroupMealStatus
    suspend fun getMemberMealStatuses(groupId: Int): List<MemberMealStatus>
    suspend fun getGroupPickupHistory(groupId: Int, date: String): List<GroupMealPickupEntity>

    // ==================== Search Methods ====================
    suspend fun findUserByPhoneNumber(phone: String): BeneficiaryEntity?
    suspend fun findUserById(userId: Int): BeneficiaryEntity?
    suspend fun findUserByNationalId(nationalId: String): BeneficiaryEntity?
}

/**
 * Result of a consumption operation
 */
data class ConsumptionResult(
    val success: Boolean,
    val collectorId: Int,
    val collectorName: String,
    val quantity: Int,
    val consumptionType: String,  // "own", "all", "custom", "selected"
    val membersConsumed: List<Int> = emptyList(),
    val message: String,
    val pickup: GroupMealPickupEntity? = null
)

/**
 * Status of group meals for a specific date
 */
data class GroupMealStatus(
    val totalMeals: Int,
    val collectedMeals: Int,
    val remainingMeals: Int,
    val pickupHistory: List<GroupMealPickupEntity> = emptyList()
)

/**
 * Status of a single member's meals
 */
data class MemberMealStatus(
    val user: BeneficiaryEntity,
    val mealCount: Int,
    val hasCollectedOwnMeal: Boolean,
    val collectedByUserId: Int? = null,
    val collectedByUserName: String? = null,
    val collectedAt: String? = null
)

/**
 * Member data for group consumption sync
 *
 * SPRINT 13B: Added fullCode field
 */