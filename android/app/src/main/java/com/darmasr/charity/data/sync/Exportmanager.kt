package com.darmasr.charity.data.sync

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.BranchDao
import com.darmasr.charity.data.repository.QueueRepository
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.QueueEntity
import com.darmasr.charity.model.QueueStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExportManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val beneficiariesDao: BeneficiariesListDao,
    private val branchDao: BranchDao,
    private val queueRepository: QueueRepository
) {
    companion object {
        private const val TAG = "ExportMgr"
    }

    data class ExportResult(
        val success: Boolean,
        val file: File? = null,
        val recordCount: Int = 0,
        val error: String? = null
    )

    // ==================== 1. DAILY ATTENDANCE EXPORT ====================

    /**
     * Export today's attendance to CSV from RTDB queue cache.
     * This has ALL devices' data (synced via ChildEventListener).
     * @param branchId null = all branches (Owner), specific = that branch only (Admin)
     */
    suspend fun exportDailyAttendance(branchId: String? = null): ExportResult {
        return try {
            // Get ALL queue items from RTDB cache (all devices' data)
            val allQueueItems = queueRepository.getAllQueueItemsFromCache()

            // Only include logged-in or served items (not absent)
            val activeItems = allQueueItems.filter {
                it.status == QueueStatus.WAITING || it.status == QueueStatus.SERVED
            }

            val filtered = if (branchId != null) {
                // Get branch prefix for fullCode matching
                val branch = branchDao.getBranchById(branchId)
                val prefix = branch?.prefix?.uppercase()

                activeItems.filter { item ->
                    item.branchId == branchId ||
                            (prefix != null && (item.fullCode?.uppercase()?.startsWith(prefix) == true))
                }
            } else {
                activeItems
            }

            if (filtered.isEmpty()) {
                return ExportResult(success = false, error = "No attendance records for today")
            }

            val branchName = getBranchLabel(branchId)
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val fileName = "DarMasr_Daily_${branchName}_$dateStr.csv"

            val file = createExportFile(fileName)

            file.bufferedWriter().use { writer ->
                writer.write("\uFEFF") // BOM for Excel Arabic

                // Bilingual Header (Arabic / English)
                writer.write("الكود/Code,الاسم/Name,الوجبات/Meals,وقت الحضور/Login Time,وقت التسليم/Served Time,")
                writer.write("الحالة/Status,سجل بواسطة/Logged By,فرع الحضور/Logged Branch,سلم بواسطة/Served By")
                writer.newLine()

                // Data rows sorted by queue number
                filtered.sortedBy { it.queueNumber }.forEach { item ->
                    writer.write(queueItemRow(item))
                    writer.newLine()
                }
            }

            Log.d(TAG, "✅ Daily export: ${filtered.size} records → ${file.name}")
            ExportResult(success = true, file = file, recordCount = filtered.size)

        } catch (e: Exception) {
            Log.e(TAG, "❌ Daily export failed", e)
            ExportResult(success = false, error = e.message)
        }
    }

    // ==================== 2. BENEFICIARIES LIST EXPORT ====================

    /**
     * Export beneficiaries list to CSV.
     * @param branchId null = all branches (Owner), specific = that branch only (Admin)
     */
    suspend fun exportBeneficiariesList(branchId: String? = null): ExportResult {
        return try {
            val allBeneficiaries = beneficiariesDao.getAll()

            val beneficiaries = if (branchId != null) {
                val branch = branchDao.getBranchById(branchId)
                val prefix = branch?.prefix?.uppercase()

                allBeneficiaries.filter { user ->
                    user.branchId == branchId ||
                            (prefix != null && user.fullCode.uppercase().startsWith(prefix))
                }
            } else {
                allBeneficiaries
            }

            if (beneficiaries.isEmpty()) {
                return ExportResult(success = false, error = "No beneficiaries found")
            }

            val branchName = getBranchLabel(branchId)
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val fileName = "DarMasr_Members_${branchName}_$dateStr.csv"

            val file = createExportFile(fileName)

            file.bufferedWriter().use { writer ->
                writer.write("\uFEFF") // BOM for Excel Arabic

                writer.write("الكود/Code,")
                writer.write("رقم المستفيد/Odoo ID,")
                writer.write("الاسم/Name,")
                writer.write("الوجبات/Meals,")
                writer.write("الهاتف/Phone,")
                writer.write("الرقم القومي/National ID,")
                writer.write("الوظيفة/Job,")
                writer.write("رقم الفرع/Branch ID,")
                writer.write("الفرع/Branch Name,")
                writer.write("رقم المجموعة/Group ID,")
                writer.write("اسم المجموعة/Group Name,")
                writer.write("الصورة الشخصية/Profile Image,")
                writer.write("صورة البطاقة/ID Card Image,")
                writer.write("أضافه (ID)/Added By ID,")
                writer.write("أضافه/Added By Name,")
                writer.write("تاريخ الإضافة/Added At,")
                writer.write("عدله (ID)/Updated By ID,")
                writer.write("عدله/Updated By Name,")
                writer.write("تاريخ التعديل/Updated At")
                writer.newLine()

                beneficiaries.sortedBy { it.fullCode }.forEach { user ->
                    writer.write(beneficiaryRowFull(user))
                    writer.newLine()
                }
            }

            Log.d(TAG, "✅ Members export: ${beneficiaries.size} records → ${file.name}")
            ExportResult(success = true, file = file, recordCount = beneficiaries.size)

        } catch (e: Exception) {
            Log.e(TAG, "❌ Members export failed", e)
            ExportResult(success = false, error = e.message)
        }
    }

    // ==================== SHARE ====================

    fun shareFile(file: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        return Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Dar Masr - ${file.nameWithoutExtension}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openFile(file: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "text/csv")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    // ==================== HELPERS ====================

    private suspend fun getBranchLabel(branchId: String?): String {
        return if (branchId != null) {
            branchDao.getBranchById(branchId)?.name?.replace(" ", "_") ?: branchId
        } else {
            "AllBranches"
        }
    }

    private fun createExportFile(fileName: String): File {
        val exportDir = File(context.cacheDir, "exports")
        if (!exportDir.exists()) exportDir.mkdirs()
        return File(exportDir, fileName)
    }

    private fun queueItemRow(item: QueueEntity): String {
        val statusText = when (item.status) {
            QueueStatus.SERVED -> "تم التسليم/Served"
            QueueStatus.WAITING -> "في الانتظار/Waiting"
            QueueStatus.ABSENT -> "غائب/Absent"
            else -> item.status.name
        }
        return listOf(
            escape(item.fullCode),
            escape(item.userName),
            item.mealCount.toString(),
            escape(item.loginTime),
            escape(item.consumptionTime),
            escape(statusText),
            escape(item.addedByStaffName),
            escape(item.branchName),
            escape(item.servedByStaffName)
        ).joinToString(",")
    }

    private fun beneficiaryRowFull(u: BeneficiaryEntity): String {
        return listOf(
            escape(u.fullCode),
            u.odooId.toString(),
            escape(u.name),
            u.count.toString(),
            escape(u.phoneNumber),
            escape(u.nationalId),
            escape(u.job),
            escape(u.branchId),
            escape(u.branchName),
            u.groupId?.toString() ?: "",
            escape(u.groupName),
            escape(u.image),
            escape(u.idCardImage),
            escape(u.addedBy),
            escape(u.addedByName),
            escape(u.addedAt),
            escape(u.updatedBy),
            escape(u.updatedByName),
            escape(u.updatedAt)
        ).joinToString(",")
    }

    private fun escape(value: String?): String {
        if (value.isNullOrEmpty()) return ""
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            "\"$escaped\""
        } else {
            escaped
        }
    }
}