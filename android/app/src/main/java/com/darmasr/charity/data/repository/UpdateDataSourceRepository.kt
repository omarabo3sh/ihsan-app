package com.darmasr.charity.data.repository

import com.darmasr.charity.model.AttendanceEntity
import com.darmasr.charity.model.BeneficiaryEntity

interface UpdateDataSourceRepository {

    suspend fun getUsers(): List<BeneficiaryEntity>

    suspend fun addUsers(users: List<BeneficiaryEntity>)

    suspend fun updateUsers(users: List<BeneficiaryEntity>)

    suspend fun deleteUser(user: BeneficiaryEntity)

    suspend fun uploadAttendance()

    /**
     * Delete user by fullCode (Column A)
     *
     * Use this when user's code has changed - finds row by OLD fullCode
     * @param fullCode The fullCode to search for (e.g., "DMQ260227")
     * @return Result indicating success or failure
     *
     * SPRINT 13 FIX
     */
    suspend fun deleteUserByFullCode(fullCode: String): Result<Boolean>

    /**
     * Update user in-place by finding row with old fullCode
     *
     * This is the PREFERRED method when changing user codes:
     * - Finds row using oldFullCode
     * - Updates all fields including new fullCode
     * - Atomic operation - no duplicates
     *
     * @param oldFullCode The current fullCode in Sheets (to find the row)
     * @param updatedUser The user with new data (including new fullCode if changed)
     * @return Result indicating success or failure
     *
     * SPRINT 13 FIX
     */
    suspend fun updateUserByOldCode(
        oldFullCode: String,
        updatedUser: BeneficiaryEntity
    ): Result<Boolean>

    /**
     * Update user with code change - handles both Room and Sheets
     *
     * This is a high-level method that:
     * 1. Updates Room database (delete old, insert new)
     * 2. Updates Sheets using updateUserByOldCode (atomic, no duplicates)
     * 3. Updates attendance if needed
     *
     * @param oldFullCode The original fullCode before change
     * @param oldUserId The original numeric ID
     * @param updatedUser The user with all new data
     * @return Result indicating success or failure
     *
     * SPRINT 13 FIX
     */
    suspend fun updateUserWithCodeChange(
        oldFullCode: String,
        oldUserId: Int,
        updatedUser: BeneficiaryEntity
    ): Result<Boolean>


}