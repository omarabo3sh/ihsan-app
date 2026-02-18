package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.BranchDao
import com.darmasr.charity.data.repository.BranchRepository
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.BranchSummary
import com.darmasr.charity.util.CodeParser
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of BranchRepository with Firebase sync and code generation.
 *
 * UPDATED: Added hardDeleteBranch for permanent deletion
 */
@Singleton
class BranchRepositoryImpl @Inject constructor(
    private val branchDao: BranchDao,
    private val beneficiariesListDao: BeneficiariesListDao,
    private val firebaseDatabase: FirebaseDatabase
) : BranchRepository {

    companion object {
        private const val TAG = "BranchRepository"
        private const val BRANCHES_PATH = "branches"
    }

    // ==================== BRANCH QUERIES ====================

    override suspend fun getAllBranches(): List<BranchEntity> {
        return withContext(Dispatchers.IO) {
            try {
                branchDao.getAllActiveBranches()
            } catch (e: Exception) {
                Log.e(TAG, "Error getting branches", e)
                emptyList()
            }
        }
    }

    override fun getAllBranchesFlow(): Flow<List<BranchEntity>> {
        return branchDao.getAllActiveBranchesFlow()
    }

    override suspend fun getBranchById(branchId: String): BranchEntity? {
        return withContext(Dispatchers.IO) {
            try {
                branchDao.getBranchById(branchId)
            } catch (e: Exception) {
                Log.e(TAG, "Error getting branch by ID", e)
                null
            }
        }
    }

    override suspend fun getBranchByPrefix(prefix: String): BranchEntity? {
        return withContext(Dispatchers.IO) {
            try {
                branchDao.getBranchByPrefix(prefix.uppercase())
            } catch (e: Exception) {
                Log.e(TAG, "Error getting branch by prefix", e)
                null
            }
        }
    }

    override suspend fun getBranchSummaries(): List<BranchSummary> {
        return getAllBranches().map { BranchSummary.fromEntity(it) }
    }

    // ==================== CODE GENERATION ====================

    override suspend fun generateNextCode(branchId: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                val branch = branchDao.getBranchById(branchId) ?: return@withContext null

                if (branch.prefix.isBlank()) {
                    Log.e(TAG, "Branch $branchId has no prefix configured")
                    return@withContext null
                }

                // Generate the code
                val fullCode = branch.generateNextFullCode()

                // Increment nextCode in local DB
                val updatedBranch = branch.withIncrementedCode()
                branchDao.updateBranch(updatedBranch)

                // Sync to Firebase
                syncNextCodeToFirebase(branchId, updatedBranch.nextCode)

                Log.d(TAG, "Generated code: $fullCode, next will be: ${updatedBranch.nextCode}")
                fullCode

            } catch (e: Exception) {
                Log.e(TAG, "Error generating code for branch $branchId", e)
                null
            }
        }
    }

    override suspend fun previewNextCode(branchId: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                val branch = branchDao.getBranchById(branchId) ?: return@withContext null
                branch.generateNextFullCode()
            } catch (e: Exception) {
                Log.e(TAG, "Error previewing code", e)
                null
            }
        }
    }

    override suspend fun getNextCodeNumber(branchId: String): Int? {
        return withContext(Dispatchers.IO) {
            try {
                branchDao.getBranchById(branchId)?.nextCode
            } catch (e: Exception) {
                Log.e(TAG, "Error getting nextCode", e)
                null
            }
        }
    }

    override suspend fun setNextCode(branchId: String, nextCode: Int) {
        withContext(Dispatchers.IO) {
            try {
                val branch = branchDao.getBranchById(branchId) ?: return@withContext
                val updated = branch.copy(nextCode = nextCode)
                branchDao.updateBranch(updated)
                syncNextCodeToFirebase(branchId, nextCode)
                Log.d(TAG, "Set nextCode for $branchId to $nextCode")
            } catch (e: Exception) {
                Log.e(TAG, "Error setting nextCode", e)
            }
        }
    }

    // ==================== CODE VALIDATION ====================

    override suspend fun isCodeTaken(fullCode: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                // Check by fullCode field
                val byFullCode = beneficiariesListDao.findByFullCode(fullCode.uppercase())
                if (byFullCode != null) return@withContext true

                // Also check numeric ID for backward compatibility
                val numericPart = CodeParser.extractNumber(fullCode)
                if (numericPart != null) {
                    val byId = beneficiariesListDao.findByOdooId(numericPart)
                    if (byId != null) return@withContext true
                }

                false
            } catch (e: Exception) {
                Log.e(TAG, "Error checking if code is taken", e)
                false
            }
        }
    }

    override suspend fun findBranchByCode(fullCode: String): BranchEntity? {
        return withContext(Dispatchers.IO) {
            try {
                val prefix = CodeParser.extractPrefix(fullCode) ?: return@withContext null
                branchDao.getBranchByPrefix(prefix)
            } catch (e: Exception) {
                Log.e(TAG, "Error finding branch by code", e)
                null
            }
        }
    }

    override suspend fun validateCodeBelongsToBranch(fullCode: String, branchId: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val branch = branchDao.getBranchById(branchId) ?: return@withContext false
                branch.ownsCode(fullCode)
            } catch (e: Exception) {
                Log.e(TAG, "Error validating code ownership", e)
                false
            }
        }
    }

    // ==================== BRANCH CRUD ====================

    override suspend fun createBranch(branch: BranchEntity) {
        withContext(Dispatchers.IO) {
            try {
                branchDao.insertBranch(branch)
                syncBranchToFirebase(branch)
                Log.d(TAG, "Created branch: ${branch.branchId}")
            } catch (e: Exception) {
                Log.e(TAG, "Error creating branch", e)
                throw e
            }
        }
    }

    override suspend fun updateBranch(branch: BranchEntity) {
        withContext(Dispatchers.IO) {
            try {
                branchDao.updateBranch(branch)
                syncBranchToFirebase(branch)
                Log.d(TAG, "Updated branch: ${branch.branchId}")
            } catch (e: Exception) {
                Log.e(TAG, "Error updating branch", e)
                throw e
            }
        }
    }

    /**
     * Soft delete - sets isActive = false
     */
    override suspend fun deleteBranch(branchId: String) {
        withContext(Dispatchers.IO) {
            try {
                val branch = branchDao.getBranchById(branchId) ?: return@withContext
                val deactivated = branch.copy(isActive = false)
                branchDao.updateBranch(deactivated)
                syncBranchToFirebase(deactivated)
                Log.d(TAG, "Soft deleted (deactivated) branch: $branchId")
            } catch (e: Exception) {
                Log.e(TAG, "Error soft deleting branch", e)
                throw e
            }
        }
    }

    /**
     * Hard delete - permanently removes from Room and Firebase
     */
    override suspend fun hardDeleteBranch(branchId: String): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                val branch = branchDao.getBranchById(branchId)
                if (branch == null) {
                    Log.w(TAG, "Branch not found for hard delete: $branchId")
                    return@withContext Result.failure(Exception("Branch not found"))
                }

                Log.d(TAG, "Starting hard delete for branch: ${branch.name} (${branch.branchId})")

                // 1. Delete from Firebase
                try {
                    firebaseDatabase.reference
                        .child(BRANCHES_PATH)
                        .child(branchId)
                        .removeValue()
                        .await()
                    Log.d(TAG, "Deleted branch from Firebase: $branchId")
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to delete branch from Firebase", e)
                    // Continue with local deletion even if Firebase fails
                }

                // 2. Delete from Room
                branchDao.deleteBranchById(branchId)
                Log.d(TAG, "Deleted branch from Room: $branchId")

                Log.d(TAG, "Hard delete completed for branch: $branchId")
                Result.success(Unit)

            } catch (e: Exception) {
                Log.e(TAG, "Error during hard delete of branch $branchId", e)
                Result.failure(e)
            }
        }
    }

    // ==================== FIREBASE SYNC ====================

    override suspend fun syncBranchesFromFirebase() {
        withContext(Dispatchers.IO) {
            try {
                val snapshot = firebaseDatabase.reference
                    .child(BRANCHES_PATH)
                    .get()
                    .await()

                val branches = snapshot.children.mapNotNull { child ->
                    try {
                        val branchId = child.key ?: return@mapNotNull null
                        BranchEntity(
                            branchId = branchId,
                            name = child.child("name").getValue(String::class.java) ?: "",
                            nameAr = child.child("nameAr").getValue(String::class.java),
                            prefix = child.child("prefix").getValue(String::class.java) ?: "",
                            nextCode = child.child("nextCode").getValue(Int::class.java) ?: 1,
                            codeRangeStart = child.child("codeRangeStart").getValue(Int::class.java) ?: 1,
                            codeRangeEnd = child.child("codeRangeEnd").getValue(Int::class.java) ?: 999999,
                            address = child.child("address").getValue(String::class.java),
                            addressAr = child.child("addressAr").getValue(String::class.java),
                            logoUrl = child.child("logoUrl").getValue(String::class.java),  // SPRINT 16: Branch logo
                            isActive = child.child("isActive").getValue(Boolean::class.java) ?: true,
                            createdAt = child.child("createdAt").getValue(Long::class.java) ?: System.currentTimeMillis(),
                            createdBy = child.child("createdBy").getValue(String::class.java),
                            createdByName = child.child("createdByName").getValue(String::class.java),
                            sortOrder = child.child("sortOrder").getValue(Int::class.java) ?: 0
                        )
                    } catch (e: Exception) {
                        Log.e(TAG, "Error parsing branch", e)
                        null
                    }
                }

                if (branches.isNotEmpty()) {
                    branchDao.insertAllBranches(branches)
                    Log.d(TAG, "Synced ${branches.size} branches from Firebase")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing branches from Firebase", e)
            }
        }
    }

    override suspend fun syncBranchToFirebase(branch: BranchEntity) {
        withContext(Dispatchers.IO) {
            try {
                val branchMap = mapOf(
                    "branchId" to branch.branchId,
                    "name" to branch.name,
                    "nameAr" to branch.nameAr,
                    "prefix" to branch.prefix,
                    "nextCode" to branch.nextCode,
                    "codeRangeStart" to branch.codeRangeStart,
                    "codeRangeEnd" to branch.codeRangeEnd,
                    "address" to branch.address,
                    "addressAr" to branch.addressAr,
                    "logoUrl" to branch.logoUrl,  // SPRINT 16: Branch logo
                    "isActive" to branch.isActive,
                    "createdAt" to branch.createdAt,
                    "createdBy" to branch.createdBy,
                    "createdByName" to branch.createdByName,
                    "sortOrder" to branch.sortOrder
                )

                firebaseDatabase.reference
                    .child(BRANCHES_PATH)
                    .child(branch.branchId)
                    .setValue(branchMap)
                    .await()

                Log.d(TAG, "Synced branch ${branch.branchId} to Firebase (logoUrl: ${branch.logoUrl?.take(30) ?: "null"})")
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing branch to Firebase", e)
            }
        }
    }

    private suspend fun syncNextCodeToFirebase(branchId: String, nextCode: Int) {
        try {
            firebaseDatabase.reference
                .child(BRANCHES_PATH)
                .child(branchId)
                .child("nextCode")
                .setValue(nextCode)
                .await()
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing nextCode to Firebase", e)
        }
    }
}