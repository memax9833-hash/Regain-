package com.regain.focus.ui.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.drawable.Drawable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.regain.focus.data.local.AppDatabase
import com.regain.focus.data.local.entity.BlockedAppEntity
import com.regain.focus.data.local.entity.FocusSessionEntity
import com.regain.focus.data.local.entity.ScheduleEntity
import com.regain.focus.data.local.entity.UserStatsEntity
import com.regain.focus.receiver.ScheduleAlarmScheduler
import com.regain.focus.service.BlockingPolicyStore
import com.regain.focus.service.FocusTimerService
import com.regain.focus.service.FocusTimerState
import com.regain.focus.util.DailyUsageSummary
import com.regain.focus.util.PermissionHelper
import com.regain.focus.util.PermissionStatus
import com.regain.focus.util.UsageTrackerHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppControlItem(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val usedMinutesToday: Int,
    val dailyLimitMinutes: Int,
    val isBlocked: Boolean
)

data class RegainUiState(
    val isLoading: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val permissions: PermissionStatus = PermissionStatus(
        usageAccessGranted = false,
        accessibilityGranted = false,
        overlayGranted = false,
        batteryOptimizationIgnored = false,
        deviceAdminActive = false,
        notificationsGranted = true,
        exactAlarmGranted = true
    ),
    val dailyGoalMinutes: Int = 240,
    val totalScreenTimeMinutes: Int = 0,
    val pickupCount: Int = 0,
    val weeklyHistory: List<DailyUsageSummary> = emptyList(),
    val appItems: List<AppControlItem> = emptyList(),
    val topUsedApps: List<AppControlItem> = emptyList(),
    val schedules: List<ScheduleEntity> = emptyList(),
    val focusSessions: List<FocusSessionEntity> = emptyList(),
    val userStats: UserStatsEntity = UserStatsEntity(),
    val timerState: FocusTimerState = FocusTimerState(),
    val blockYouTubeShorts: Boolean = true,
    val blockInstagramReels: Boolean = true,
    val blockSnapchatSpotlight: Boolean = true,
    val mindfulPauseEnabled: Boolean = true,
    val shortFormBlocksToday: Int = 0,
    val bypassCountToday: Int = 0,
    val searchQuery: String = ""
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = AppDatabase.getInstance(appContext)
    private val policyStore = BlockingPolicyStore.getInstance(appContext)
    private val uiPrefs = appContext.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        RegainUiState(
            onboardingCompleted = uiPrefs.getBoolean(KEY_ONBOARDING_DONE, false),
            dailyGoalMinutes = uiPrefs.getInt(KEY_DAILY_GOAL_MINUTES, DEFAULT_DAILY_GOAL_MINUTES)
        )
    )
    val uiState: StateFlow<RegainUiState> = _uiState.asStateFlow()

    private var iconCache: Map<String, Drawable> = emptyMap()
    private var latestDbApps: List<BlockedAppEntity> = emptyList()
    private var latestUsageMinutes: Map<String, Int> = emptyMap()

    init {
        observeFlows()
        refreshAll()
    }

    private fun observeFlows() {
        viewModelScope.launch {
            FocusTimerService.timerState.collect { timer ->
                _uiState.update { it.copy(timerState = timer) }
            }
        }

        viewModelScope.launch {
            database.userStatsDao().observeStats().collect { stats ->
                val resolved = stats ?: UserStatsEntity()
                _uiState.update { it.copy(userStats = resolved) }
            }
        }

        viewModelScope.launch {
            database.blockedAppDao().observeAll().collect { apps ->
                latestDbApps = apps
                rebuildAppItems()
            }
        }

        viewModelScope.launch {
            database.scheduleDao().observeAll().collect { schedules ->
                _uiState.update { it.copy(schedules = schedules) }
            }
        }

        viewModelScope.launch {
            database.focusSessionDao().observeRecent(30).collect { sessions ->
                _uiState.update { it.copy(focusSessions = sessions) }
            }
        }

        viewModelScope.launch {
            policyStore.state.collect { policy ->
                _uiState.update { current ->
                    current.copy(
                        blockYouTubeShorts = policy.blockYouTubeShorts,
                        blockInstagramReels = policy.blockInstagramReels,
                        blockSnapchatSpotlight = policy.blockSnapchatSpotlight,
                        mindfulPauseEnabled = policy.mindfulPauseEnabled,
                        shortFormBlocksToday = policy.shortFormBlocksToday,
                        bypassCountToday = policy.bypassCountToday,
                        userStats = current.userStats.copy(
                            totalCoins = maxOf(current.userStats.totalCoins, policy.focusCoins),
                            isStrictModeActive = policy.strictModeActive
                        )
                    )
                }
            }
        }
    }

    fun refreshPermissions() {
        val status = PermissionHelper.getStatus(appContext)
        _uiState.update { it.copy(permissions = status) }
    }

    fun refreshAll() {
        refreshPermissions()
        viewModelScope.launch(Dispatchers.IO) {
            policyStore.refreshFromPrefs()
            database.syncRuntimePolicy(appContext)

            val installed = UsageTrackerHelper.getInstalledLaunchableApps(appContext)
            iconCache = installed.associate { it.packageName to it.icon }

            val snapshot = UsageTrackerHelper.getTodaySnapshot(appContext)
            latestUsageMinutes = snapshot.perAppUsage.associate { it.packageName to it.minutesUsed }

            // Upsert all installed apps into Room while preserving existing block/limit choices
            val existingByPkg = database.blockedAppDao().getAll().associateBy { it.packageName }
            val mergedEntities = installed.map { app ->
                val existing = existingByPkg[app.packageName]
                BlockedAppEntity(
                    packageName = app.packageName,
                    appName = app.appName,
                    isBlocked = existing?.isBlocked ?: false,
                    dailyLimitMinutes = existing?.dailyLimitMinutes ?: 0,
                    usedMinutesToday = latestUsageMinutes[app.packageName] ?: 0
                )
            }
            if (mergedEntities.isNotEmpty()) {
                database.blockedAppDao().upsertAll(mergedEntities)
            }

            latestDbApps = database.blockedAppDao().getAll()

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    totalScreenTimeMinutes = snapshot.totalScreenTimeMinutes,
                    pickupCount = snapshot.pickupCount,
                    weeklyHistory = snapshot.weeklyHistory
                )
            }
            rebuildAppItems()
        }
    }

    private fun rebuildAppItems() {
        val items = latestDbApps.map { entity ->
            AppControlItem(
                packageName = entity.packageName,
                appName = entity.appName,
                icon = iconCache[entity.packageName],
                usedMinutesToday = latestUsageMinutes[entity.packageName] ?: entity.usedMinutesToday,
                dailyLimitMinutes = entity.dailyLimitMinutes,
                isBlocked = entity.isBlocked
            )
        }
        val top5 = items
            .filter { it.usedMinutesToday > 0 }
            .sortedByDescending { it.usedMinutesToday }
            .take(5)

        _uiState.update {
            it.copy(
                appItems = items,
                topUsedApps = top5
            )
        }
    }

    fun completeOnboarding() {
        uiPrefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
        _uiState.update { it.copy(onboardingCompleted = true) }
        refreshAll()
    }

    fun reopenOnboarding() {
        _uiState.update { it.copy(onboardingCompleted = false) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setDailyGoalMinutes(minutes: Int) {
        val safe = minutes.coerceIn(30, 720)
        uiPrefs.edit().putInt(KEY_DAILY_GOAL_MINUTES, safe).apply()
        _uiState.update { it.copy(dailyGoalMinutes = safe) }
    }

    fun toggleAppBlocked(packageName: String, isBlocked: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            database.blockedAppDao().setBlocked(packageName, isBlocked)
            database.syncRuntimePolicy(appContext)
            ScheduleAlarmScheduler.triggerImmediateEvaluation(appContext)
        }
    }

    fun setAppDailyLimit(packageName: String, limitMinutes: Int) {
        val safe = limitMinutes.coerceIn(0, 600)
        viewModelScope.launch(Dispatchers.IO) {
            database.blockedAppDao().setDailyLimit(packageName, safe)
            database.syncRuntimePolicy(appContext)
        }
    }

    fun toggleYouTubeShorts(enabled: Boolean) {
        val policy = policyStore.current
        policyStore.setShortFormRules(
            blockShorts = enabled,
            blockReels = policy.blockInstagramReels,
            blockSpotlight = policy.blockSnapchatSpotlight
        )
    }

    fun toggleInstagramReels(enabled: Boolean) {
        val policy = policyStore.current
        policyStore.setShortFormRules(
            blockShorts = policy.blockYouTubeShorts,
            blockReels = enabled,
            blockSpotlight = policy.blockSnapchatSpotlight
        )
    }

    fun toggleSnapchatSpotlight(enabled: Boolean) {
        val policy = policyStore.current
        policyStore.setShortFormRules(
            blockShorts = policy.blockYouTubeShorts,
            blockReels = policy.blockInstagramReels,
            blockSpotlight = enabled
        )
    }

    fun toggleMindfulPause(enabled: Boolean) {
        policyStore.setMindfulPauseEnabled(enabled)
    }

    fun setStrictMode(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = database.userStatsDao().getStats() ?: UserStatsEntity()
            database.userStatsDao().upsert(current.copy(isStrictModeActive = enabled))
            policyStore.setStrictMode(enabled)
        }
    }

    fun startFocusSession(durationMinutes: Int, label: String = "Deep Focus") {
        FocusTimerService.start(appContext, durationMinutes, label)
    }

    fun pauseFocusSession() {
        FocusTimerService.pause(appContext)
    }

    fun resumeFocusSession() {
        FocusTimerService.resume(appContext)
    }

    fun stopFocusSessionEarly() {
        FocusTimerService.abandon(appContext)
    }

    fun addSchedule(
        title: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        daysOfWeek: Set<Int>
    ) {
        val encodedDays = daysOfWeek.sorted().joinToString(",").ifBlank { "1,2,3,4,5,6,7" }
        val cleanTitle = title.trim().ifBlank { "Focus Block" }
        viewModelScope.launch(Dispatchers.IO) {
            database.scheduleDao().insert(
                ScheduleEntity(
                    title = cleanTitle,
                    startTimeHour = startHour.coerceIn(0, 23),
                    startTimeMinute = startMinute.coerceIn(0, 59),
                    endTimeHour = endHour.coerceIn(0, 23),
                    endTimeMinute = endMinute.coerceIn(0, 59),
                    daysOfWeek = encodedDays,
                    isEnabled = true
                )
            )
            database.syncRuntimePolicy(appContext)
            ScheduleAlarmScheduler.triggerImmediateEvaluation(appContext)
        }
    }

    fun toggleSchedule(scheduleId: Long, isEnabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            database.scheduleDao().setEnabled(scheduleId, isEnabled)
            database.syncRuntimePolicy(appContext)
            ScheduleAlarmScheduler.triggerImmediateEvaluation(appContext)
        }
    }

    fun deleteSchedule(schedule: ScheduleEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            database.scheduleDao().delete(schedule)
            database.syncRuntimePolicy(appContext)
            ScheduleAlarmScheduler.triggerImmediateEvaluation(appContext)
        }
    }

    companion object {
        private const val UI_PREFS_NAME = "regain_ui_prefs"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_DAILY_GOAL_MINUTES = "daily_goal_minutes"
        private const val DEFAULT_DAILY_GOAL_MINUTES = 240
    }
}
