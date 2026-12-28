package com.regain.focus.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val date: Long,
    val durationMinutes: Int,
    val coinsEarned: Int,
    val completedSuccessfully: Boolean
)
