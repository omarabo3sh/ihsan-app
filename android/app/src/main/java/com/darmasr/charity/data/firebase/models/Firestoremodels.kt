package com.darmasr.charity.data.firebase.models

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

/**
 * Firestore model for Guest records
 */
data class FirestoreGuest(
    @DocumentId
    val documentId: String = "",

    @PropertyName("guestId")
    val guestId: Int = 0,

    @PropertyName("name")
    val name: String = "",

    @PropertyName("phoneNumber")
    val phoneNumber: String? = null,

    @PropertyName("mealCount")
    val mealCount: Int = 1,

    @PropertyName("date")
    val date: String = "",

    @PropertyName("servedAt")
    val servedAt: String = "",

    @PropertyName("staffId")
    val staffId: String? = null,

    @PropertyName("staffName")
    val staffName: String? = null,

    @PropertyName("branchId")
    val branchId: String? = null,

    @PropertyName("branchName")
    val branchName: String? = null,

    @ServerTimestamp
    @PropertyName("createdAt")
    val createdAt: Timestamp? = null,

    // Firestore stores as "syncedToSheets" — single field, no conflict
    @PropertyName("syncedToSheets")
    val syncedToSheets: Boolean = false
) {
    // No-arg constructor for Firestore
    constructor() : this(documentId = "")

    companion object {
        fun fromEntity(entity: com.darmasr.charity.model.GuestEntity): FirestoreGuest {
            return FirestoreGuest(
                documentId = "${entity.date}_${entity.guestId}",
                guestId = entity.guestId,
                name = entity.name,
                phoneNumber = entity.phoneNumber,
                mealCount = entity.mealCount,
                date = entity.date,
                servedAt = entity.servedAt,
                staffId = entity.staffId,
                staffName = entity.staffName,
                branchId = entity.branchId,
                branchName = entity.branchName,
                syncedToSheets = entity.isSyncedToSheets
            )
        }
    }

    fun toEntity(): com.darmasr.charity.model.GuestEntity {
        return com.darmasr.charity.model.GuestEntity(
            guestId = guestId,
            name = name,
            phoneNumber = phoneNumber,
            mealCount = mealCount,
            date = date,
            servedAt = servedAt,
            staffId = staffId,
            staffName = staffName,
            branchId = branchId,
            branchName = branchName,
            isSyncedToSheets = syncedToSheets
        )
    }
}

/**
 * Firestore model for Consumption records
 *
 * SPRINT 15-17 UPDATE: documentId is now {date}_{fullCode} instead of {date}_{odooId}
 */
data class FirestoreConsumption(
    @DocumentId
    val documentId: String = "",

    @PropertyName("odooId")
    val odooId: Int = 0,

    @PropertyName("odooName")
    val odooName: String = "",

    @PropertyName("fullCode")
    val fullCode: String = "",  // SPRINT 15-17: Added fullCode

    @PropertyName("mealCount")
    val mealCount: Int = 0,

    @PropertyName("date")
    val date: String = "",

    @PropertyName("consumedAt")
    val consumedAt: String = "",

    @PropertyName("collectedById")
    val collectedById: Int = 0,

    @PropertyName("collectedByName")
    val collectedByName: String = "",

    @PropertyName("staffId")
    val staffId: String? = null,

    @PropertyName("staffName")
    val staffName: String? = null,

    @PropertyName("branchId")
    val branchId: String? = null,

    @PropertyName("branchName")
    val branchName: String? = null,

    @PropertyName("groupId")
    val groupId: String? = null,

    @PropertyName("groupName")
    val groupName: String? = null,

    @PropertyName("isGroupConsumption")
    val isGroupConsumption: Boolean = false,

    @ServerTimestamp
    @PropertyName("createdAt")
    val createdAt: Timestamp? = null,

    @PropertyName("isSyncedToSheets")
    val isSyncedToSheets: Boolean = false
) {
    constructor() : this(documentId = "")
}

/**
 * Firestore model for Attendance/Login records
 *
 * SPRINT 15-17 UPDATE: documentId is now {date}_{fullCode} instead of {date}_{odooId}
 */
data class FirestoreAttendance(
    @DocumentId
    val documentId: String = "",

    @PropertyName("odooId")
    val odooId: Int = 0,

    @PropertyName("odooName")
    val odooName: String = "",

    @PropertyName("fullCode")
    val fullCode: String = "",  // SPRINT 15-17: Added fullCode

    @PropertyName("date")
    val date: String = "",

    @PropertyName("loginTime")
    val loginTime: String = "",

    @PropertyName("mealCount")
    val mealCount: Int = 0,

    @PropertyName("staffId")
    val staffId: String? = null,

    @PropertyName("staffName")
    val staffName: String? = null,

    @PropertyName("branchId")
    val branchId: String? = null,

    @PropertyName("branchName")
    val branchName: String? = null,

    @PropertyName("status")
    val status: String = "waiting", // waiting, served, absent

    @PropertyName("servedAt")
    val servedAt: String? = null,

    @PropertyName("servedByStaffId")
    val servedByStaffId: String? = null,

    @PropertyName("servedByStaffName")
    val servedByStaffName: String? = null,

    @ServerTimestamp
    @PropertyName("createdAt")
    val createdAt: Timestamp? = null,

    @PropertyName("isSyncedToSheets")
    val isSyncedToSheets: Boolean = false
) {
    constructor() : this(documentId = "")
}

/**
 * Firestore model for Groups
 */
data class FirestoreGroup(
    @DocumentId
    val documentId: String = "",

    @PropertyName("groupId")
    val groupId: String = "",

    @PropertyName("groupName")
    val groupName: String = "",

    @PropertyName("headId")
    val headId: Int = 0,

    @PropertyName("headName")
    val headName: String = "",

    @PropertyName("totalMembers")
    val totalMembers: Int = 0,

    @PropertyName("totalMeals")
    val totalMeals: Int = 0,

    @PropertyName("branchId")
    val branchId: String? = null,

    @PropertyName("isActive")
    val isActive: Boolean = true,

    @ServerTimestamp
    @PropertyName("createdAt")
    val createdAt: Timestamp? = null,

    @PropertyName("updatedAt")
    val updatedAt: Timestamp? = null
) {
    constructor() : this(documentId = "")
}

/**
 * Firestore model for Group Members
 */
data class FirestoreGroupMember(
    @DocumentId
    val documentId: String = "", // odooId as string

    @PropertyName("odooId")
    val odooId: Int = 0,

    @PropertyName("odooName")
    val odooName: String = "",

    @PropertyName("groupId")
    val groupId: String = "",

    @PropertyName("groupName")
    val groupName: String = "",

    @PropertyName("mealCount")
    val mealCount: Int = 0,

    @PropertyName("isHead")
    val isHead: Boolean = false,

    @PropertyName("canCollect")
    val canCollect: Boolean = false,

    @PropertyName("joinedAt")
    val joinedAt: Timestamp? = null,

    @PropertyName("updatedAt")
    val updatedAt: Timestamp? = null
) {
    constructor() : this(documentId = "")
}

/**
 * Firestore model for Beneficiaries
 *
 * SPRINT 15-17 UPDATE: documentId is now fullCode instead of odooId
 */
data class FirestoreBeneficiary(
    @DocumentId
    val documentId: String = "",  // Now fullCode (e.g., "DMQ261170")

    @PropertyName("fullCode")
    val fullCode: String = "",     // Full code with prefix

    @PropertyName("odooId")
    val odooId: Int = 0,           // Numeric part for backward compatibility

    @PropertyName("name")
    val name: String = "",

    @PropertyName("nameEn")
    val nameEn: String? = null,

    @PropertyName("nationalId")
    val nationalId: String? = null,

    @PropertyName("phoneNumber")
    val phoneNumber: String? = null,

    @PropertyName("mealCount")
    val mealCount: Int = 0,

    @PropertyName("image")
    val image: String? = null,

    @PropertyName("idCardImage")
    val idCardImage: String? = null,

    @PropertyName("groupId")
    val groupId: String? = null,

    @PropertyName("groupName")
    val groupName: String? = null,

    @PropertyName("branchId")
    val branchId: String? = null,

    @PropertyName("branchName")
    val branchName: String? = null,

    @PropertyName("isActive")
    val isActive: Boolean = true,

    @ServerTimestamp
    @PropertyName("createdAt")
    val createdAt: Timestamp? = null,

    @PropertyName("updatedAt")
    val updatedAt: Timestamp? = null
) {
    constructor() : this(documentId = "")

    fun toEntity(): com.darmasr.charity.model.BeneficiaryEntity {
        // SPRINT 15-17 FIX: Generate unique fullCode considering branchId
        val finalFullCode = generateUniqueFullCodeForFirestore()

        // Extract numeric part
        val numericPart = finalFullCode.filter { it.isDigit() }
        val finalOdooId = numericPart.toIntOrNull() ?: odooId

        return com.darmasr.charity.model.BeneficiaryEntity(
            fullCode = finalFullCode,
            odooId = finalOdooId,
            name = name,
            nationalId = nationalId,
            phoneNumber = phoneNumber,
            count = mealCount,
            image = image,
            idCardImage = idCardImage,
            groupId = groupId?.toIntOrNull(),
            groupName = groupName,
            branchId = branchId,
            branchName = branchName
        )
    }

    companion object {
        fun fromEntity(entity: com.darmasr.charity.model.BeneficiaryEntity): FirestoreBeneficiary {
            return FirestoreBeneficiary(
                documentId = entity.fullCode.uppercase(),  // fullCode as document ID
                fullCode = entity.fullCode.uppercase(),
                odooId = entity.odooId,
                name = entity.name ?: "",
                nationalId = entity.nationalId,
                phoneNumber = entity.phoneNumber,
                mealCount = entity.count,
                image = entity.image,
                idCardImage = entity.idCardImage,
                groupId = entity.groupId?.toString(),
                groupName = entity.groupName,
                branchId = entity.branchId,
                branchName = entity.branchName
            )
        }
    }

    /**
     * Generate unique fullCode for this Firestore document.
     *
     * CRITICAL: This prevents overwrites when two branches have the same odooId.
     *
     * Priority:
     * 1. Use fullCode field if valid
     * 2. Use documentId if it has letters (probably a fullCode)
     * 3. Generate from branchId + odooId (makes it unique per branch)
     * 4. Last resort: use default prefix + odooId
     */
    private fun generateUniqueFullCodeForFirestore(): String {
        // Default prefix for legacy records
        val DEFAULT_PREFIX = "DMQ26"

        // Option 1: Use fullCode field if valid
        if (fullCode.isNotBlank()) {
            return fullCode.uppercase().trim()
        }

        // Option 2: Use documentId if it has letters (probably a fullCode)
        if (documentId.isNotBlank() && documentId.any { it.isLetter() }) {
            return documentId.uppercase().trim()
        }

        // Option 3: Generate from branchId + odooId
        if (odooId > 0 && !branchId.isNullOrBlank()) {
            // Create safe branch identifier
            val safeBranchId = branchId.uppercase().replace(Regex("[^A-Z0-9]"), "_").trim('_')
            if (safeBranchId.isNotEmpty()) {
                return "${safeBranchId}_$odooId"
            }
        }

        // Option 4: Last resort - use default prefix
        return if (odooId > 0) {
            "$DEFAULT_PREFIX$odooId"
        } else {
            documentId.ifBlank { "" }
        }
    }
}