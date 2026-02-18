package com.darmasr.charity.di

import com.darmasr.charity.data.local.dao.GuestDao
import com.darmasr.charity.data.remote.RemoteConnectionAPI
import com.darmasr.charity.data.repository.StatisticsRepository
import com.darmasr.charity.repository.StatisticsRepositoryImpl
import com.google.firebase.database.FirebaseDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Sprint 16: Hilt module for Statistics dependencies
 *
 * Data comes from Google Sheets (via RemoteConnectionAPI)
 * Queue data comes from Firebase (real-time)
 */
@Module
@InstallIn(SingletonComponent::class)
object StatisticsModule {

    @Provides
    @Singleton
    fun provideStatisticsRepository(
        remoteConnectionAPI: RemoteConnectionAPI,
        firebaseDatabase: FirebaseDatabase,
        guestDao: GuestDao
    ): StatisticsRepository {
        return StatisticsRepositoryImpl(remoteConnectionAPI, firebaseDatabase, guestDao)
    }
}