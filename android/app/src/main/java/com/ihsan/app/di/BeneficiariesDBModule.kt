package com.ihsan.app.di

import android.content.Context
import androidx.room.Room
import com.ihsan.app.data.local.BeneficiariesDB
import com.ihsan.app.data.local.dao.AttendanceLogDao
import com.ihsan.app.data.local.dao.BeneficiariesListDao
import com.ihsan.app.data.local.dao.GroupDao
import com.ihsan.app.data.local.dao.GroupMealDao
import com.ihsan.app.data.local.dao.GuestDao
import com.ihsan.app.data.local.dao.QueueDao
import com.ihsan.app.data.local.dao.BranchDao
import com.ihsan.app.data.local.dao.StaffDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BeneficiariesDBModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): BeneficiariesDB {
        return Room.databaseBuilder(
            context,
            BeneficiariesDB::class.java,
            "charity_database"
        )
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    @Singleton
    fun provideBeneficiariesListDao(database: BeneficiariesDB): BeneficiariesListDao {
        return database.beneficiariesListDao()
    }

    @Provides
    @Singleton
    fun provideAttendanceLogDao(database: BeneficiariesDB): AttendanceLogDao {
        return database.attendanceLogDao()
    }

    @Provides
    @Singleton
    fun provideGroupDao(database: BeneficiariesDB): GroupDao {
        return database.groupDao()
    }

    @Provides
    @Singleton
    fun provideGroupMealDao(database: BeneficiariesDB): GroupMealDao {
        return database.groupMealDao()
    }

    @Provides
    @Singleton
    fun provideQueueDao(database: BeneficiariesDB): QueueDao {
        return database.queueDao()
    }

    @Provides
    @Singleton
    fun provideBranchDao(database: BeneficiariesDB): BranchDao {
        return database.branchDao()
    }

    @Provides
    @Singleton
    fun provideStaffDao(database: BeneficiariesDB): StaffDao {
        return database.staffDao()
    }

    @Provides
    @Singleton
    fun provideGuestDao(database: BeneficiariesDB): GuestDao {
        return database.guestDao()
    }
}