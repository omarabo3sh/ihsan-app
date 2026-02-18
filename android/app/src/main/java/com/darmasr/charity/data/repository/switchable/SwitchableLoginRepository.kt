package com.darmasr.charity.data.repository.switchable

import android.util.Log
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.AttendanceLogDao
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.QueueDao
import com.darmasr.charity.data.repository.LoginRepository
import com.darmasr.charity.data.repository.QueueRepository
import com.darmasr.charity.model.AttendanceEntity
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.QueueEntity
import com.darmasr.charity.model.StaffTrackingInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SwitchableLoginRepository - RTDB-ONLY Architecture
 *
 * ALL real-time operations use Firebase RTDB queue as single source of truth.
 * NO Sheets reads or writes during login/consume.
 *
 * Sheets sync happens ONLY at:
 *   - End of Day sync (manual or auto at 23:00)
 *   - Export to Excel
 */
@Singleton
class SwitchableLoginRepository @Inject constructor(
    private val beneficiariesDao: BeneficiariesListDao,
    private val attendanceLogDao: AttendanceLogDao,
    private val queueDao: QueueDao,
    private val queueRepository: QueueRepository,
    private val sharedPreferencesHandler: SharedPreferencesHandler
) : LoginRepository {

    companion object {
        private const val TAG = "SwitchableLoginRepo"
    }

    // ==================== LOGIN ====================

    override suspend fun login(code: Int, trackingInfo: StaffTrackingInfo?): BeneficiaryEntity {
        val beneficiary = beneficiariesDao.findByOdooId(code)
            ?: throw Exception("User not found: $code")

        val fullCode = beneficiary.fullCode ?: "ID:$code"

        if (queueRepository.hasUserLoggedInToday(fullCode)) {
            return beneficiary
        }

        val loginTime = getCurrentTime()
        addToQueue(beneficiary, trackingInfo)
        saveLoginToRoom(beneficiary, loginTime, trackingInfo)
        sharedPreferencesHandler.updateLoginBeneficiariesCounts(beneficiary.count)

        Log.i(TAG, "✅ Login: $fullCode")
        return beneficiary
    }

    // ==================== CONSUME ====================

    override suspend fun consume(code: Int, trackingInfo: StaffTrackingInfo?): BeneficiaryEntity {
        val beneficiary = beneficiariesDao.findByOdooId(code)
            ?: throw Exception("User not found: $code")

        val fullCode = beneficiary.fullCode ?: "ID:$code"

        if (queueRepository.hasUserConsumedToday(fullCode)) {
            throw UserAlreadyConsumedException("User $fullCode already consumed today")
        }

        if (!queueRepository.hasUserLoggedInToday(fullCode)) {
            login(code, trackingInfo)
        }

        val consumeTime = getCurrentTime()

        try {
            queueRepository.markAsServed(fullCode.uppercase(), trackingInfo)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to mark served", e)
        }

        updateConsumeInRoom(beneficiary, consumeTime, trackingInfo)
        sharedPreferencesHandler.updateConsumptionBeneficiariesCounts(beneficiary.count)

        Log.i(TAG, "✅ Consume: $fullCode")
        return beneficiary
    }

    // ==================== ROOM BACKUP ====================

    private suspend fun saveLoginToRoom(beneficiary: BeneficiaryEntity, loginTime: String, trackingInfo: StaffTrackingInfo?) {
        val fullCode = beneficiary.fullCode?.uppercase()
            ?: throw Exception("User ${beneficiary.odooId} has no fullCode")

        val userHomeBranchId = beneficiary.branchId
        val loggedAtBranchId = trackingInfo?.branchId
        val isHomeBranch = userHomeBranchId.isNullOrBlank() || loggedAtBranchId == userHomeBranchId

        val attendance = AttendanceEntity(
            fullCode = fullCode, odooId = beneficiary.odooId, userName = beneficiary.name,
            count = beneficiary.count, loginTime = loginTime, consumptionTime = null,
            loggedByStaffId = trackingInfo?.staffId, loggedByStaffName = trackingInfo?.staffName,
            loggedAtBranchId = loggedAtBranchId, loggedAtBranchName = trackingInfo?.branchName,
            userHomeBranchId = userHomeBranchId, isHomeBranch = isHomeBranch, isHomeForConsumption = null
        )
        attendanceLogDao.insert(attendance)
    }

    private suspend fun updateConsumeInRoom(beneficiary: BeneficiaryEntity, consumeTime: String, trackingInfo: StaffTrackingInfo?) {
        val fullCode = beneficiary.fullCode?.uppercase()
        val userHomeBranchId = beneficiary.branchId
        val consumedAtBranchId = trackingInfo?.branchId
        val isHomeForConsumption = userHomeBranchId.isNullOrBlank() || consumedAtBranchId == userHomeBranchId

        if (fullCode.isNullOrBlank()) {
            val generatedFullCode = "DMQ26${beneficiary.odooId}"
            val attendance = AttendanceEntity(
                fullCode = generatedFullCode, odooId = beneficiary.odooId, userName = beneficiary.name,
                count = beneficiary.count, loginTime = consumeTime, consumptionTime = consumeTime,
                consumedByStaffId = trackingInfo?.staffId, consumedByStaffName = trackingInfo?.staffName,
                consumedAtBranchId = consumedAtBranchId, consumedAtBranchName = trackingInfo?.branchName,
                userHomeBranchId = userHomeBranchId, isHomeBranch = isHomeForConsumption, isHomeForConsumption = isHomeForConsumption
            )
            attendanceLogDao.insert(attendance)
            return
        }

        val existing = attendanceLogDao.findByFullCode(fullCode)
        if (existing != null) {
            attendanceLogDao.updateConsumptionByFullCode(
                fullCode = fullCode, consumptionTime = consumeTime,
                consumedByStaffId = trackingInfo?.staffId, consumedByStaffName = trackingInfo?.staffName,
                consumedAtBranchId = consumedAtBranchId, consumedAtBranchName = trackingInfo?.branchName,
                isHomeForConsumption = isHomeForConsumption
            )
        } else {
            val attendance = AttendanceEntity(
                fullCode = fullCode, odooId = beneficiary.odooId, userName = beneficiary.name,
                count = beneficiary.count, loginTime = consumeTime, consumptionTime = consumeTime,
                consumedByStaffId = trackingInfo?.staffId, consumedByStaffName = trackingInfo?.staffName,
                consumedAtBranchId = consumedAtBranchId, consumedAtBranchName = trackingInfo?.branchName,
                userHomeBranchId = userHomeBranchId, isHomeBranch = isHomeForConsumption, isHomeForConsumption = isHomeForConsumption
            )
            attendanceLogDao.insert(attendance)
        }
    }

    // ==================== STATUS CHECKS (RTDB only) ====================

    override suspend fun hasUserConsumedToday(code: Int): Boolean {
        val beneficiary = beneficiariesDao.findByOdooId(code)
        val fullCode = beneficiary?.fullCode ?: return false
        return queueRepository.hasUserConsumedToday(fullCode)
    }

    override suspend fun hasUserLoggedInToday(code: Int): Boolean {
        val beneficiary = beneficiariesDao.findByOdooId(code)
        val fullCode = beneficiary?.fullCode ?: return false
        return queueRepository.hasUserLoggedInToday(fullCode)
    }

    // ==================== QUEUE OPERATIONS ====================

    private suspend fun addToQueue(beneficiary: BeneficiaryEntity, trackingInfo: StaffTrackingInfo?) {
        try {
            queueRepository.addToQueue(beneficiary, trackingInfo)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add to queue", e)
        }
    }

    private fun getCurrentTime(): String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    // ==================== BY FULLCODE METHODS ====================

    override suspend fun loginByFullCode(fullCode: String, trackingInfo: StaffTrackingInfo?): BeneficiaryEntity {
        val beneficiary = findUserByCode(fullCode) ?: throw Exception("User not found: $fullCode")

        if (queueRepository.hasUserLoggedInToday(fullCode)) return beneficiary

        val loginTime = getCurrentTime()
        addToQueue(beneficiary, trackingInfo)
        saveLoginToRoom(beneficiary, loginTime, trackingInfo)
        sharedPreferencesHandler.updateLoginBeneficiariesCounts(beneficiary.count)
        return beneficiary
    }

    override suspend fun consumeByFullCode(fullCode: String, trackingInfo: StaffTrackingInfo?): BeneficiaryEntity {
        val beneficiary = findUserByCode(fullCode) ?: throw Exception("User not found: $fullCode")

        if (queueRepository.hasUserConsumedToday(fullCode)) {
            throw UserAlreadyConsumedException("Already consumed")
        }

        if (!queueRepository.hasUserLoggedInToday(fullCode)) {
            val loginTime = getCurrentTime()
            addToQueue(beneficiary, trackingInfo)
            saveLoginToRoom(beneficiary, loginTime, trackingInfo)
            sharedPreferencesHandler.updateLoginBeneficiariesCounts(beneficiary.count)
        }

        val consumeTime = getCurrentTime()
        try { queueRepository.markAsServed(fullCode.uppercase(), trackingInfo) } catch (e: Exception) {
            Log.e(TAG, "Failed to mark served", e)
        }
        updateConsumeInRoom(beneficiary, consumeTime, trackingInfo)
        sharedPreferencesHandler.updateConsumptionBeneficiariesCounts(beneficiary.count)
        return beneficiary
    }

    override suspend fun findUserByCode(code: String): BeneficiaryEntity? {
        val trimmed = code.trim()
        val codeParts = com.darmasr.charity.util.CodeParser.parse(trimmed)
        if (codeParts != null) return beneficiariesDao.findByFullCode(codeParts.fullCode)
        trimmed.toIntOrNull()?.let { beneficiariesDao.findByOdooId(it)?.let { return it } }
        if (trimmed.length == 14 && trimmed.all { it.isDigit() }) beneficiariesDao.findByNationalId(trimmed)?.let { return it }
        if (trimmed.length == 11 && trimmed.all { it.isDigit() }) beneficiariesDao.findByPhoneNumber(trimmed)?.let { return it }
        return beneficiariesDao.findByFullCode(trimmed.uppercase())
    }

    override suspend fun serveFromQueue(code: Int, trackingInfo: StaffTrackingInfo?): BeneficiaryEntity = consume(code, trackingInfo)

    override suspend fun markAsAbsent(code: Int, trackingInfo: StaffTrackingInfo?) {
        val beneficiary = beneficiariesDao.findByOdooId(code)
        val fullCode = beneficiary?.fullCode?.uppercase()
        if (!fullCode.isNullOrBlank()) queueRepository.markAsAbsent(fullCode, trackingInfo)
        else queueRepository.markAsAbsentByOdooId(code, trackingInfo)
    }

    override suspend fun returnToQueue(code: Int) {
        val beneficiary = beneficiariesDao.findByOdooId(code)
        val fullCode = beneficiary?.fullCode?.uppercase()
        if (!fullCode.isNullOrBlank()) queueRepository.returnToQueue(fullCode)
        else queueRepository.returnToQueueByOdooId(code)
    }

    override suspend fun getQueueStatus(code: Int): QueueEntity? {
        val beneficiary = beneficiariesDao.findByOdooId(code)
        val fullCode = beneficiary?.fullCode?.uppercase()
        return if (!fullCode.isNullOrBlank()) queueRepository.getUserQueueStatus(fullCode)
        else queueRepository.getUserQueueStatusByOdooId(code)
    }
}

class UserAlreadyConsumedException(message: String) : Exception(message)
class UserAlreadyLoggedInException(message: String) : Exception(message)