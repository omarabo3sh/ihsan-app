package com.darmasr.charity.ui.viewmodels

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.darmasr.charity.data.sync.ImageUploadManager
import com.darmasr.charity.data.sync.UploadQueueState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Thin ViewModel wrapper for ImageUploadManager.
 * Allows HomeScreen, AddUser, and UpdateUser to access the global upload queue.
 *
 * Usage:
 *   val vm: UploadStatusViewModel = hiltViewModel()
 *   val state by vm.uploadState.collectAsState()
 */
@HiltViewModel
class UploadStatusViewModel @Inject constructor(
    private val imageUploadManager: ImageUploadManager
) : ViewModel() {

    val uploadState: StateFlow<UploadQueueState> = imageUploadManager.state

    /**
     * Enqueue images for background upload (used by both AddUser and UpdateUser)
     */
    fun enqueueUpload(fullCode: String, profileUri: Uri?, idCardUri: Uri?) {
        imageUploadManager.enqueue(fullCode, profileUri, idCardUri)
    }

    fun retryAll() = imageUploadManager.retryAllFailed()
    fun retrySingle(fullCode: String) = imageUploadManager.retrySingle(fullCode)
    fun dismissAll() = imageUploadManager.dismissAll()
    fun dismissSingle(fullCode: String) = imageUploadManager.dismissTask(fullCode)
}