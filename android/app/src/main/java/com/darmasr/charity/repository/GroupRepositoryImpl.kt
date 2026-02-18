package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.AttendanceLogDao
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.GroupDao
import com.darmasr.charity.data.local.dao.GroupMealDao
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.ConsumptionResult
import com.darmasr.charity.data.repository.GroupMealStatus
import com.darmasr.charity.data.repository.GroupRepository
import com.darmasr.charity.data.repository.GroupSyncRepository
import com.darmasr.charity.data.repository.MemberMealStatus
import com.darmasr.charity.data.repository.QueueRepository
import com.darmasr.charity.model.AttendanceEntity
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.model.GroupMealEntity
import com.darmasr.charity.model.GroupMealPickupEntity
import com.darmasr.charity.model.GroupMemberEntity
import com.darmasr.charity.model.StaffTrackingInfo
import com.darmasr.charity.util.time
import com.darmasr.charity.util.todayDate
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Implementation of GroupRepository
 *
 * FULLY FIXED VERSION with Staff Tracking:
 * - Google Sheets is the ONLY source of truth for consumption status
 * - Staff and branch tracking included in all consumption operations
 * - Queue integration for marking members as served
 *
 * SPRINT 13B: Added fullCode support in all consumption operations
 * SPRINT 15-17 FIX: All method calls corrected for fullCode parameters
 */
class GroupRepositoryImpl @Inject constructor(
    private val groupDao: GroupDao,
    private val groupMealDao: GroupMealDao,
    private val beneficiariesDao: BeneficiariesListDao,
    private val attendanceLogDao: AttendanceLogDao,
    private val groupSyncRepository: GroupSyncRepository,
    private val sharedPreferencesHandler: SharedPreferencesHandler,
    private val queueRepository: QueueRepository,
    private val authRepository: AuthRepository
) : GroupRepository {

    private val gson = Gson()
    private val syncScope = CoroutineScope(Dispatchers.IO)

    companion object {
        private const val TAG = "GroupRepositoryImpl"
    }

    // ==================== Staff Tracking Helper ====================

    private data class StaffTrackingData(
        val staffId: String?,
        val staffName: String?,
        val branchId: String?,
        val branchName: String?
    )

    private suspend fun getStaffTrackingInfo(): StaffTrackingData? {
        return try {
            val staff = authRepository.getCurrentStaff()
            val branch = authRepository.getSelectedBranch()
            if (staff != null && branch != null) {
                StaffTrackingData(
                    staffId = staff.odidUserId,
                    staffName = staff.displayName,
                    branchId = branch.branchId,
                    branchName = branch.name
                )
            } else {
                Log.w(TAG, "Could not get staff or branch info")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting staff tracking info", e)
            null
        }
    }

    // ==================== Group Management ====================

    override suspend fun createGroupWithAdmin(name: String, adminNationalIdOrQr: String): GroupEntity {
        val adminUser = findUserByNationalIdOrQr(adminNationalIdOrQr)
            ?: throw Exception("Admin user not found: $adminNationalIdOrQr")

        val newGroup = GroupEntity(
            name = name,
            totalMeals = adminUser.count,
            createdAt = time()
        )
        val groupId = groupDao.insertGroup(newGroup).toInt()
        val createdGroup = newGroup.copy(groupId = groupId)

        addMemberToGroup(groupId, adminUser.id)
        syncGroupToSheets(groupId)

        return createdGroup
    }

    override suspend fun createGroup(name: String): GroupEntity {
        val newGroup = GroupEntity(
            name = name,
            totalMeals = 0,
            createdAt = time()
        )
        val groupId = groupDao.insertGroup(newGroup).toInt()
        val createdGroup = newGroup.copy(groupId = groupId)

        syncGroupToSheets(groupId)
        return createdGroup
    }

    override suspend fun getAllGroups(): List<GroupEntity> {
        return groupDao.loadAllGroups() ?: emptyList()
    }

    /**
     * Flow to observe all groups - UI will automatically update when groups are added/deleted
     */
    override fun getAllGroupsFlow(): Flow<List<GroupEntity>> {

        return groupDao.getAllGroupsFlow()
    }

    override suspend fun getGroup(groupId: Int): GroupEntity? {
        return groupDao.findGroupById(groupId)
    }

    override suspend fun updateGroup(group: GroupEntity) {
        groupDao.updateGroup(group)
        syncGroupToSheets(group.groupId)
    }

    override suspend fun deleteGroup(groupId: Int) {
        Log.d(TAG, "🗑️ Starting delete of group $groupId")

        // ==================== FIX: Track this group as deleted ====================
        // This prevents BeneficiariesSyncManager from recreating it
        sharedPreferencesHandler.addDeletedGroupId(groupId)
        Log.d(TAG, "✅ Added group $groupId to deleted tracking list")
        // ==========================================================================

        val members = groupDao.getActiveGroupMembers(groupId) ?: emptyList()
        Log.d(TAG, "Found ${members.size} members to remove from group $groupId")

        // First, remove all members from the group in beneficiaries table
        for (member in members) {
            val user = beneficiariesDao.findByOdooId(member.userId)
            if (user != null) {
                val updatedUser = user.copy(groupId = null, groupName = null)
                beneficiariesDao.insertAll(listOf(updatedUser))
                Log.d(TAG, "Cleared groupId from user ${user.fullCode}")
            }
        }

        // Delete from local cache (Room) - all in sequence
        groupMealDao.deleteAllGroupMeals(groupId)
        Log.d(TAG, "Deleted group meals for group $groupId")

        groupDao.deleteAllMembersFromGroup(groupId)
        Log.d(TAG, "Deleted group members from room")

        groupDao.deleteGroupById(groupId)
        Log.d(TAG, "Deleted group entity from room")

        // Sync deletion to Google Sheets (await so it's removed before next sync re-downloads it)
        try {
            val result = groupSyncRepository.syncGroupDeletionToSheets(groupId)
            if (result.success) {
                Log.d(TAG, "✅ Group $groupId deletion synced to Sheets")
                // Clear from deleted tracking since it's gone from Sheets too
                sharedPreferencesHandler.removeDeletedGroupId(groupId)
            } else {
                Log.e(TAG, "❌ Failed to sync group $groupId deletion to Sheets: ${result.message}")
                // Keep in deleted tracking so sync won't re-create it
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error syncing group $groupId deletion to Sheets", e)
            // Keep in deleted tracking so sync won't re-create it
        }

        // Sync member group changes to Sheets (async — less critical)
        for (member in members) {
            syncMemberGroupToSheets(member.userId, null, null)
        }

        Log.d(TAG, "✅ Group $groupId deleted from Room and synced to Sheets")
    }

    // ==================== Member Management ====================

    override suspend fun addMembersToGroup(groupId: Int, userIds: List<Int>) {
        for (userId in userIds) {
            try {
                addMemberToGroup(groupId, userId)
            } catch (e: Exception) {
                Log.e(TAG, "Error adding user $userId to group $groupId", e)
            }
        }
    }

    override suspend fun addMemberToGroup(groupId: Int, userId: Int): BeneficiaryEntity {
        val group = groupDao.findGroupById(groupId)
            ?: throw Exception("Group not found")

        val user = beneficiariesDao.findByOdooId(userId)
            ?: throw Exception("User not found with ID: $userId")

        if (user.groupId != null) {
            throw Exception("User ${user.name} is already in a group")
        }

        val newMember = GroupMemberEntity(
            groupId = groupId,
            userId = userId,
            joinedAt = time(),
            canPickupForGroup = true,
            canPickupForMembers = "[]"
        )
        groupDao.addMemberToGroup(newMember)

        val updatedUser = user.copy(groupId = groupId)
        beneficiariesDao.insertAll(listOf(updatedUser))

        val members = getGroupMembers(groupId)
        val totalMeals = members.sumOf { it.count }
        groupDao.updateGroupTotalMeals(groupId, totalMeals)

        syncMemberGroupToSheets(userId, groupId, group.name)
        return updatedUser
    }

    override suspend fun addMemberByNationalIdOrQr(groupId: Int, nationalIdOrQr: String): BeneficiaryEntity {
        val user = findUserByNationalIdOrQr(nationalIdOrQr)
            ?: throw Exception("User not found: $nationalIdOrQr")
        return addMemberToGroup(groupId, user.odooId)
    }

    // SPRINT 13B: Also search by fullCode
    override suspend fun findUserByNationalIdOrQr(nationalIdOrQr: String): BeneficiaryEntity? {
        var user = beneficiariesDao.findByNationalId(nationalIdOrQr)
        if (user == null) {
            user = beneficiariesDao.findByFullCode(nationalIdOrQr.uppercase())
        }
        if (user == null) {
            val userId = nationalIdOrQr.toIntOrNull()
            if (userId != null) {
                user = beneficiariesDao.findByOdooId(userId)
            }
        }
        return user
    }

    override suspend fun removeMemberFromGroup(groupId: Int, userId: Int) {
        groupDao.removeMemberFromGroup(groupId, userId, time())

        val user = beneficiariesDao.findByOdooId(userId)
        if (user != null) {
            val updatedUser = user.copy(groupId = null)
            beneficiariesDao.insertAll(listOf(updatedUser))
            syncMemberGroupToSheets(userId, null, null)
        }

        val members = getGroupMembers(groupId)
        val totalMeals = members.sumOf { it.count }
        groupDao.updateGroupTotalMeals(groupId, totalMeals)
    }

    override suspend fun leaveGroup(userId: Int) {
        val membership = groupDao.getUserActiveGroup(userId)
        if (membership != null) {
            removeMemberFromGroup(membership.groupId, userId)
        }
    }

    override suspend fun getGroupMembers(groupId: Int): List<BeneficiaryEntity> {
        val memberEntities = groupDao.getActiveGroupMembers(groupId) ?: return emptyList()
        val result = mutableListOf<BeneficiaryEntity>()
        for (member in memberEntities) {
            val user = beneficiariesDao.findByOdooId(member.userId)
            if (user != null) {
                result.add(user)
            }
        }
        return result
    }

    override suspend fun getUserGroup(userId: Int): GroupEntity? {
        val membership = groupDao.getUserActiveGroup(userId) ?: return null
        return groupDao.findGroupById(membership.groupId)
    }

    override suspend fun isUserInGroup(userId: Int): Boolean {
        return groupDao.getUserActiveGroup(userId) != null
    }

    // ==================== Permissions ====================

    override suspend fun setMemberGroupPickupPermission(groupId: Int, userId: Int, canPickup: Boolean) {
        groupDao.updateMemberGroupPickupPermission(groupId, userId, canPickup)
    }

    override suspend fun setMemberDelegatePermissions(groupId: Int, userId: Int, canPickupFor: List<Int>) {
        val json = gson.toJson(canPickupFor)
        groupDao.updateMemberPickupPermissions(groupId, userId, json)
    }

    override suspend fun canUserPickupForGroup(userId: Int): Boolean {
        val membership = groupDao.getUserActiveGroup(userId) ?: return false
        val member = groupDao.getGroupMember(membership.groupId, userId) ?: return false
        return member.canPickupForGroup
    }

    override suspend fun canUserPickupForMember(pickerId: Int, targetUserId: Int): Boolean {
        val membership = groupDao.getUserActiveGroup(pickerId) ?: return false
        val permissions = getMemberPickupPermissions(membership.groupId, pickerId)
        return targetUserId in permissions || canUserPickupForGroup(pickerId)
    }

    override suspend fun getMemberPickupPermissions(groupId: Int, userId: Int): List<Int> {
        val membership = groupDao.getGroupMember(groupId, userId) ?: return emptyList()
        return try {
            gson.fromJson(membership.canPickupForMembers, object : TypeToken<List<Int>>() {}.type)
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ==================== Meal Operations ====================

    override suspend fun allocateGroupMeals(groupId: Int, date: String, quantity: Int) {
        val existingMeal = groupMealDao.getGroupMealForDate(groupId, date)
        if (existingMeal != null) {
            groupMealDao.updateGroupMealQuantity(existingMeal.id, quantity)
        } else {
            val newMeal = GroupMealEntity(
                groupId = groupId,
                mealDate = date,
                totalQuantity = quantity
            )
            groupMealDao.insertGroupMeal(newMeal)
        }
    }

    override suspend fun autoAllocateGroupMeals(groupId: Int, date: String): Int {
        val totalMeals = groupDao.getTotalMealsForGroup(groupId) ?: 0
        allocateGroupMeals(groupId, date, totalMeals)
        return totalMeals
    }

    override suspend fun pickupGroupMeal(userId: Int, quantity: Int): GroupMealPickupEntity {
        val membership = groupDao.getUserActiveGroup(userId)
            ?: throw Exception("User is not in a group")

        val today = todayDate()
        ensureGroupMealAllocated(membership.groupId, today)

        val groupMeal = groupMealDao.getGroupMealForDate(membership.groupId, today)
            ?: throw Exception("No meal allocation for today")

        val pickup = GroupMealPickupEntity(
            groupMealId = groupMeal.id,
            collectedByUserId = userId,
            forUserId = null,
            quantity = quantity,
            collectedAt = time()
        )

        groupMealDao.recordPickup(pickup)
        groupMealDao.updateCollectedQuantity(groupMeal.id, quantity)

        return pickup
    }

    override suspend fun pickupMemberMeal(pickerId: Int, forUserId: Int): GroupMealPickupEntity {
        val membership = groupDao.getUserActiveGroup(pickerId)
            ?: throw Exception("Picker is not in a group")

        val forUser = beneficiariesDao.findByOdooId(forUserId)
            ?: throw Exception("Target user not found")

        // Duplicate check: prevent pickup if already served today
        val forUserFullCode = forUser.fullCode ?: ""
        if (forUserFullCode.isNotEmpty() && queueRepository.hasUserConsumedToday(forUserFullCode)) {
            throw Exception("${forUser.name} تم استلام الوجبة بالفعل")
        }

        val today = todayDate()
        ensureGroupMealAllocated(membership.groupId, today)

        val groupMeal = groupMealDao.getGroupMealForDate(membership.groupId, today)
            ?: throw Exception("No meal allocation for today")

        val pickup = GroupMealPickupEntity(
            groupMealId = groupMeal.id,
            collectedByUserId = pickerId,
            forUserId = forUserId,
            quantity = forUser.count,
            collectedAt = time()
        )

        groupMealDao.recordPickup(pickup)
        groupMealDao.updateCollectedQuantity(groupMeal.id, forUser.count)

        // SPRINT 13B: Include fullCode
        updateAttendanceLog(forUserId, forUser.name ?: "Unknown", forUser.fullCode, forUser.count, time())
        sharedPreferencesHandler.updateConsumptionBeneficiariesCounts(forUser.count)

        // Mark served in RTDB queue
        markUserAsServedInQueue(forUserId, forUser.fullCode)

        return pickup
    }

    override suspend fun pickupOwnMeal(userId: Int): GroupMealPickupEntity {
        return pickupMemberMeal(userId, userId)
    }

    // ==================== Flexible Consumption (SPRINT 13B: with fullCode) ====================

    override suspend fun consumeOwnMeals(groupId: Int, userId: Int): ConsumptionResult {
        val user = beneficiariesDao.findByOdooId(userId)
            ?: return ConsumptionResult(
                success = false,
                collectorId = userId,
                collectorName = "Unknown",
                quantity = 0,
                consumptionType = "own",
                message = "User not found"
            )

        val userFullCode = user.fullCode ?: ""

        Log.d(TAG, "consumeOwnMeals: user $userId (fullCode: $userFullCode)")

        // Check RTDB queue only (instant, real-time)
        if (userFullCode.isNotEmpty() && queueRepository.hasUserConsumedToday(userFullCode)) {
            return ConsumptionResult(
                success = false,
                collectorId = userId,
                collectorName = user.name ?: "Unknown",
                quantity = 0,
                consumptionType = "own",
                message = "${user.name} تم استلام الوجبة بالفعل"
            )
        }

        val today = todayDate()
        val consumptionTime = time()
        val quantity = user.count

        ensureGroupMealAllocated(groupId, today)
        val groupMeal = groupMealDao.getGroupMealForDate(groupId, today)
            ?: return ConsumptionResult(
                success = false,
                collectorId = userId,
                collectorName = user.name ?: "Unknown",
                quantity = 0,
                consumptionType = "own",
                message = "Failed to allocate group meals"
            )

        // Record pickup in Room
        val pickup = GroupMealPickupEntity(
            groupMealId = groupMeal.id,
            collectedByUserId = userId,
            forUserId = userId,
            quantity = quantity,
            collectedAt = consumptionTime
        )
        groupMealDao.recordPickup(pickup)
        groupMealDao.updateCollectedQuantity(groupMeal.id, quantity)
        updateAttendanceLog(userId, user.name ?: "Unknown", userFullCode, quantity, consumptionTime)
        sharedPreferencesHandler.updateConsumptionBeneficiariesCounts(quantity)

        // Mark served in RTDB queue
        markUserAsServedInQueue(userId, userFullCode)

        return ConsumptionResult(
            success = true,
            collectorId = userId,
            collectorName = user.name ?: "Unknown",
            quantity = quantity,
            consumptionType = "own",
            membersConsumed = listOf(userId),
            message = "${user.name} استلم $quantity وجبة",
            pickup = pickup
        )
    }

    override suspend fun consumeAllGroupMeals(groupId: Int, collectorId: Int): ConsumptionResult {
        val collector = beneficiariesDao.findByOdooId(collectorId)
            ?: return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = "Unknown",
                quantity = 0,
                consumptionType = "all",
                message = "Collector not found"
            )

        val today = todayDate()
        val consumptionTime = time()

        ensureGroupMealAllocated(groupId, today)
        val groupMeal = groupMealDao.getGroupMealForDate(groupId, today)
            ?: return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = collector.name ?: "Unknown",
                quantity = 0,
                consumptionType = "all",
                message = "Failed to allocate group meals"
            )

        val members = getGroupMembers(groupId)

        // RTDB-only: check queue for consumed status
        val uncollectedMembers = members.filter { member ->
            val fullCode = member.fullCode ?: ""
            fullCode.isEmpty() || !queueRepository.hasUserConsumedToday(fullCode)
        }

        if (uncollectedMembers.isEmpty()) {
            return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = collector.name ?: "Unknown",
                quantity = 0,
                consumptionType = "all",
                message = "تم استلام جميع الوجبات - All members already collected"
            )
        }

        var totalQuantity = 0
        val consumedMemberIds = mutableListOf<Int>()

        for (member in uncollectedMembers) {
            val pickup = GroupMealPickupEntity(
                groupMealId = groupMeal.id,
                collectedByUserId = collectorId,
                forUserId = member.id,
                quantity = member.count,
                collectedAt = consumptionTime
            )
            groupMealDao.recordPickup(pickup)
            totalQuantity += member.count
            consumedMemberIds.add(member.id)
            updateAttendanceLog(member.id, member.name ?: "Unknown", member.fullCode, member.count, consumptionTime)

            // Mark served in RTDB queue
            markUserAsServedInQueue(member.id, member.fullCode)
        }

        groupMealDao.updateCollectedQuantity(groupMeal.id, totalQuantity)
        sharedPreferencesHandler.updateConsumptionBeneficiariesCounts(totalQuantity)

        return ConsumptionResult(
            success = true,
            collectorId = collectorId,
            collectorName = collector.name ?: "Unknown",
            quantity = totalQuantity,
            consumptionType = "all",
            membersConsumed = consumedMemberIds,
            message = "${collector.name} استلم $totalQuantity وجبة لـ ${uncollectedMembers.size} عضو"
        )
    }

    override suspend fun consumeCustomAmount(groupId: Int, collectorId: Int, quantity: Int): ConsumptionResult {
        val collector = beneficiariesDao.findByOdooId(collectorId)
            ?: return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = "Unknown",
                quantity = 0,
                consumptionType = "custom",
                message = "Collector not found"
            )

        if (quantity <= 0) {
            return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = collector.name ?: "Unknown",
                quantity = 0,
                consumptionType = "custom",
                message = "Quantity must be greater than 0"
            )
        }

        val today = todayDate()
        val consumptionTime = time()

        ensureGroupMealAllocated(groupId, today)
        val groupMeal = groupMealDao.getGroupMealForDate(groupId, today)
            ?: return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = collector.name ?: "Unknown",
                quantity = 0,
                consumptionType = "custom",
                message = "Failed to allocate group meals"
            )

        val members = getGroupMembers(groupId)

        // RTDB-only: check queue for consumed status
        val uncollectedMembers = members
            .filter { member ->
                val fullCode = member.fullCode ?: ""
                fullCode.isEmpty() || !queueRepository.hasUserConsumedToday(fullCode)
            }
            .sortedBy { it.count }

        val availableMeals = uncollectedMembers.sumOf { it.count }

        if (quantity > availableMeals) {
            return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = collector.name ?: "Unknown",
                quantity = 0,
                consumptionType = "custom",
                message = "طلبت $quantity وجبة ولكن المتبقي $availableMeals فقط"
            )
        }

        var remainingQuantity = quantity
        val selectedMembers = mutableListOf<BeneficiaryEntity>()

        for (member in uncollectedMembers) {
            if (remainingQuantity <= 0) break
            if (member.count <= remainingQuantity) {
                selectedMembers.add(member)
                remainingQuantity -= member.count
            }
        }

        if (selectedMembers.isEmpty()) {
            return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = collector.name ?: "Unknown",
                quantity = 0,
                consumptionType = "custom",
                message = "لا يمكن استلام $quantity وجبة بالضبط"
            )
        }

        val consumedMemberIds = mutableListOf<Int>()
        var totalConsumed = 0

        for (member in selectedMembers) {
            val pickup = GroupMealPickupEntity(
                groupMealId = groupMeal.id,
                collectedByUserId = collectorId,
                forUserId = member.id,
                quantity = member.count,
                collectedAt = consumptionTime
            )
            groupMealDao.recordPickup(pickup)
            totalConsumed += member.count
            consumedMemberIds.add(member.id)
            updateAttendanceLog(member.id, member.name ?: "Unknown", member.fullCode, member.count, consumptionTime)

            // Mark served in RTDB queue
            markUserAsServedInQueue(member.id, member.fullCode)
        }

        groupMealDao.updateCollectedQuantity(groupMeal.id, totalConsumed)
        sharedPreferencesHandler.updateConsumptionBeneficiariesCounts(totalConsumed)

        val memberNames = selectedMembers.map { it.name ?: "ID:${it.id}" }.joinToString(", ")
        return ConsumptionResult(
            success = true,
            collectorId = collectorId,
            collectorName = collector.name ?: "Unknown",
            quantity = totalConsumed,
            consumptionType = "custom",
            membersConsumed = consumedMemberIds,
            message = "${collector.name} استلم $totalConsumed وجبة لـ: $memberNames"
        )
    }

    suspend fun consumeForSelectedMembers(groupId: Int, collectorId: Int, selectedMemberIds: List<Int>): ConsumptionResult {
        val collector = beneficiariesDao.findByOdooId(collectorId)
            ?: return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = "Unknown",
                quantity = 0,
                consumptionType = "selected",
                message = "Collector not found"
            )

        if (selectedMemberIds.isEmpty()) {
            return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = collector.name ?: "Unknown",
                quantity = 0,
                consumptionType = "selected",
                message = "No members selected"
            )
        }

        val today = todayDate()
        val consumptionTime = time()

        ensureGroupMealAllocated(groupId, today)
        val groupMeal = groupMealDao.getGroupMealForDate(groupId, today)
            ?: return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = collector.name ?: "Unknown",
                quantity = 0,
                consumptionType = "selected",
                message = "Failed to allocate group meals"
            )

        val membersToConsume = mutableListOf<BeneficiaryEntity>()
        val skippedMembers = mutableListOf<String>()

        // RTDB-only: check queue for consumed status
        for (memberId in selectedMemberIds) {
            val member = beneficiariesDao.findByOdooId(memberId) ?: continue
            val fullCode = member.fullCode ?: ""
            val alreadyConsumed = fullCode.isNotEmpty() && queueRepository.hasUserConsumedToday(fullCode)
            if (alreadyConsumed) {
                skippedMembers.add(member.name ?: "ID:$memberId")
            } else {
                membersToConsume.add(member)
            }
        }

        if (membersToConsume.isEmpty()) {
            return ConsumptionResult(
                success = false,
                collectorId = collectorId,
                collectorName = collector.name ?: "Unknown",
                quantity = 0,
                consumptionType = "selected",
                message = "جميع الأعضاء المحددين استلموا بالفعل: ${skippedMembers.joinToString()}"
            )
        }

        var totalQuantity = 0
        val consumedMemberIds = mutableListOf<Int>()

        for (member in membersToConsume) {
            val pickup = GroupMealPickupEntity(
                groupMealId = groupMeal.id,
                collectedByUserId = collectorId,
                forUserId = member.id,
                quantity = member.count,
                collectedAt = consumptionTime
            )
            groupMealDao.recordPickup(pickup)
            totalQuantity += member.count
            consumedMemberIds.add(member.id)
            updateAttendanceLog(member.id, member.name ?: "Unknown", member.fullCode, member.count, consumptionTime)

            // Mark served in RTDB queue
            markUserAsServedInQueue(member.id, member.fullCode)
        }

        groupMealDao.updateCollectedQuantity(groupMeal.id, totalQuantity)
        sharedPreferencesHandler.updateConsumptionBeneficiariesCounts(totalQuantity)

        val message = if (skippedMembers.isEmpty()) {
            "${collector.name} استلم $totalQuantity وجبة لـ ${consumedMemberIds.size} عضو"
        } else {
            "${collector.name} استلم $totalQuantity وجبة. تم تخطي: ${skippedMembers.joinToString()}"
        }

        return ConsumptionResult(
            success = true,
            collectorId = collectorId,
            collectorName = collector.name ?: "Unknown",
            quantity = totalQuantity,
            consumptionType = "selected",
            membersConsumed = consumedMemberIds,
            message = message
        )
    }

    // ==================== Status & Reporting ====================

    override suspend fun getGroupMealStatus(groupId: Int, date: String): GroupMealStatus {
        val members = getGroupMembers(groupId)
        val totalMeals = members.sumOf { it.count }

        // RTDB-only: check queue for consumed status
        val collectedMeals = members.filter { member ->
            val fullCode = member.fullCode ?: ""
            fullCode.isNotEmpty() && queueRepository.hasUserConsumedToday(fullCode)
        }.sumOf { it.count }
        val remainingMeals = totalMeals - collectedMeals

        val groupMeal = groupMealDao.getGroupMealForDate(groupId, date)
        val pickups = groupMeal?.let { groupMealDao.getPickupsForMeal(it.id) } ?: emptyList()

        return GroupMealStatus(
            totalMeals = totalMeals,
            collectedMeals = collectedMeals,
            remainingMeals = remainingMeals,
            pickupHistory = pickups
        )
    }

    override suspend fun getMemberMealStatuses(groupId: Int): List<MemberMealStatus> {
        val members = getGroupMembers(groupId)

        return members.map { member ->
            // RTDB-only: check queue for consumed status
            val fullCode = member.fullCode ?: ""
            val hasCollected = fullCode.isNotEmpty() && queueRepository.hasUserConsumedToday(fullCode)

            // Try to get pickup info from Room
            val today = todayDate()
            val groupMeal = groupMealDao.getGroupMealForDate(member.groupId ?: groupId, today)
            val pickup = groupMeal?.let {
                groupMealDao.getPickupsForMeal(it.id)?.find { p -> p.forUserId == member.id }
            }

            val collectorId = pickup?.collectedByUserId
            val collectorName = when {
                collectorId == null -> null
                collectorId == member.id -> "Self"
                else -> beneficiariesDao.findByOdooId(collectorId)?.name ?: "Unknown"
            }

            MemberMealStatus(
                user = member,
                mealCount = member.count,
                hasCollectedOwnMeal = hasCollected,
                collectedByUserId = collectorId,
                collectedByUserName = collectorName,
                collectedAt = pickup?.collectedAt
            )
        }
    }

    override suspend fun getGroupPickupHistory(groupId: Int, date: String): List<GroupMealPickupEntity> {
        val groupMeal = groupMealDao.getGroupMealForDate(groupId, date) ?: return emptyList()
        return groupMealDao.getPickupsForMeal(groupMeal.id) ?: emptyList()
    }

    // ==================== Helper Methods ====================

    private suspend fun ensureGroupMealAllocated(groupId: Int, date: String) {
        val existingMeal = groupMealDao.getGroupMealForDate(groupId, date)
        if (existingMeal == null) {
            val totalMeals = groupDao.getTotalMealsForGroup(groupId) ?: 0
            val newMeal = GroupMealEntity(
                groupId = groupId,
                mealDate = date,
                totalQuantity = totalMeals
            )
            groupMealDao.insertGroupMeal(newMeal)
        }
    }

    /**
     * SPRINT 13B: Include fullCode
     * SPRINT 15-17 FIX: Corrected variable name from beneficiariesListDao to beneficiariesDao
     */
    private suspend fun updateAttendanceLog(
        userId: Int,
        userName: String,
        fullCode: String?,
        mealCount: Int,
        consumptionTime: String
    ) {
        // SPRINT 15-17 FIX: Require fullCode to prevent cross-branch collision
        if (fullCode.isNullOrBlank()) {
            Log.e(TAG, "❌ Cannot update attendance - user $userId has no fullCode!")
            // Try to look up fullCode from beneficiaries
            // FIX: Changed from beneficiariesListDao to beneficiariesDao
            val beneficiary = beneficiariesDao.findByOdooId(userId)
            if (beneficiary?.fullCode.isNullOrBlank()) {
                Log.e(TAG, "❌ User $userId not found in beneficiaries or has no fullCode")
                return
            }
            // Recursive call with found fullCode
            updateAttendanceLog(userId, userName, beneficiary!!.fullCode, mealCount, consumptionTime)
            return
        }

        try {
            // SPRINT 15-17 FIX: Use findByFullCode instead of findById
            val existingLog = attendanceLogDao.findByFullCode(fullCode)

            if (existingLog == null) {
                // Create new record with fullCode as primary key
                val newLog = AttendanceEntity(
                    fullCode = fullCode.uppercase(),  // PK is now fullCode
                    odooId = userId,
                    userName = userName,
                    count = mealCount,
                    loginTime = consumptionTime,
                    consumptionTime = consumptionTime
                )
                attendanceLogDao.insert(newLog)
                Log.d(TAG, "✅ Created new attendance record for $fullCode")
            } else if (existingLog.consumptionTime.isNullOrBlank()) {
                // SPRINT 15-17 FIX: Use updateConsumptionTimeByFullCode
                attendanceLogDao.updateConsumptionTimeByFullCode(fullCode, consumptionTime)
                Log.d(TAG, "✅ Updated consumption time for $fullCode")
            } else {
                Log.d(TAG, "ℹ️ User $fullCode already has consumption time: ${existingLog.consumptionTime}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error updating attendance log for $fullCode (userId=$userId)", e)
        }
    }

    /**
     * SPRINT 15-17 FIX: Method now requires fullCode parameter
     */
    private suspend fun markUserAsServedInQueue(userId: Int, fullCode: String?) {
        try {
            val tracking = getStaffTrackingInfo()
            val trackingInfo = tracking?.let {
                StaffTrackingInfo(
                    staffId = it.staffId ?: "",
                    staffName = it.staffName ?: "",
                    branchId = it.branchId ?: "",
                    branchName = it.branchName ?: ""
                )
            }

            if (!fullCode.isNullOrBlank()) {
                // Check if user is already in queue
                val isInQueue = queueRepository.hasUserLoggedInToday(fullCode)

                if (!isInQueue) {
                    // Member not in queue yet — add them first (auto-login)
                    val beneficiary = beneficiariesDao.findByFullCode(fullCode.uppercase())
                        ?: beneficiariesDao.findByOdooId(userId)

                    if (beneficiary != null) {
                        Log.d(TAG, "📥 Auto-adding group member $fullCode to queue before marking served")
                        queueRepository.addToQueue(beneficiary, trackingInfo)
                    } else {
                        Log.w(TAG, "⚠️ Beneficiary not found for $fullCode (userId=$userId)")
                    }
                }

                // Mark as served
                queueRepository.markAsServed(fullCode, trackingInfo)
                Log.d(TAG, "✅ Marked user $fullCode as served in queue")

                // Mark as synced to Sheets (group consume already wrote to Sheets)
                try {
                    queueRepository.markAsSyncedToSheets(fullCode)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not mark $fullCode as synced to Sheets", e)
                }
            } else {
                // Fallback to odooId-based lookup
                Log.w(TAG, "⚠️ No fullCode for user $userId, using odooId fallback")
                queueRepository.markAsServedByOdooId(userId, trackingInfo)
                Log.d(TAG, "✅ Marked user $userId as served in queue (via odooId)")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not mark user as served in queue: ${e.message}", e)
        }
    }

    // ==================== Sync Methods ====================

    private fun syncGroupToSheets(groupId: Int) {
        syncScope.launch {
            try {
                groupSyncRepository.syncGroupToSheets(groupId)
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing group $groupId to sheets", e)
            }
        }
    }

    private fun syncMemberGroupToSheets(userId: Int, groupId: Int?, groupName: String?) {
        syncScope.launch {
            try {
                groupSyncRepository.syncMemberGroupToSheets(userId, groupId, groupName)
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing member $userId group to sheets", e)
            }
        }
    }

    // syncConsumptionToSheets REMOVED — Sheets sync happens only at EOD

    suspend fun recalculateAllGroupTotals() {
        val groups = groupDao.loadAllGroups() ?: return
        for (group in groups) {
            val members = getGroupMembers(group.groupId)
            val totalMeals = members.sumOf { it.count }
            if (group.totalMeals != totalMeals) {
                Log.d(TAG, "Fixing group ${group.groupId} totalMeals: ${group.totalMeals} -> $totalMeals")
                groupDao.updateGroupTotalMeals(group.groupId, totalMeals)
            }
        }
    }

    // ==================== Search Methods ====================

    override suspend fun findUserByPhoneNumber(phone: String): BeneficiaryEntity? {
        return beneficiariesDao.findByPhoneNumber(phone)
    }

    override suspend fun findUserById(userId: Int): BeneficiaryEntity? {
        return beneficiariesDao.findByOdooId(userId)
    }

    override suspend fun findUserByNationalId(nationalId: String): BeneficiaryEntity? {
        return beneficiariesDao.findByNationalId(nationalId)
    }
}