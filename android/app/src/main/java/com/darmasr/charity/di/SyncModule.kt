package com.darmasr.charity.di

import android.content.Context
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.AttendanceLogDao
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.BranchDao
import com.darmasr.charity.data.local.dao.GuestDao
import com.darmasr.charity.data.local.dao.GroupDao
import com.darmasr.charity.data.local.dao.QueueDao
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.LoginRepository
import com.darmasr.charity.data.repository.QueueRepository
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.data.repository.switchable.SwitchableLoginRepository
import com.darmasr.charity.data.sync.BeneficiariesSyncManager
import com.darmasr.charity.data.sync.EndOfDaySyncManager
import com.google.firebase.database.FirebaseDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt Module for Sync-related dependencies
 *
 * ARCHITECTURE UPDATE:
 * - SwitchableLoginRepository simplified: uses QueueRepository as single source of truth
 * - Removed: SettingsRepository, FirebaseDatabase, RemoteDataSource, AttendanceSyncRepository
 *   from SwitchableLoginRepository (no more attendance RTDB or Sheets writes)
 */
@Module
@InstallIn(SingletonComponent::class)
object SyncModule {

    @Provides
    @Singleton
    fun provideSharedPreferencesHandler(
        @ApplicationContext context: Context
    ): SharedPreferencesHandler {
        return SharedPreferencesHandler(context)
    }

    /**
     * Provide SwitchableLoginRepository
     *
     * ARCHITECTURE UPDATE:
     * - Queue (RTDB) is single source of truth for login/consume
     * - NO Sheets reads or writes during real-time operations
     * - Sheets sync only at EOD or export
     */
    @Provides
    @Singleton
    fun provideSwitchableLoginRepository(
        beneficiariesDao: BeneficiariesListDao,
        attendanceLogDao: AttendanceLogDao,
        queueDao: QueueDao,
        queueRepository: QueueRepository,
        sharedPreferencesHandler: SharedPreferencesHandler
    ): LoginRepository {
        return SwitchableLoginRepository(
            beneficiariesDao = beneficiariesDao,
            attendanceLogDao = attendanceLogDao,
            queueDao = queueDao,
            queueRepository = queueRepository,
            sharedPreferencesHandler = sharedPreferencesHandler
        )
    }

    /**
     * Provide BeneficiariesSyncManager
     * OPTIMIZED: Sheets → Room directly (no Firebase for beneficiaries, saves 2.6 GB/month)
     */
    @Provides
    @Singleton
    fun provideBeneficiariesSyncManager(
        @ApplicationContext context: Context,
        remoteDataSource: RemoteDataSource,
        beneficiariesDao: BeneficiariesListDao,
        groupDao: GroupDao,
        branchDao: BranchDao,
        sharedPreferencesHandler: SharedPreferencesHandler
    ): BeneficiariesSyncManager {
        return BeneficiariesSyncManager(
            context = context,
            remoteDataSource = remoteDataSource,
            beneficiariesDao = beneficiariesDao,
            groupDao = groupDao,
            branchDao = branchDao,
            sharedPreferencesHandler = sharedPreferencesHandler
        )
    }

    /**
     * Provide EndOfDaySyncManager
     * ARCHITECTURE UPDATE:
     * - Reads ALL branches from RTDB directly (not just selected branch)
     * - Marks records as syncedToSheets in RTDB + Room after export
     * - Syncs unsynced guests
     * - Only runs on owner devices (checked at sync time)
     */
    @Provides
    @Singleton
    fun provideEndOfDaySyncManager(
        @ApplicationContext context: Context,
        remoteDataSource: RemoteDataSource,
        attendanceLogDao: AttendanceLogDao,
        beneficiariesDao: BeneficiariesListDao,
        queueDao: QueueDao,
        guestDao: GuestDao,
        branchDao: BranchDao,
        sharedPreferencesHandler: SharedPreferencesHandler,
        queueRepository: QueueRepository,
        authRepository: AuthRepository,
        firebaseDatabase: FirebaseDatabase
    ): EndOfDaySyncManager {
        return EndOfDaySyncManager(
            context = context,
            remoteDataSource = remoteDataSource,
            attendanceLogDao = attendanceLogDao,
            beneficiariesDao = beneficiariesDao,
            queueDao = queueDao,
            guestDao = guestDao,
            branchDao = branchDao,
            sharedPreferencesHandler = sharedPreferencesHandler,
            queueRepository = queueRepository,
            authRepository = authRepository,
            firebaseDatabase = firebaseDatabase
        )
    }
}