package com.regain.focus.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.regain.focus.data.local.entity.BlockedAppEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedAppDao {

    @Query("SELECT * FROM blocked_apps ORDER BY isBlocked DESC, usedMinutesToday DESC, appName ASC")
    fun observeAll(): Flow<List<BlockedAppEntity>>

    @Query("SELECT * FROM blocked_apps ORDER BY isBlocked DESC, appName ASC")
    suspend fun getAll(): List<BlockedAppEntity>

    @Query("SELECT * FROM blocked_apps WHERE isBlocked = 1")
    suspend fun getBlockedApps(): List<BlockedAppEntity>

    @Query("SELECT * FROM blocked_apps WHERE dailyLimitMinutes > 0")
    suspend fun getAppsWithDailyLimits(): List<BlockedAppEntity>

    @Query("SELECT * FROM blocked_apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getByPackageName(packageName: String): BlockedAppEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(app: BlockedAppEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(apps: List<BlockedAppEntity>)

    @Query("UPDATE blocked_apps SET isBlocked = :isBlocked WHERE packageName = :packageName")
    suspend fun setBlocked(packageName: String, isBlocked: Boolean)

    @Query("UPDATE blocked_apps SET dailyLimitMinutes = :limitMinutes WHERE packageName = :packageName")
    suspend fun setDailyLimit(packageName: String, limitMinutes: Int)

    @Query("UPDATE blocked_apps SET usedMinutesToday = :usedMinutes WHERE packageName = :packageName")
    suspend fun updateUsedMinutes(packageName: String, usedMinutes: Int)

    @Query("UPDATE blocked_apps SET usedMinutesToday = 0")
    suspend fun resetAllDailyUsage()

    @Delete
    suspend fun delete(app: BlockedAppEntity)
}
