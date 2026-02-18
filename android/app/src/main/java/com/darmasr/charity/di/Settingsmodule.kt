package com.darmasr.charity.di

import com.darmasr.charity.data.repository.SettingsRepository
import com.darmasr.charity.repository.SettingsRepositoryImpl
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