package com.regain.focus.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Calendar

/**
 * Recurring focus or bedtime detox schedule.
 * [daysOfWeek] stores comma-separated ISO weekday numbers: 1=Mon, 2=Tue, ..., 7=Sun.
 * [targetPackages] stores optional comma-separated package names; empty means all blocked apps.
 */
@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val startTimeHour: Int,
    val startTimeMinute: Int,
    val endTimeHour: Int,
    val endTimeMinute: Int,
    val daysOfWeek: String = "1,2,3,4,5,6,7",
    val isEnabled: Boolean = true,
    val targetPackages: String = ""
) {
    fun parsedDays(): Set<Int> {
        return daysOfWeek
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()
    }

    fun parsedTargetPackages(): Set<String> {
        if (targetPackages.isBlank()) return emptySet()
        return targetPackages
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    /**
     * Evaluates whether this schedule is active at [calendar], properly handling
     * overnight ranges such as Sleep Mode (23:00 -> 07:00).
     */
    fun isActiveAt(calendar: Calendar): Boolean {
        if (!isEnabled) return false
        val activeDays = parsedDays()
        if (activeDays.isEmpty()) return false

        val nowMinutes = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        val startMinutes = startTimeHour * 60 + startTimeMinute
        val endMinutes = endTimeHour * 60 + endTimeMinute
        val todayIso = calendarDayToIso(calendar.get(Calendar.DAY_OF_WEEK))

        return if (startMinutes == endMinutes) {
            todayIso in activeDays
        } else if (startMinutes < endMinutes) {
            todayIso in activeDays && nowMinutes in startMinutes until endMinutes
        } else {
            // Overnight schedule: late-night segment belongs to today; post-midnight to yesterday
            val yesterdayIso = if (todayIso == 1) 7 else todayIso - 1
            (todayIso in activeDays && nowMinutes >= startMinutes) ||
                (yesterdayIso in activeDays && nowMinutes < endMinutes)
        }
    }

    fun formattedTimeRange(): String {
        return "${formatTime(startTimeHour, startTimeMinute)} - ${formatTime(endTimeHour, endTimeMinute)}"
    }

    companion object {
        fun calendarDayToIso(calendarDay: Int): Int {
            return when (calendarDay) {
                Calendar.MONDAY -> 1
                Calendar.TUESDAY -> 2
                Calendar.WEDNESDAY -> 3
                Calendar.THURSDAY -> 4
                Calendar.FRIDAY -> 5
                Calendar.SATURDAY -> 6
                Calendar.SUNDAY -> 7
                else -> 1
            }
        }

        fun formatTime(hour: Int, minute: Int): String {
            val h = hour % 24
            val amPm = if (h < 12) "AM" else "PM"
            val displayHour = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            return String.format("%d:%02d %s", displayHour, minute, amPm)
        }
    }
}
