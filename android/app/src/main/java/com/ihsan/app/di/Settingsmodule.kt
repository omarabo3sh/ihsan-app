package com.ihsan.app.di

import com.ihsan.app.data.repository.SettingsRepository
import com.ihsan.app.repository.SettingsRepositoryImpl
import com.google.firebase.database.FirebaseDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt Module for Settings - Sprint 15
 */
@Module
@InstallIn(SingletonComponent::class)
object SettingsModule {

    @Provides
    @Singleton
    fun provideSettingsRepository(
        firebaseDatabase: FirebaseDatabase
    ): SettingsRepository {
        return SettingsRepositoryImpl(firebaseDatabase)
    }
}