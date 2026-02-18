package com.darmasr.charity.ui.usecases

import android.net.Uri
import android.util.Log
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageTask
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * OPTIMIZED: Removed artificial delay(2000) that was causing slow uploads
 */
class UploadImageUseCase @Inject constructor() {

    private val storageRef = FirebaseStorage.getInstance().reference

    /**
     * Upload image to Firebase Storage
     *
     * @param imageUrl The local URI of the image
     * @param folder The folder in Firebase Storage (default: "images")
     * @param actionOnAdd Callback with download URL on success
     * @param actionOnFailure Callback with exception on failure
     */
    suspend fun invoke(
        imageUrl: Uri,
        folder: String = "images",
        actionOnAdd: (String) -> Unit,
        actionOnFailure: (Exception) -> Unit
    ) {
        val fileName = UUID.randomUUID().toString()
        val imageRef = storageRef.storage.getReference().child("$folder/$fileName.jpg")

        // REMOVED: delay(2000) - was causing unnecessary 2 second wait
        imageRef.putFile(imageUrl).addOnSuccessListener {
            imageRef.downloadUrl.addOnSuccessListener { downloadUri ->
                actionOnAdd.invoke(downloadUri.toString())
            }
        }.addOnFailureListener { e ->
            Log.e("Storage", "Image upload failed", e)
            e.printStackTrace()
            actionOnFailure.invoke(e)
        }
    }

    /**
     * Upload image and return URL synchronously (for use in coroutines)
     * ✅ FIX: Uses suspendCancellableCoroutine so upload is cancelled if coroutine is cancelled
     */
    suspend fun uploadAndGetUrl(imageUri: Uri, folder: String = "images"): String {
        return suspendCancellableCoroutine { continuation ->
            val fileName = UUID.randomUUID().toString()
            val imageRef = storageRef.storage.getReference().child("$folder/$fileName.jpg")

            val uploadTask = imageRef.putFile(imageUri)

            // Cancel Firebase upload if coroutine is cancelled
            continuation.invokeOnCancellation {
                uploadTask.cancel()
                Log.d("Storage", "Upload cancelled for $fileName")
            }

            uploadTask.addOnSuccessListener {
                imageRef.downloadUrl.addOnSuccessListener { downloadUri ->
                    if (continuation.isActive) {
                        continuation.resume(downloadUri.toString())
                    }
                }.addOnFailureListener { e ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(e)
                    }
                }
            }.addOnFailureListener { e ->
                Log.e("Storage", "Image upload failed", e)
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }
        }
    }
}