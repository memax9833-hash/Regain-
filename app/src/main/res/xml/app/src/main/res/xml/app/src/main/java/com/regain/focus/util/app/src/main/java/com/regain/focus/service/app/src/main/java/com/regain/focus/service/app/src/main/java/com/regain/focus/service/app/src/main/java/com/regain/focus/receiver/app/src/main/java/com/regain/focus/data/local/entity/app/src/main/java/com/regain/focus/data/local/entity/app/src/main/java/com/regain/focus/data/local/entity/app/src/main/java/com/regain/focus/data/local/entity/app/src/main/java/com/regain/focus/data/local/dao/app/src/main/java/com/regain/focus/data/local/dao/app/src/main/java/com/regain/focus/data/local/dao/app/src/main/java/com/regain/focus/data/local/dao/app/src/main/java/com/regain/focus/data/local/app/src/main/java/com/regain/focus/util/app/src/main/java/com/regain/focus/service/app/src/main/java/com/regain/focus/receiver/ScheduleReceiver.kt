package com.regain.focus.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.regain.focus.data.local.AppDatabase
import com.regain.focus.data.local.entity.ScheduleEntity
import com.regain.focus.util.UsageTrackerHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Evaluates recurring focus and bedtime detox schedules on AlarmManager boundaries,
 * syncs active blocking rules into BlockingPolicyStore, and queues the next boundary alarm.
 */
class ScheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val database = AppDatabase.getInstance(appContext)
                database.syncRuntimePolicy(appContext)

                val enabledSchedules = database.scheduleDao().getEnabled()
                ScheduleAlarmScheduler.scheduleNextBoundary(appContext, enabledSchedules)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/**
 * Restores all AlarmManager schedule triggers and periodic WorkManager monitoring
 * after device reboot or app update.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val database = AppDatabase.getInstance(appContext)
                database.syncRuntimePolicy(appContext)

                val enabledSchedules = database.scheduleDao().getEnabled()
                ScheduleAlarmScheduler.scheduleNextBoundary(appContext, enabledSchedules)
                ScheduleAlarmScheduler.ensurePeriodicWorker(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/**
 * Periodic WorkManager backup (every 15 mins) that keeps Room usage stats fresh,
 * reconciles Focus Coins earned from the overlay, and re-arms alarms if killed by OEM power savers.
 */
class ScheduleMonitorWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val database = AppDatabase.getInstance(applicationContext)

            // Refresh daily per-app usage minutes in Room
            val todayUsage = UsageTrackerHelper.getTodayUsageMinutesByPackage(applicationContext)
            if (todayUsage.isNotEmpty()) {
                val existingApps = database.blockedAppDao().getAll()
                for (app in existingApps) {
                    val usedMinutes = todayUsage[app.packageName] ?: 0
                    if (usedMinutes != app.usedMinutesToday) {
                        database.blockedAppDao().updateUsedMinutes(app.packageName, usedMinutes)
                    }
                }
            }

            // Reconcile coins & push active schedule/app blocks into AccessibilityService runtime store
            database.syncRuntimePolicy(applicationContext)

            // Re-arm next schedule boundary alarm
            val enabledSchedules = database.scheduleDao().getEnabled()
            ScheduleAlarmScheduler.scheduleNextBoundary(applicationContext, enabledSchedules)

            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object ScheduleAlarmScheduler {

    private const val ACTION_SCHEDULE_TICK = "com.regain.focus.action.SCHEDULE_TICK"
    private const val REQUEST_CODE_BOUNDARY = 7001
    private const val PERIODIC_WORK_NAME = "regain_schedule_monitor_work"

    fun ensurePeriodicWorker(context: Context) {
        val workRequest = PeriodicWorkRequestBuilder<ScheduleMonitorWorker>(
            15L,
            TimeUnit.MINUTES
        ).build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    /**
     * Immediately broadcasts a schedule evaluation tick (call after creating, editing,
     * toggling, or deleting a schedule).
     */
    fun triggerImmediateEvaluation(context: Context) {
        val intent = Intent(context.applicationContext, ScheduleReceiver::class.java).apply {
            action = ACTION_SCHEDULE_TICK
        }
        context.applicationContext.sendBroadcast(intent)
    }

    /**
     * Finds the earliest upcoming start or end boundary across all enabled schedules
     * and schedules an AlarmManager wakeup at that exact timestamp.
     */
    fun scheduleNextBoundary(context: Context, enabledSchedules: List<ScheduleEntity>) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildBoundaryPendingIntent(appContext)

        if (enabledSchedules.isEmpty()) {
            alarmManager.cancel(pendingIntent)
            return
        }

        val nowMs = System.currentTimeMillis()
        val nextTriggerMs = findNextBoundaryMillis(nowMs, enabledSchedules) ?: return

        val canUseExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canUseExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextTriggerMs,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextTriggerMs,
                pendingIntent
            )
        }
    }

    private fun findNextBoundaryMillis(
        nowMs: Long,
        schedules: List<ScheduleEntity>
    ): Long? {
        var earliestMs: Long? = null

        for (schedule in schedules) {
            val activeDays = schedule.parsedDays()
            if (activeDays.isEmpty()) continue

            val candidateTimes = listOf(
                schedule.startTimeHour to schedule.startTimeMinute,
                schedule.endTimeHour to schedule.endTimeMinute
            )

            // Look ahead up to 8 days to catch the earliest upcoming boundary
            for (dayOffset in 0..7) {
                for ((hour, minute) in candidateTimes) {
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = nowMs
                        add(Calendar.DAY_OF_YEAR, dayOffset)
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }

                    val candidateMs = cal.timeInMillis
                    if (candidateMs <= nowMs + 1_000L) continue

                    // Check if start/end applies on this weekday (for overnight end time, check previous day)
                    val isoDay = ScheduleEntity.calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
                    val startMins = schedule.startTimeHour * 60 + schedule.startTimeMinute
                    val endMins = schedule.endTimeHour * 60 + schedule.endTimeMinute
                    val isOvernightEnd = startMins > endMins &&
                        hour == schedule.endTimeHour &&
                        minute == schedule.endTimeMinute

                    val relevantDay = if (isOvernightEnd) {
                        if (isoDay == 1) 7 else isoDay - 1
                    } else {
                        isoDay
                    }

                    if (relevantDay in activeDays) {
                        if (earliestMs == null || candidateMs < earliestMs) {
                            earliestMs = candidateMs
                        }
                    }
                }
            }
        }

        return earliestMs
    }

    private fun buildBoundaryPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ScheduleReceiver::class.java).apply {
            action = ACTION_SCHEDULE_TICK
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_BOUNDARY,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
