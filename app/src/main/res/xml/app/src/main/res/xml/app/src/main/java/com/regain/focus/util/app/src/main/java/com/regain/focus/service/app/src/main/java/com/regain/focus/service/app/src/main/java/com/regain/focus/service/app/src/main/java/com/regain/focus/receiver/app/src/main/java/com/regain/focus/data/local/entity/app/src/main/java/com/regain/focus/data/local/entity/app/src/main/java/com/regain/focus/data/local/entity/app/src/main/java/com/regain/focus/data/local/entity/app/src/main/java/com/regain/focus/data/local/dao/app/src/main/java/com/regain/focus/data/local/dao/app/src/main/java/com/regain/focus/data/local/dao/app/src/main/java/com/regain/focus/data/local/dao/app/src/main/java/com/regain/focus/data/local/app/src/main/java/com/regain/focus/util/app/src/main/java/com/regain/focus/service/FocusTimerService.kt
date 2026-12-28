package com.regain.focus.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.regain.focus.data.local.AppDatabase
import com.regain.focus.data.local.entity.FocusSessionEntity
import com.regain.focus.data.local.entity.UserStatsEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

data class FocusTimerState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val sessionLabel: String = "Deep Focus",
    val durationMinutes: Int = 25,
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val coinsRewardPreview: Int = 50,
    val lastCompletedAtMs: Long = 0L,
    val lastAbandonedAtMs: Long = 0L
) {
    val progress: Float
        get() = if (totalSeconds > 0) {
            1f - (remainingSeconds.toFloat() / totalSeconds.toFloat())
        } else {
            0f
        }
}

class FocusTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null

    private lateinit var notificationManager: NotificationManager
    private lateinit var policyStore: BlockingPolicyStore
    private lateinit var database: AppDatabase

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        policyStore = BlockingPolicyStore.getInstance(this)
        database = AppDatabase.getInstance(this)
        createNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val durationMinutes = intent.getIntExtra(EXTRA_DURATION_MINUTES, 25).coerceIn(1, 240)
                val label = intent.getStringExtra(EXTRA_SESSION_LABEL)?.takeIf { it.isNotBlank() }
                    ?: "Deep Focus"
                startFocusSession(durationMinutes, label)
            }

            ACTION_PAUSE -> pauseFocusSession()
            ACTION_RESUME -> resumeFocusSession()
            ACTION_STOP_ABANDON -> abandonFocusSession()
        }
        return START_NOT_STICKY
    }

    private fun startFocusSession(durationMinutes: Int, label: String) {
        timerJob?.cancel()

        val totalSeconds = durationMinutes * 60
        val rewardPreview = calculateCoinsReward(durationMinutes)
        val endEpochMs = System.currentTimeMillis() + totalSeconds * 1_000L

        _timerState.value = FocusTimerState(
            isRunning = true,
            isPaused = false,
            sessionLabel = label,
            durationMinutes = durationMinutes,
            totalSeconds = totalSeconds,
            remainingSeconds = totalSeconds,
            coinsRewardPreview = rewardPreview
        )

        // Activate blocking rules immediately & clear any 5-minute bypasses
        policyStore.clearTempUnlocks()
        policyStore.setFocusSession(active = true, endEpochMs = endEpochMs)

        // Sync Room blocked apps list into policy store in background
        serviceScope.launch(Dispatchers.IO) {
            database.syncRuntimePolicy(applicationContext)
        }

        val notification = buildOngoingNotification(_timerState.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID_ONGOING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID_ONGOING, notification)
        }

        runCountdownLoop()
    }

    private fun pauseFocusSession() {
        val current = _timerState.value
        if (!current.isRunning || current.isPaused) return
        timerJob?.cancel()

        val updated = current.copy(isPaused = true)
        _timerState.value = updated
        notificationManager.notify(NOTIFICATION_ID_ONGOING, buildOngoingNotification(updated))
    }

    private fun resumeFocusSession() {
        val current = _timerState.value
        if (!current.isRunning || !current.isPaused) return

        val updatedEndMs = System.currentTimeMillis() + current.remainingSeconds * 1_000L
        policyStore.setFocusSession(active = true, endEpochMs = updatedEndMs)

        val updated = current.copy(isPaused = false)
        _timerState.value = updated
        notificationManager.notify(NOTIFICATION_ID_ONGOING, buildOngoingNotification(updated))
        runCountdownLoop()
    }

    private fun runCountdownLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (_timerState.value.isRunning && !_timerState.value.isPaused) {
                val remaining = _timerState.value.remainingSeconds
                if (remaining <= 0) {
                    completeFocusSession()
                    return@launch
                }

                delay(1_000L)

                val current = _timerState.value
                if (!current.isRunning || current.isPaused) return@launch

                val nextRemaining = (current.remainingSeconds - 1).coerceAtLeast(0)
                val updated = current.copy(remainingSeconds = nextRemaining)
                _timerState.value = updated
                notificationManager.notify(
                    NOTIFICATION_ID_ONGOING,
                    buildOngoingNotification(updated)
                )

                if (nextRemaining == 0) {
                    completeFocusSession()
                    return@launch
                }
            }
        }
    }

    private fun completeFocusSession() {
        timerJob?.cancel()
        val finished = _timerState.value
        val coinsEarned = finished.coinsRewardPreview
        val now = System.currentTimeMillis()

        policyStore.setFocusSession(active = false, endEpochMs = 0L)

        serviceScope.launch(Dispatchers.IO) {
            // Reconcile any coins earned from Mindful Pause overlay first
            val currentStats = database.userStatsDao().getStats() ?: UserStatsEntity()
            val runtimeCoins = policyStore.current.focusCoins
            val baseCoins = maxOf(currentStats.totalCoins, runtimeCoins)

            val updatedFocusMinutes = currentStats.totalFocusMinutes + finished.durationMinutes
            val updatedStreak = computeUpdatedStreak(
                currentStreak = currentStats.currentStreakDays,
                lastActiveEpochMs = currentStats.lastActiveEpochMs,
                nowEpochMs = now
            )
            val newTreeStage = UserStatsEntity.stageForFocusMinutes(updatedFocusMinutes)
            val newTotalCoins = baseCoins + coinsEarned

            database.focusSessionDao().insert(
                FocusSessionEntity(
                    date = now,
                    durationMinutes = finished.durationMinutes,
                    coinsEarned = coinsEarned,
                    completedSuccessfully = true
                )
            )

            database.userStatsDao().upsert(
                currentStats.copy(
                    totalCoins = newTotalCoins,
                    currentStreakDays = updatedStreak,
                    treeGrowthStage = newTreeStage,
                    totalFocusMinutes = updatedFocusMinutes,
                    lastActiveEpochMs = now,
                    isTreeWithered = false
                )
            )

            policyStore.setFocusCoins(newTotalCoins)
        }

        _timerState.value = FocusTimerState(
            isRunning = false,
            isPaused = false,
            durationMinutes = finished.durationMinutes,
            totalSeconds = finished.totalSeconds,
            remainingSeconds = 0,
            coinsRewardPreview = coinsEarned,
            lastCompletedAtMs = now
        )

        postResultNotification(
            title = "Focus Session Complete!",
            message = "You stayed focused for ${finished.durationMinutes} mins and earned +$coinsEarned Focus Coins."
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun abandonFocusSession() {
        timerJob?.cancel()
        val abandoned = _timerState.value
        val now = System.currentTimeMillis()

        policyStore.setFocusSession(active = false, endEpochMs = 0L)

        if (abandoned.isRunning) {
            serviceScope.launch(Dispatchers.IO) {
                val currentStats = database.userStatsDao().getStats() ?: UserStatsEntity()
                val runtimeCoins = policyStore.current.focusCoins
                val baseCoins = maxOf(currentStats.totalCoins, runtimeCoins)

                val elapsedMinutes = ((abandoned.totalSeconds - abandoned.remainingSeconds) / 60)
                    .coerceAtLeast(1)
                val loweredStage = (currentStats.treeGrowthStage - 1).coerceAtLeast(
                    UserStatsEntity.STAGE_SEED
                )

                database.focusSessionDao().insert(
                    FocusSessionEntity(
                        date = now,
                        durationMinutes = elapsedMinutes,
                        coinsEarned = 0,
                        completedSuccessfully = false
                    )
                )

                database.userStatsDao().upsert(
                    currentStats.copy(
                        totalCoins = baseCoins,
                        treeGrowthStage = loweredStage,
                        isTreeWithered = true
                    )
                )
            }

            postResultNotification(
                title = "Session Ended Early",
                message = "Your Focus Tree withered slightly. Complete your next session to restore it."
            )
        }

        _timerState.value = FocusTimerState(
            isRunning = false,
            isPaused = false,
            durationMinutes = abandoned.durationMinutes,
            totalSeconds = abandoned.durationMinutes * 60,
            remainingSeconds = abandoned.durationMinutes * 60,
            coinsRewardPreview = calculateCoinsReward(abandoned.durationMinutes),
            lastAbandonedAtMs = now
        )

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun computeUpdatedStreak(
        currentStreak: Int,
        lastActiveEpochMs: Long,
        nowEpochMs: Long
    ): Int {
        if (lastActiveEpochMs <= 0L) return 1

        val today = dayNumber(nowEpochMs)
        val lastDay = dayNumber(lastActiveEpochMs)
        return when {
            today == lastDay -> currentStreak.coerceAtLeast(1)
            today - lastDay == 1 -> currentStreak + 1
            else -> 1
        }
    }

    private fun dayNumber(epochMs: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        return cal.get(Calendar.YEAR) * 366 + cal.get(Calendar.DAY_OF_YEAR)
    }

    private fun buildOngoingNotification(state: FocusTimerState): Notification {
        val formattedTime = formatCountdown(state.remainingSeconds)
        val title = if (state.isPaused) {
            "${state.sessionLabel} • Paused"
        } else {
            "${state.sessionLabel} • $formattedTime"
        }
        val subtitle = if (state.isPaused) {
            "$formattedTime remaining • Resume to keep growing your tree"
        } else {
            "Blocking distractions • Reward: +${state.coinsRewardPreview} coins"
        }

        val openAppIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleActionIntent = Intent(this, FocusTimerService::class.java).apply {
            action = if (state.isPaused) ACTION_RESUME else ACTION_PAUSE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            REQUEST_TOGGLE,
            toggleActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FocusTimerService::class.java).apply {
            action = ACTION_STOP_ABANDON
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQUEST_ABANDON,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val progressPercent = (state.progress * 100).toInt().coerceIn(0, 100)

        return NotificationCompat.Builder(this, CHANNEL_ONGOING_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progressPercent, false)
            .setContentIntent(contentPendingIntent)
            .addAction(
                if (state.isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (state.isPaused) "Resume" else "Pause",
                togglePendingIntent
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "End Early",
                stopPendingIntent
            )
            .build()
    }

    private fun postResultNotification(title: String, message: String) {
        val openAppIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_RESULT_OPEN,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_RESULTS_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID_RESULT, notification)
    }

    private fun createNotificationChannels() {
        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING_ID,
            "Active Focus Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows your live focus session countdown while distracting apps are blocked."
            setShowBadge(false)
        }

        val resultChannel = NotificationChannel(
            CHANNEL_RESULTS_ID,
            "Focus Session Summary",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Alerts when a focus session completes or ends early."
        }

        notificationManager.createNotificationChannel(ongoingChannel)
        notificationManager.createNotificationChannel(resultChannel)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        timerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.regain.focus.action.FOCUS_START"
        const val ACTION_PAUSE = "com.regain.focus.action.FOCUS_PAUSE"
        const val ACTION_RESUME = "com.regain.focus.action.FOCUS_RESUME"
        const val ACTION_STOP_ABANDON = "com.regain.focus.action.FOCUS_STOP_ABANDON"

        const val EXTRA_DURATION_MINUTES = "extra_duration_minutes"
        const val EXTRA_SESSION_LABEL = "extra_session_label"

        private const val CHANNEL_ONGOING_ID = "focus_timer_ongoing"
        private const val CHANNEL_RESULTS_ID = "focus_timer_results"
        private const val NOTIFICATION_ID_ONGOING = 4001
        private const val NOTIFICATION_ID_RESULT = 4002

        private const val REQUEST_OPEN_APP = 100
        private const val REQUEST_TOGGLE = 101
        private const val REQUEST_ABANDON = 102
        private const val REQUEST_RESULT_OPEN = 103

        private val _timerState = MutableStateFlow(FocusTimerState())
        val timerState: StateFlow<FocusTimerState> = _timerState.asStateFlow()

        fun calculateCoinsReward(durationMinutes: Int): Int {
            return (durationMinutes * 2).coerceAtLeast(10)
        }

        fun formatCountdown(totalSeconds: Int): String {
            val safe = totalSeconds.coerceAtLeast(0)
            val hours = safe / 3600
            val minutes = (safe % 3600) / 60
            val seconds = safe % 60
            return if (hours > 0) {
                String.format("%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format("%02d:%02d", minutes, seconds)
            }
        }

        fun start(context: Context, durationMinutes: Int, label: String = "Deep Focus") {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DURATION_MINUTES, durationMinutes)
                putExtra(EXTRA_SESSION_LABEL, label)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_PAUSE
            }
            context.startService(intent)
        }

        fun resume(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_RESUME
            }
            context.startService(intent)
        }

        fun abandon(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_STOP_ABANDON
            }
            context.startService(intent)
        }
    }
}
