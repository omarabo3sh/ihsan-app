package com.darmasr.charity.data.sync

import android.content.Context
import android.net.Uri
import android.util.Log
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.repository.UpdateDataSourceRepository
import com.darmasr.charity.ui.usecases.UploadImageUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Global Image Upload Manager (Singleton)
 *
 * Manages background image uploads across the entire app.
 * Both AddUserScreen and HomeScreen observe the same state.
 *
 * Features:
 * - UNLIMITED concurrent uploads (no cap)
 * - Per-task status: UPLOADING / COMPLETED / FAILED
 * - Retry single or all failed
 * - Completed tasks auto-clear after 3 seconds (if no failures remain)
 * - Observable from any screen via Hilt injection
 *
 * Usage in ViewModel:
 *   imageUploadManager.enqueue("DMQ261181", profileUri, idCardUri)
 *
 * Usage in UI:
 *   val state by imageUploadManager.state.collectAsState()
 */
@Singleton
class ImageUploadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val uploadImageUseCase: UploadImageUseCase,
    private val beneficiariesDao: BeneficiariesListDao,
    private val updateData: UpdateDataSourceRepository
) {
    companion object {
        private const val TAG = "ImageUploadMgr"
        private const val AUTO_CLEAR_DELAY_MS = 3000L
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // ==================== PUBLIC STATE ====================

    private val _state = MutableStateFlow(UploadQueueState())
    val state: StateFlow<UploadQueueState> = _state.asStateFlow()

    // Retry storage
    private val pendingRetries = ConcurrentHashMap<String, PendingImageUpload>()

    // ==================== PUBLIC API ====================

    /**
     * Enqueue a new image upload for a beneficiary.
     * Called from AddUserViewModel after saving to Room.
     * Returns immediately — upload happens in background.
     *
     * ✅ FIX: Copies images to internal app storage before enqueuing
     * so URIs remain valid even if the Activity is destroyed.
     */
    fun enqueue(
        fullCode: String,
        profileImageUri: Uri?,
        idCardImageUri: Uri?
    ) {
        if (profileImageUri == null && idCardImageUri == null) return

        val imageCount = listOf(profileImageUri, idCardImageUri).count { it != null }
        Log.d(TAG, "📷 Enqueue: $fullCode ($imageCount images)")

        // ✅ Copy to internal storage so URIs survive Activity destruction
        val safeProfileUri = profileImageUri?.let { copyToInternal(it, "${fullCode}_profile.jpg") }
        val safeIdCardUri = idCardImageUri?.let { copyToInternal(it, "${fullCode}_idcard.jpg") }

        if (safeProfileUri == null && safeIdCardUri == null) {
            Log.e(TAG, "📷 Failed to copy images to internal storage for $fullCode")
            addTask(UploadTask(fullCode = fullCode, status = UploadTaskStatus.FAILED, imageCount = imageCount, error = "Failed to copy images"))
            return
        }

        // Add to queue
        addTask(UploadTask(
            fullCode = fullCode,
            status = UploadTaskStatus.UPLOADING,
            imageCount = imageCount
        ))

        // Store safe URIs for retry
        pendingRetries[fullCode] = PendingImageUpload(fullCode, safeProfileUri, safeIdCardUri)

        // Start upload
        scope.launch {
            executeUpload(fullCode, safeProfileUri, safeIdCardUri)
        }
    }

    /**
     * Retry a single failed upload
     */
    fun retrySingle(fullCode: String) {
        val pending = pendingRetries[fullCode] ?: return
        Log.d(TAG, "📷 Retry: $fullCode")

        updateTask(fullCode) { it.copy(status = UploadTaskStatus.UPLOADING, error = null) }

        scope.launch {
            executeUpload(pending.fullCode, pending.profileImageUri, pending.idCardImageUri)
        }
    }

    /**
     * Retry ALL failed uploads
     */
    fun retryAllFailed() {
        val failedCodes = _state.value.tasks
            .filter { it.status == UploadTaskStatus.FAILED }
            .map { it.fullCode }

        Log.d(TAG, "📷 Retry all: ${failedCodes.size} failed")
        for (code in failedCodes) {
            retrySingle(code)
        }
    }

    /**
     * Dismiss a single task (remove from queue)
     */
    fun dismissTask(fullCode: String) {
        removeTask(fullCode)
        pendingRetries.remove(fullCode)
    }

    /**
     * Dismiss all tasks (clear entire queue)
     */
    fun dismissAll() {
        _state.value = UploadQueueState()
        pendingRetries.clear()
    }

    // ==================== INTERNAL ====================

    private suspend fun executeUpload(
        fullCode: String,
        profileImageUri: Uri?,
        idCardImageUri: Uri?
    ) {
        try {
            // Upload both images in parallel
            val (profileUrl, idCardUrl) = coroutineScope {
                val p = async {
                    profileImageUri?.let {
                        try { uploadImageUseCase.uploadAndGetUrl(it, "profiles") }
                        catch (e: Exception) { Log.e(TAG, "📷 Profile failed: $fullCode", e); null }
                    }
                }
                val i = async {
                    idCardImageUri?.let {
                        try { uploadImageUseCase.uploadAndGetUrl(it, "id_cards") }
                        catch (e: Exception) { Log.e(TAG, "📷 ID card failed: $fullCode", e); null }
                    }
                }
                Pair(p.await(), i.await())
            }

            // Check results
            val profileNeeded = profileImageUri != null
            val idCardNeeded = idCardImageUri != null
            val profileOk = !profileNeeded || profileUrl != null
            val idCardOk = !idCardNeeded || idCardUrl != null

            if (!profileOk && !idCardOk) {
                Log.e(TAG, "📷 Both uploads failed: $fullCode")
                updateTask(fullCode) {
                    it.copy(status = UploadTaskStatus.FAILED, error = "Upload failed")
                }
                return
            }

            // Update Room record with URLs
            if (profileUrl != null || idCardUrl != null) {
                val existing = beneficiariesDao.findByFullCode(fullCode)
                if (existing != null) {
                    val updated = existing.copy(
                        image = profileUrl ?: existing.image,
                        idCardImage = idCardUrl ?: existing.idCardImage
                    )
                    beneficiariesDao.insertAll(listOf(updated))

                    // Sheets sync (fire-and-forget)
                    try { updateData.updateUsers(listOf(updated)) }
                    catch (e: Exception) { Log.e(TAG, "Sheets photo sync failed: $fullCode", e) }
                }
            }

            // Mark completed
            Log.d(TAG, "📷 Completed: $fullCode ✅")
            pendingRetries.remove(fullCode)
            updateTask(fullCode) { it.copy(status = UploadTaskStatus.COMPLETED) }

            // ✅ Clean up internal copies
            cleanupInternalCopies(fullCode)

            if (!profileOk || !idCardOk) {
                val which = if (!profileOk) "profile" else "ID card"
                Log.w(TAG, "📷 Partial: $fullCode - $which failed")
            }

            scheduleAutoClear()

        } catch (e: Exception) {
            Log.e(TAG, "📷 Upload error: $fullCode", e)
            updateTask(fullCode) {
                it.copy(status = UploadTaskStatus.FAILED, error = e.message)
            }
        }
    }

    private fun scheduleAutoClear() {
        scope.launch {
            delay(AUTO_CLEAR_DELAY_MS)
            _state.update { current ->
                if (!current.hasActiveUploads && !current.hasFailures) {
                    UploadQueueState()
                } else if (!current.hasActiveUploads) {
                    current.copy(tasks = current.tasks.filter { it.status != UploadTaskStatus.COMPLETED })
                } else {
                    current
                }
            }
        }
    }

    private fun addTask(task: UploadTask) {
        _state.update { current ->
            val filtered = current.tasks.filter { it.fullCode != task.fullCode }
            current.copy(tasks = filtered + task)
        }
    }

    private fun updateTask(fullCode: String, transform: (UploadTask) -> UploadTask) {
        _state.update { current ->
            current.copy(tasks = current.tasks.map { task ->
                if (task.fullCode == fullCode) transform(task) else task
            })
        }
    }

    private fun removeTask(fullCode: String) {
        _state.update { current ->
            current.copy(tasks = current.tasks.filter { it.fullCode != fullCode })
        }
    }

    // ==================== FILE HELPERS ====================

    /**
     * ✅ Copy a content URI to internal app storage so it survives Activity destruction.
     * Returns a file:// URI pointing to the internal copy, or null on failure.
     */
    private fun copyToInternal(sourceUri: Uri, fileName: String): Uri? {
        return try {
            val uploadDir = File(context.filesDir, "pending_uploads")
            if (!uploadDir.exists()) uploadDir.mkdirs()

            val destFile = File(uploadDir, fileName)
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            if (destFile.exists() && destFile.length() > 0) {
                Log.d(TAG, "📷 Copied to internal: ${destFile.absolutePath} (${destFile.length()} bytes)")
                Uri.fromFile(destFile)
            } else {
                Log.e(TAG, "📷 Copy failed: file empty or missing")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "📷 Failed to copy $sourceUri to internal storage", e)
            null
        }
    }

    /**
     * ✅ Delete internal copies after successful upload.
     */
    private fun cleanupInternalCopies(fullCode: String) {
        try {
            val uploadDir = File(context.filesDir, "pending_uploads")
            File(uploadDir, "${fullCode}_profile.jpg").delete()
            File(uploadDir, "${fullCode}_idcard.jpg").delete()
        } catch (e: Exception) {
            Log.w(TAG, "📷 Cleanup failed for $fullCode", e)
        }
    }
}

// ==================== DATA CLASSES ====================

enum class UploadTaskStatus {
    UPLOADING, COMPLETED, FAILED
}

data class UploadTask(
    val fullCode: String,
    val status: UploadTaskStatus = UploadTaskStatus.UPLOADING,
    val imageCount: Int = 0,
    val error: String? = null
)

data class UploadQueueState(
    val tasks: List<UploadTask> = emptyList()
) {
    val totalCount: Int get() = tasks.size
    val uploadingCount: Int get() = tasks.count { it.status == UploadTaskStatus.UPLOADING }
    val completedCount: Int get() = tasks.count { it.status == UploadTaskStatus.COMPLETED }
    val failedCount: Int get() = tasks.count { it.status == UploadTaskStatus.FAILED }
    val hasActiveUploads: Boolean get() = uploadingCount > 0
    val hasFailures: Boolean get() = failedCount > 0
    val isEmpty: Boolean get() = tasks.isEmpty()
    val isAllDone: Boolean get() = tasks.isNotEmpty() && uploadingCount == 0
}

internal data class PendingImageUpload(
    val fullCode: String,
    val profileImageUri: Uri?,
    val idCardImageUri: Uri?
)