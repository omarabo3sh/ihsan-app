package com.darmasr.charity.data.local.dao

import androidx.room.*
import com.darmasr.charity.model.GroupMealEntity
import com.darmasr.charity.model.GroupMealPickupEntity

@Dao
interface GroupMealDao {

    // ==================== Group Meal Operations ====================

    @Query("SELECT * FROM groupmealentity WHERE groupId = :groupId")
    suspend fun getGroupMeals(groupId: Int): List<GroupMealEntity>?

    @Query("SELECT * FROM groupmealentity WHERE groupId = :groupId AND mealDate = :date")
    suspend fun getGroupMealForDate(groupId: Int, date: String): GroupMealEntity?

    @Query("SELECT * FROM groupmealentity WHERE id = :mealId")
    suspend fun getGroupMealById(mealId: Int): GroupMealEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroupMeal(meal: GroupMealEntity): Long

    @Update
    suspend fun updateGroupMeal(meal: GroupMealEntity)

    @Delete
    suspend fun deleteGroupMeal(meal: GroupMealEntity)

    @Query("DELETE FROM groupmealentity WHERE groupId = :groupId")
    suspend fun deleteAllGroupMeals(groupId: Int)

    @Query("UPDATE groupmealentity SET totalQuantity = :quantity WHERE id = :mealId")
    suspend fun updateGroupMealQuantity(mealId: Int, quantity: Int)

    @Query("UPDATE groupmealentity SET collectedQuantity = collectedQuantity + :quantity WHERE id = :mealId")
    suspend fun updateCollectedQuantity(mealId: Int, quantity: Int)

    // ==================== Pickup Operations ====================

    @Query("SELECT * FROM groupmealpickupentity WHERE groupMealId = :mealId")
    suspend fun getPickupsForMeal(mealId: Int): List<GroupMealPickupEntity>?

    @Query("SELECT * FROM groupmealpickupentity WHERE groupMealId = :mealId AND forUserId = :userId")
    suspend fun getPickupForMember(mealId: Int, userId: Int): GroupMealPickupEntity?

    @Query("SELECT * FROM groupmealpickupentity WHERE groupMealId = :mealId AND collectedByUserId = :userId")
    suspend fun getPickupsByCollector(mealId: Int, userId: Int): List<GroupMealPickupEntity>?

    @Query("SELECT * FROM groupmealpickupentity WHERE id = :pickupId")
    suspend fun getPickupById(pickupId: Int): GroupMealPickupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordPickup(pickup: GroupMealPickupEntity): Long

    @Update
    suspend fun updatePickup(pickup: GroupMealPickupEntity)

    @Delete
    suspend fun deletePickup(pickup: GroupMealPickupEntity)

    @Query("DELETE FROM groupmealpickupentity WHERE groupMealId = :mealId")
    suspend fun deleteAllPickupsForMeal(mealId: Int)

    // ==================== Statistics ====================

    @Query("SELECT SUM(quantity) FROM groupmealpickupentity WHERE groupMealId = :mealId")
    suspend fun getTotalPickedUpForMeal(mealId: Int): Int?

    @Query("SELECT COUNT(*) FROM groupmealpickupentity WHERE groupMealId = :mealId")
    suspend fun getPickupCountForMeal(mealId: Int): Int

    @Query("SELECT COUNT(DISTINCT forUserId) FROM groupmealpickupentity WHERE groupMealId = :mealId AND forUserId IS NOT NULL")
    suspend fun getMembersServedForMeal(mealId: Int): Int

    // ==================== SPRINT 11D - Statistics Queries ====================

    /**
     * Get all group meals for a specific date
     */
    @Query("SELECT * FROM groupmealentity WHERE mealDate = :date")
    suspend fun getTodayGroupMeals(date: String): List<GroupMealEntity>

    /**
     * Get all group meals
     */
    @Query("SELECT * FROM groupmealentity")
    suspend fun getAllGroupMeals(): List<GroupMealEntity>

    /**
     * Count distinct groups served
     */
    @Query("SELECT COUNT(DISTINCT groupId) FROM groupmealentity")
    suspend fun countTotalGroupsServed(): Int

    /**
     * Sum total collected meals from groups
     */
    @Query("SELECT COALESCE(SUM(collectedQuantity), 0) FROM groupmealentity")
    suspend fun sumTotalGroupMeals(): Int

    /**
     * Count distinct groups served for a date
     */
    @Query("SELECT COUNT(DISTINCT groupId) FROM groupmealentity WHERE mealDate = :date")
    suspend fun countGroupsServedForDate(date: String): Int

    /**
     * Sum collected meals for a date
     */
    @Query("SELECT COALESCE(SUM(collectedQuantity), 0) FROM groupmealentity WHERE mealDate = :date")
    suspend fun sumGroupMealsForDate(date: String): Int
}