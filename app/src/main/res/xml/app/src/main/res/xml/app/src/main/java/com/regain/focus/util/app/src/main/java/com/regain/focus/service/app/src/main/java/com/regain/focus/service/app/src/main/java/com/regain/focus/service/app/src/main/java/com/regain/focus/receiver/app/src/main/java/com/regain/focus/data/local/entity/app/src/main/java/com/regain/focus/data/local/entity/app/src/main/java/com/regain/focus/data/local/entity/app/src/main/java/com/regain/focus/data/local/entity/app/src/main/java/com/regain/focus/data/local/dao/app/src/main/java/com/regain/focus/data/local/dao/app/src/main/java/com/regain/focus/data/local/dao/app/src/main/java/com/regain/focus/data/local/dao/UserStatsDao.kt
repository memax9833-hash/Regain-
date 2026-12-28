package com.regain.focus.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.regain.focus.data.local.entity.UserStatsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserStatsDao {

    @Query("SELECT * FROM user_stats WHERE id = 1 LIMIT 1")
    fun observeStats(): Flow<UserStatsEntity?>

    @Query("SELECT * FROM user_stats WHERE id = 1 LIMIT 1")
    suspend fun getStats(): UserStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stats: UserStatsEntity)

    @Query("UPDATE user_stats SET totalCoins = :totalCoins WHERE id = 1")
    suspend fun updateTotalCoins(totalCoins: Int)

    @Query("UPDATE user_stats SET isStrictModeActive = :isActive WHERE id = 1")
    suspend fun setStrictMode(isActive: Boolean)

    @Query("UPDATE user_stats SET isTreeWithered = :isWithered, treeGrowthStage = :stage WHERE id = 1")
    suspend fun updateTreeState(stage: Int, isWithered: Boolean)
}
