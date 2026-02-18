package com.darmasr.charity.data.local.dao

import androidx.room.*
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.model.GroupMemberEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GroupDao {

    // ==================== Group Operations ====================

    @Query("SELECT * FROM groupentity")
    suspend fun loadAllGroups(): List<GroupEntity>?

    /**
     * Flow to observe all groups - UI will automatically update when groups change
     */
    @Query("SELECT * FROM groupentity ORDER BY groupId ASC")
    fun getAllGroupsFlow(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM groupentity WHERE groupId = :groupId")
    suspend fun findGroupById(groupId: Int): GroupEntity?



    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: GroupEntity): Long

    @Update
    suspend fun updateGroup(group: GroupEntity)

    @Delete
    suspend fun deleteGroup(group: GroupEntity)

    @Query("DELETE FROM groupentity WHERE groupId = :groupId")
    suspend fun deleteGroupById(groupId: Int)

    @Query("UPDATE groupentity SET totalMeals = :totalMeals WHERE groupId = :groupId")
    suspend fun updateGroupTotalMeals(groupId: Int, totalMeals: Int)

    // ==================== Group Member Operations ====================

    @Query("SELECT * FROM groupmemberentity WHERE groupId = :groupId AND leftAt IS NULL")
    suspend fun getActiveGroupMembers(groupId: Int): List<GroupMemberEntity>?

    @Query("SELECT * FROM groupmemberentity WHERE groupId = :groupId")
    suspend fun getAllGroupMembers(groupId: Int): List<GroupMemberEntity>?

    @Query("SELECT * FROM groupmemberentity WHERE userId = :userId AND leftAt IS NULL")
    suspend fun getUserActiveGroup(userId: Int): GroupMemberEntity?

    @Query("SELECT * FROM groupmemberentity WHERE groupId = :groupId AND userId = :userId")
    suspend fun getGroupMember(groupId: Int, userId: Int): GroupMemberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addMemberToGroup(member: GroupMemberEntity)

    @Query("UPDATE groupmemberentity SET leftAt = :leftAt WHERE groupId = :groupId AND userId = :userId")
    suspend fun removeMemberFromGroup(groupId: Int, userId: Int, leftAt: String)

    @Query("UPDATE groupmemberentity SET canPickupForGroup = :canPickup WHERE groupId = :groupId AND userId = :userId")
    suspend fun updateMemberGroupPickupPermission(groupId: Int, userId: Int, canPickup: Boolean)

    @Query("UPDATE groupmemberentity SET canPickupForMembers = :memberIds WHERE groupId = :groupId AND userId = :userId")
    suspend fun updateMemberPickupPermissions(groupId: Int, userId: Int, memberIds: String)

    @Delete
    suspend fun deleteMember(member: GroupMemberEntity)

    @Query("DELETE FROM groupmemberentity WHERE groupId = :groupId")
    suspend fun deleteAllMembersFromGroup(groupId: Int)

    // ==================== Counts ====================

    @Query("SELECT COUNT(*) FROM groupmemberentity WHERE groupId = :groupId AND leftAt IS NULL")
    suspend fun getActiveGroupMemberCount(groupId: Int): Int

    @Query("""
    SELECT COALESCE(SUM(b.count), 0) 
    FROM beneficiary_entity b 
    INNER JOIN groupmemberentity gm ON b.odooId = gm.userId 
    WHERE gm.groupId = :groupId AND gm.leftAt IS NULL
""")
    suspend fun getTotalMealsForGroup(groupId: Int): Int
    // ==================== Update User ID ====================

    @Query("UPDATE groupmemberentity SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun updateMemberUserId(oldUserId: Int, newUserId: Int)

    @Query("SELECT * FROM groupmemberentity WHERE userId = :userId")
    suspend fun getMembershipByUserId(userId: Int): GroupMemberEntity?

    @Query("SELECT * FROM branches WHERE UPPER(prefix) = UPPER(:prefix) AND isActive = 1 LIMIT 1")
    suspend fun getBranchByPrefix(prefix: String): BranchEntity?

    // ==================== Search & Branch Filtering ====================

    /**
     * Search groups by name (all branches)
     */
    @Query("SELECT * FROM groupentity WHERE name LIKE '%' || :query || '%' ORDER BY groupId ASC")
    fun searchGroupsByNameFlow(query: String): Flow<List<GroupEntity>>

    /**
     * Get groups that have members in a specific branch.
     * Uses JOIN with beneficiary_entity since GroupEntity has no branchId.
     */
    @Query("""
        SELECT DISTINCT g.* FROM groupentity g
        INNER JOIN beneficiary_entity b ON b.groupId = g.groupId
        WHERE b.branchId = :branchId
        ORDER BY g.groupId ASC
    """)
    fun getGroupsByBranchFlow(branchId: String): Flow<List<GroupEntity>>

    /**
     * Search groups by name within a specific branch.
     */
    @Query("""
        SELECT DISTINCT g.* FROM groupentity g
        INNER JOIN beneficiary_entity b ON b.groupId = g.groupId
        WHERE b.branchId = :branchId
        AND g.name LIKE '%' || :query || '%'
        ORDER BY g.groupId ASC
    """)
    fun searchGroupsByNameAndBranchFlow(query: String, branchId: String): Flow<List<GroupEntity>>
}