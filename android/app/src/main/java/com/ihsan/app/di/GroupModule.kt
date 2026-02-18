package com.ihsan.app.di

import com.ihsan.app.data.local.SharedPreferencesHandler
import com.ihsan.app.data.local.dao.AttendanceLogDao
import com.ihsan.app.data.local.dao.BeneficiariesListDao
import com.ihsan.app.data.local.dao.GroupDao
import com.ihsan.app.data.local.dao.GroupMealDao
import com.ihsan.app.data.local.dao.QueueDao
import com.ihsan.app.data.repository.AttendanceSyncRepository
import com.ihsan.app.data.repository.AuthRepository
import com.ihsan.app.data.repository.GroupRepository
import com.ihsan.app.data.repository.GroupSyncRepository
import com.ihsan.app.data.repository.LoginRepository
import com.ihsan.app.data.repository.QueueRepository
import com.ihsan.app.data.repository.RemoteDataSource
import com.ihsan.app.repository.AttendanceSyncRepositoryImpl
import com.ihsan.app.repository.GroupRepositoryImpl
import com.ihsan.app.repository.GroupSyncRepositoryImpl
import com.ihsan.app.repository.LoginRepositoryImpl
import com.ihsan.app.repository.QueueRepositoryImpl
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