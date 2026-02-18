package com.darmasr.charity.di

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.memoryCacheSettings
import com.google.firebase.firestore.persistentCacheSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FirestoreModule {

    @Provides
    @Singleton
    fun provideFirebaseFirestore(): FirebaseFirestore {
        val firestore = FirebaseFirestore.getInstance()

        // Configure Firestore settings using new API
        val settings = firestoreSettings {
            // Use persistent cache (enabled by default, but explicit is better)
            setLocalCacheSettings(persistentCacheSettings {
                // Cache size in bytes (100 MB)
                setSizeBytes(100 * 1024 * 1024)
            })
        }

        firestore.firestoreSettings = settings

        return firestore
    }
}