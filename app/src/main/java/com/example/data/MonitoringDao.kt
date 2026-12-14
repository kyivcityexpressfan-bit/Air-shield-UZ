package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MonitoringDao {

    @Query("SELECT * FROM dispatcher_profile WHERE id = 1 LIMIT 1")
    fun observeProfile(): Flow<DispatcherProfileEntity?>

    @Query("SELECT * FROM dispatcher_profile WHERE id = 1 LIMIT 1")
    suspend fun getProfileOnce(): DispatcherProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: DispatcherProfileEntity)

    @Query("SELECT * FROM shift_runs ORDER BY score DESC, levelReached DESC LIMIT 50")
    fun observeTopRuns(): Flow<List<ShiftRunEntity>>

    @Query("SELECT * FROM shift_runs ORDER BY createdAtMs DESC LIMIT 50")
    fun observeRecentRuns(): Flow<List<ShiftRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShiftRun(run: ShiftRunEntity)
}
