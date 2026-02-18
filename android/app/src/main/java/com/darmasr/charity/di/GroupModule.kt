package com.darmasr.charity.di

import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.AttendanceLogDao
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.GroupDao
import com.darmasr.charity.data.local.dao.GroupMealDao
import com.darmasr.charity.data.local.dao.QueueDao
import com.darmasr.charity.data.repository.AttendanceSyncRepository
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.GroupRepository
import com.darmasr.charity.data.repository.GroupSyncRepository
import com.darmasr.charity.data.repository.LoginRepository
import com.darmasr.charity.data.repository.QueueRepository
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.repository.AttendanceSyncRepositoryImpl
import com.darmasr.charity.repository.GroupRepositoryImpl
import com.darmasr.charity.repository.GroupSyncRepositoryImpl
import com.darmasr.charity.repository.LoginRepositoryImpl
import com.darmasr.charity.repository.QueueRepositoryImpl
import com.google.firebase.database.FirebaseDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt Module for Group, Attendance, and Queue related dependencies
 *
 * PERFORMANCE FIX:
 * - AttendanceSyncRepository simplified (DataSourceMode removed)
 * - Status checks use correct data source (Room → Firebase → Sheets)
 */
@Module
@InstallIn(SingletonComponent::class)
object GroupModule {

    /**
     * PERFORMANCE FIX: Added SettingsRepository and FirebaseDatabase
     *
     * Now status checks:
     * 1. Check Room DB first (instant)
     * 2. If Firebase mode, check Firebase (fast ~200ms)
     * 3. Only check Sheets if Sheets mode and not in Room (slow 3-5s)
     */
    @Provides
    @Singleton
    fun provideAttendanceSyncRepository(
        remoteDataSource: RemoteDataSource,
        beneficiariesDao: BeneficiariesListDao,
        attendanceLogDao: AttendanceLogDao,
        firebaseDatabase: FirebaseDatabase,
        queueDao: QueueDao
    ): AttendanceSyncRepository {
        return AttendanceSyncRepositoryImpl(
            remoteDataSource = remoteDataSource,
            beneficiariesDao = beneficiariesDao,
            attendanceLogDao = attendanceLogDao,
            firebaseDatabase = firebaseDatabase,
            queueDao = queueDao
        )
    }

    @Provides
    @Singleton
    fun provideGroupSyncRepository(
        remoteDataSource: RemoteDataSource,
        groupDao: GroupDao,
        beneficiariesDao: BeneficiariesListDao,
        sharedPreferencesHandler: SharedPreferencesHandler
    ): GroupSyncRepository {
        return GroupSyncRepositoryImpl(
            remoteDataSource = remoteDataSource,
            groupDao = groupDao,
            beneficiariesDao = beneficiariesDao,
            sharedPreferencesHandler = sharedPreferencesHandler
        )
    }

    @Provides
    @Singleton
    fun provideGroupRepository(
        groupDao: GroupDao,
        groupMealDao: GroupMealDao,
        beneficiariesDao: BeneficiariesListDao,
        attendanceLogDao: AttendanceLogDao,
        groupSyncRepository: GroupSyncRepository,
        sharedPreferencesHandler: SharedPreferencesHandler,
        queueRepository: QueueRepository,
        authRepository: AuthRepository
    ): GroupRepository {
        return GroupRepositoryImpl(
            groupDao = groupDao,
            groupMealDao = groupMealDao,
            beneficiariesDao = beneficiariesDao,
            attendanceLogDao = attendanceLogDao,
            groupSyncRepository = groupSyncRepository,
            sharedPreferencesHandler = sharedPreferencesHandler,
            queueRepository = queueRepository,
            authRepository = authRepository
        )
    }

// ==================== QUEUE ====================

    @Provides
    @Singleton
    fun provideQueueRepository(
        firebaseDatabase: FirebaseDatabase,
        queueDao: QueueDao,
        beneficiariesDao: BeneficiariesListDao
    ): QueueRepository {
        return QueueRepositoryImpl(
            queueDao = queueDao,
            beneficiariesDao = beneficiariesDao,
            firebaseDatabase = firebaseDatabase
        )
    }

}