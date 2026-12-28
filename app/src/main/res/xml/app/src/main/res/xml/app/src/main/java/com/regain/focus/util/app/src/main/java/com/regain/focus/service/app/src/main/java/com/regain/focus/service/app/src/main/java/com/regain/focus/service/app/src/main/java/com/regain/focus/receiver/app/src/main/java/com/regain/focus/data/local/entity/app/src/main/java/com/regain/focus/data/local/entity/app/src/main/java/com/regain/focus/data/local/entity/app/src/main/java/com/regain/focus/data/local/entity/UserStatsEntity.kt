package com.regain.focus.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Singleton row (id = 1) storing gamification progress and Strict Mode state.
 * [treeGrowthStage]: 0 = Seed, 1 = Sprout, 2 = Sapling, 3 = Blooming Tree.
 */
@Entity(tableName = "user_stats")
data class UserStatsEntity(
    @PrimaryKey
    val id: Int = SINGLETON_ID,
    val totalCoins: Int = 0,
    val currentStreakDays: Int = 0,
    val treeGrowthStage: Int = STAGE_SEED,
    val isStrictModeActive: Boolean = false,
    val totalFocusMinutes: Int = 0,
    val lastActiveEpochMs: Long = 0L,
    val isTreeWithered: Boolean = false
) {
    companion object {
        const val SINGLETON_ID = 1

        const val STAGE_SEED = 0
        const val STAGE_SPROUT = 1
        const val STAGE_SAPLING = 2
        const val STAGE_BLOOMING_TREE = 3

        fun stageForFocusMinutes(totalMinutes: Int): Int {
            return when {
                totalMinutes >= 900 -> STAGE_BLOOMING_TREE // 15+ hours
                totalMinutes >= 300 -> STAGE_SAPLING       // 5+ hours
                totalMinutes >= 60 -> STAGE_SPROUT         // 1+ hour
                else -> STAGE_SEED
            }
        }

        fun stageLabel(stage: Int): String {
            return when (stage) {
                STAGE_SEED -> "Seed"
                STAGE_SPROUT -> "Sprout"
                STAGE_SAPLING -> "Sapling"
                STAGE_BLOOMING_TREE -> "Blooming Tree"
                else -> "Seed"
            }
        }
    }
}
