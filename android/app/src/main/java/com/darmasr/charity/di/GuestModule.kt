package com.darmasr.charity.di

import com.darmasr.charity.data.local.dao.GuestDao
import com.darmasr.charity.data.repository.GuestRepository
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.data.repository.switchable.SwitchableGuestRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Guest Module — Hilt DI
 *
 * Sprint G2: Added remoteDataSource injection for Sheets-based guest sync.
 *
 * SwitchableGuestRepository now needs both:
 *   - GuestDao (Room — instant local storage)
 *   - RemoteDataSource (Sheets — cross-device sync)
 */
@Module
@InstallIn(SingletonComponent::class)
object GuestModule {

    @Provides
    @Singleton
    fun provideSwitchableGuestRepository(
        guestDao: GuestDao,
        remoteDataSource: RemoteDataSource
    ): SwitchableGuestRepository {
        return SwitchableGuestRepository(
            guestDao = guestDao,
            remoteDataSource = remoteDataSource
        )
    }

    @Provides
    @Singleton
    fun provideGuestRepository(
        switchableGuestRepository: SwitchableGuestRepository
    ): GuestRepository {
        return switchableGuestRepository
    }
}