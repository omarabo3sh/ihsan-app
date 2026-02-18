package com.darmasr.charity.util

import com.darmasr.charity.model.AttendanceEntity
import com.darmasr.charity.model.AttendanceRecordModel
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.UserModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================================================
// USER MODEL CONVERSIONS (NETWORK ↔ DATABASE)
// ============================================================

/**
 * Convert UserModel (from API/Sheets) to BeneficiaryEntity (Room)
 *
 * SPRINT 15-17 UPDATE: BeneficiaryEntity now uses fullCode as primary key
 * and odooId for the numeric part.
 *
 * CRITICAL FIX: Uses CodeParser.generateUniqueFullCode to prevent overwrites
 * when two branches have the same numeric ID.
 */
fun convertUserToBeneficiary(user: UserModel): BeneficiaryEntity {
    // ==================== CRITICAL: Generate unique fullCode ====================
    // This uses CodeParser which considers branchId to prevent overwrites
    val fullCode = CodeParser.generateUniqueFullCode(user)

    // Extract numeric part from fullCode or use user.id
    val odooId = fullCode.filter { it.isDigit() }.toIntOrNull() ?: user.id

    return BeneficiaryEntity(
        fullCode = fullCode,           // PRIMARY KEY (String)
        odooId = odooId,               // Numeric part for backward compatibility
        name = user.name,
        count = user.count,
        nationalId = user.nationalId,
        phoneNumber = cleanPhoneFromSheets(user.phoneNumber),  // FIX: restore leading 0
        job = user.job,
        image = user.photoURL,
        idCardImage = user.idCardPhotoURL,
        groupId = user.groupId,
        groupName = user.groupName,
        // Tracking fields
        addedBy = user.addedBy,
        addedByName = user.addedByName,
        addedAt = user.addedAt,
        updatedBy = user.updatedBy,
        updatedByName = user.updatedByName,
        updatedAt = user.updatedAt,
        branchId = user.branchId,
        branchName = user.branchName
    )
}

/**
 * Convert BeneficiaryEntity (Room) to UserModel (for API/Sheets)
 *
 * SPRINT 15-17 UPDATE: Uses odooId for the numeric id field
 */
fun convertBeneficiaryToUserModel(beneficiaryEntity: BeneficiaryEntity): UserModel {
    return UserModel(
        id = beneficiaryEntity.odooId,  // Use odooId for numeric ID
        name = beneficiaryEntity.name ?: "",
        count = beneficiaryEntity.count,
        nationalId = beneficiaryEntity.nationalId ?: "",
        phoneNumber = beneficiaryEntity.phoneNumber,
        job = beneficiaryEntity.job,
        photoURL = beneficiaryEntity.image ?: "",
        idCardPhotoURL = beneficiaryEntity.idCardImage,
        groupId = beneficiaryEntity.groupId,
        groupName = beneficiaryEntity.groupName,
        fullCode = beneficiaryEntity.fullCode.ifBlank { beneficiaryEntity.odooId.toString() },
        // Tracking fields
        addedBy = beneficiaryEntity.addedBy,
        addedByName = beneficiaryEntity.addedByName,
        addedAt = beneficiaryEntity.addedAt,
        updatedBy = beneficiaryEntity.updatedBy,
        updatedByName = beneficiaryEntity.updatedByName,
        updatedAt = beneficiaryEntity.updatedAt,
        branchId = beneficiaryEntity.branchId,
        branchName = beneficiaryEntity.branchName
    )
}

/**
 * Clean phone from Sheets: restore leading 0 if Sheets stripped it
 * "1234567890" → "01234567890" (10 digits, all numeric = Egyptian phone missing leading 0)
 */
fun cleanPhoneFromSheets(phone: String?): String? {
    if (phone.isNullOrBlank()) return null
    val cleaned = phone.trim()
    // If 10 digits and doesn't start with 0, Sheets stripped the leading 0
    return if (cleaned.length == 10 && cleaned.all { it.isDigit() } && !cleaned.startsWith("0")) {
        "0$cleaned"
    } else {
        cleaned
    }
}

/**
 * Convert AttendanceEntity to AttendanceRecordModel
 *
 * SPRINT 15-17 UPDATE: AttendanceEntity now uses fullCode as primary key,
 * odooId for numeric ID (accessed via deprecated 'id' alias)
 */
fun convertAttendanceEntityToAttendanceRecordModel(attendanceEntity: AttendanceEntity): AttendanceRecordModel {
    return AttendanceRecordModel(
        id = attendanceEntity.odooId,  // ✅ FIXED: Use odooId instead of deprecated id
        name = attendanceEntity.userName ?: "",  // ✅ FIXED: Use userName instead of name
        count = attendanceEntity.count,
        loginTime = attendanceEntity.loginTime ?: "",
        consumptionTime = attendanceEntity.consumptionTime ?: "",
        fullCode = attendanceEntity.fullCode
    )
}

/**
 * Convert BeneficiaryEntity to AttendanceEntity
 *
 * SPRINT 15-17 CRITICAL FIX: AttendanceEntity now uses fullCode as primary key!
 * - fullCode is the PRIMARY KEY (first parameter)
 * - odooId replaces the old 'id' parameter
 */
fun convertBeneficiaryEntityToAttendanceEntity(beneficiaryEntity: BeneficiaryEntity): AttendanceEntity {
    // SPRINT 15-17 FIX: Ensure fullCode is never blank
    val fullCode = beneficiaryEntity.fullCode.ifBlank {
        "DMQ${beneficiaryEntity.odooId}"  // Fallback with default prefix
    }

    return AttendanceEntity(
        fullCode = fullCode.uppercase(),      // ✅ PRIMARY KEY - REQUIRED (first)
        odooId = beneficiaryEntity.odooId,    // ✅ Changed from 'id' to 'odooId'
        userName = beneficiaryEntity.name ?: "",
        count = beneficiaryEntity.count
        // Other fields default to null - can be set later
    )
}

/**
 * Convert BeneficiaryEntity to AttendanceEntity with login time
 *
 * SPRINT 15-17 FIX: Uses new AttendanceEntity constructor
 */
fun convertBeneficiaryEntityToAttendanceEntityWithLogin(
    beneficiaryEntity: BeneficiaryEntity,
    loginTime: String
): AttendanceEntity {
    val fullCode = beneficiaryEntity.fullCode.ifBlank {
        "DMQ${beneficiaryEntity.odooId}"
    }

    return AttendanceEntity(
        fullCode = fullCode.uppercase(),
        odooId = beneficiaryEntity.odooId,
        userName = beneficiaryEntity.name ?: "",
        count = beneficiaryEntity.count,
        loginTime = loginTime,
        consumptionTime = null,
        userHomeBranchId = beneficiaryEntity.branchId
    )
}

/**
 * Convert list of UserModels to BeneficiaryEntities
 * FIXED: Handle null input and skip invalid entries
 */
fun convertListUserToBeneficiaryList(users: List<UserModel>?): List<BeneficiaryEntity> {
    if (users.isNullOrEmpty()) return emptyList()
    return users.mapNotNull { user ->
        val entity = convertUserToBeneficiary(user)
        // Skip entities with empty fullCode (invalid)
        if (entity.fullCode.isBlank()) null else entity
    }
}


/**
 * Convert list of BeneficiaryEntities to UserModels
 */
fun convertBeneficiaryListToUserModelList(beneficiaryList: List<BeneficiaryEntity>?): List<UserModel> {
    if (beneficiaryList.isNullOrEmpty()) return emptyList()
    return beneficiaryList.map { convertBeneficiaryToUserModel(it) }
}

// ============================================================
// ATTENDANCE MODEL CONVERSIONS
// ============================================================

/**
 * Convert list of AttendanceEntities to AttendanceRecordModels
 * FIXED: Handle null input
 */
fun convertListAttendanceEntityToAttendanceRecordModelList(
    attendanceEntity: List<AttendanceEntity>?
): List<AttendanceRecordModel> {
    if (attendanceEntity.isNullOrEmpty()) return emptyList()
    return attendanceEntity.map { convertAttendanceEntityToAttendanceRecordModel(it) }
}

// ============================================================
// DATE/TIME UTILITIES
// ============================================================

/**
 * FIXED: Always use English locale for date formatting
 * This ensures consistent sheet names regardless of device language
 */
private val ENGLISH_LOCALE = Locale.ENGLISH

/**
 * Get current timestamp in format: ddMMMyyyy'T'HH:mm
 * Example: 03Jan2026T14:30
 * FIXED: Always uses English locale
 */
fun time(): String = SimpleDateFormat(
    "ddMMMyyyy'T'HH:mm",
    ENGLISH_LOCALE
).format(Date())

/**
 * Get today's date in format: ddMMMyyyy
 * Example: 03Jan2026
 * FIXED: Always uses English locale
 */
fun todayDate(): String = SimpleDateFormat(
    "ddMMMyyyy",
    ENGLISH_LOCALE
).format(Date())

/**
 * Format date string for display
 * FIXED: Always uses English locale for parsing, device locale for display
 */
fun formatDateForDisplay(dateString: String): String {
    return try {
        val inputFormat = SimpleDateFormat("ddMMMyyyy'T'HH:mm", ENGLISH_LOCALE)
        val outputFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", ENGLISH_LOCALE)
        val date = inputFormat.parse(dateString)
        date?.let { outputFormat.format(it) } ?: dateString
    } catch (e: Exception) {
        dateString
    }
}

/**
 * Extract time portion from timestamp
 */
fun extractTime(timestamp: String): String {
    return try {
        timestamp.substringAfter("T")
    } catch (e: Exception) {
        timestamp
    }
}