package com.regain.focus.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.regain.focus.data.local.entity.FocusSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FocusSessionDao {

    @Query("SELECT * FROM focus_sessions ORDER BY date DESC")
    fun observeAll(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions ORDER BY date DESC LIMIT :limit")
    fun observeRecent(limit: Int = 20): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions WHERE date >= :sinceEpochMs ORDER BY date DESC")
    suspend fun getSessionsSince(sinceEpochMs: Long): List<FocusSessionEntity>

    @Query("SELECT COALESCE(SUM(durationMinutes), 0) FROM focus_sessions WHERE completedSuccessfully = 1 AND date >= :sinceEpochMs")
    fun observeCompletedMinutesSince(sinceEpochMs: Long): Flow<Int>

    @Query("SELECT COALESCE(SUM(durationMinutes), 0) FROM focus_sessions WHERE completedSuccessfully = 1")
    suspend fun getTotalCompletedMinutes(): Int

    @Query("SELECT COUNT(*) FROM focus_sessions WHERE completedSuccessfully = 1")
    fun observeCompletedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: FocusSessionEntity): Long
}
