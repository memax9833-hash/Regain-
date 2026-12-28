package com.regain.focus.service

import android.accessibilityservice.AccessibilityService
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

/**
 * Runtime policy snapshot read on the hot accessibility path.
 * Persisted in SharedPreferences for instant boot/restart availability without blocking
 * the main thread with SQLite queries. Phase 3's Room/DataStore layer syncs into this store.
 */
data class RuntimePolicyState(
    val strictModeActive: Boolean = false,
    val focusSessionActive: Boolean = false,
    val focusSessionEndMs: Long = 0L,
    val mindfulPauseEnabled: Boolean = true,
    val blockYouTubeShorts: Boolean = true,
    val blockInstagramReels: Boolean = true,
    val blockSnapchatSpotlight: Boolean = true,
    val blockedPackages: Set<String> = emptySet(),
    val activeSchedulePackages: Set<String> = emptySet(),
    val dailyLimitsMinutes: Map<String, Int> = emptyMap(),
    val focusCoins: Int = 0,
    val shortFormBlocksToday: Int = 0,
    val bypassCountToday: Int = 0
)

class BlockingPolicyStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val tempUnlockExpiryMs = ConcurrentHashMap<String, Long>()
    private val lastCoinRewardAtMs = ConcurrentHashMap<String, Long>()

    private val _state = MutableStateFlow(loadFromPrefs())
    val state: StateFlow<RuntimePolicyState> = _state.asStateFlow()

    val current: RuntimePolicyState
        get() = _state.value

    private fun loadFromPrefs(): RuntimePolicyState {
        ensureSameDayCounters()
        val rawLimits = prefs.getStringSet(KEY_DAILY_LIMITS, emptySet()).orEmpty()
        val parsedLimits = buildMap {
            for (entry in rawLimits) {
                val parts = entry.split(":", limit = 2)
                if (parts.size == 2) {
                    val minutes = parts[1].toIntOrNull()
                    if (minutes != null && minutes > 0) {
                        put(parts[0], minutes)
                    }
                }
            }
        }
        return RuntimePolicyState(
            strictModeActive = prefs.getBoolean(KEY_STRICT_MODE, false),
            focusSessionActive = prefs.getBoolean(KEY_FOCUS_ACTIVE, false),
            focusSessionEndMs = prefs.getLong(KEY_FOCUS_END_MS, 0L),
            mindfulPauseEnabled = prefs.getBoolean(KEY_MINDFUL_PAUSE, true),
            blockYouTubeShorts = prefs.getBoolean(KEY_BLOCK_SHORTS, true),
            blockInstagramReels = prefs.getBoolean(KEY_BLOCK_REELS, true),
            blockSnapchatSpotlight = prefs.getBoolean(KEY_BLOCK_SPOTLIGHT, true),
            blockedPackages = prefs.getStringSet(KEY_BLOCKED_PACKAGES, emptySet()).orEmpty().toSet(),
            activeSchedulePackages = prefs.getStringSet(KEY_SCHEDULE_PACKAGES, emptySet()).orEmpty().toSet(),
            dailyLimitsMinutes = parsedLimits,
            focusCoins = prefs.getInt(KEY_FOCUS_COINS, 0),
            shortFormBlocksToday = prefs.getInt(KEY_SHORT_FORM_BLOCKS, 0),
            bypassCountToday = prefs.getInt(KEY_BYPASS_COUNT, 0)
        )
    }

    private fun todayKey(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    private fun ensureSameDayCounters() {
        val today = todayKey()
        val savedDay = prefs.getInt(KEY_COUNTERS_DAY, -1)
        if (savedDay != today) {
            prefs.edit()
                .putInt(KEY_COUNTERS_DAY, today)
                .putInt(KEY_SHORT_FORM_BLOCKS, 0)
                .putInt(KEY_BYPASS_COUNT, 0)
                .apply()
        }
    }

    fun isFocusSessionCurrentlyActive(): Boolean {
        val snapshot = _state.value
        if (!snapshot.focusSessionActive) return false
        if (snapshot.focusSessionEndMs > 0L && System.currentTimeMillis() >= snapshot.focusSessionEndMs) {
            setFocusSession(active = false, endEpochMs = 0L)
            return false
        }
        return true
    }

    fun setStrictMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STRICT_MODE, enabled).apply()
        _state.value = _state.value.copy(strictModeActive = enabled)
    }

    fun setFocusSession(active: Boolean, endEpochMs: Long) {
        prefs.edit()
            .putBoolean(KEY_FOCUS_ACTIVE, active)
            .putLong(KEY_FOCUS_END_MS, if (active) endEpochMs else 0L)
            .apply()
        _state.value = _state.value.copy(
            focusSessionActive = active,
            focusSessionEndMs = if (active) endEpochMs else 0L
        )
    }

    fun setMindfulPauseEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MINDFUL_PAUSE, enabled).apply()
        _state.value = _state.value.copy(mindfulPauseEnabled = enabled)
    }

    fun setShortFormRules(
        blockShorts: Boolean,
        blockReels: Boolean,
        blockSpotlight: Boolean
    ) {
        prefs.edit()
            .putBoolean(KEY_BLOCK_SHORTS, blockShorts)
            .putBoolean(KEY_BLOCK_REELS, blockReels)
            .putBoolean(KEY_BLOCK_SPOTLIGHT, blockSpotlight)
            .apply()
        _state.value = _state.value.copy(
            blockYouTubeShorts = blockShorts,
            blockInstagramReels = blockReels,
            blockSnapchatSpotlight = blockSpotlight
        )
    }

    fun setBlockedPackages(packages: Set<String>) {
        val clean = packages.toSet()
        prefs.edit().putStringSet(KEY_BLOCKED_PACKAGES, clean).apply()
        _state.value = _state.value.copy(blockedPackages = clean)
    }

    fun setActiveSchedulePackages(packages: Set<String>) {
        val clean = packages.toSet()
        prefs.edit().putStringSet(KEY_SCHEDULE_PACKAGES, clean).apply()
        _state.value = _state.value.copy(activeSchedulePackages = clean)
    }

    fun setDailyLimits(limits: Map<String, Int>) {
        val filtered = limits.filterValues { it > 0 }
        val encoded = filtered.map { (pkg, mins) -> "$pkg:$mins" }.toSet()
        prefs.edit().putStringSet(KEY_DAILY_LIMITS, encoded).apply()
        _state.value = _state.value.copy(dailyLimitsMinutes = filtered)
    }

    fun setFocusCoins(coins: Int) {
        val safe = coins.coerceAtLeast(0)
        prefs.edit().putInt(KEY_FOCUS_COINS, safe).apply()
        _state.value = _state.value.copy(focusCoins = safe)
    }

    fun addFocusCoins(delta: Int): Int {
        val updated = (_state.value.focusCoins + delta).coerceAtLeast(0)
        prefs.edit().putInt(KEY_FOCUS_COINS, updated).apply()
        _state.value = _state.value.copy(focusCoins = updated)
        return updated
    }

    fun tryAwardMindfulCoins(packageName: String, amount: Int = MINDFUL_GO_BACK_REWARD): Boolean {
        val now = System.currentTimeMillis()
        val lastReward = lastCoinRewardAtMs[packageName] ?: 0L
        if (now - lastReward < COIN_REWARD_COOLDOWN_MS) {
            return false
        }
        lastCoinRewardAtMs[packageName] = now
        addFocusCoins(amount)
        return true
    }

    fun grantTempUnlock(packageName: String, durationMinutes: Int = 5) {
        ensureSameDayCounters()
        val expiry = System.currentTimeMillis() + durationMinutes * 60_000L
        tempUnlockExpiryMs[packageName] = expiry
        val nextBypass = _state.value.bypassCountToday + 1
        prefs.edit()
            .putInt(KEY_BYPASS_COUNT, nextBypass)
            .putLong(KEY_LAST_BYPASS_MS, System.currentTimeMillis())
            .apply()
        _state.value = _state.value.copy(bypassCountToday = nextBypass)
    }

    fun isTemporarilyUnlocked(packageName: String): Boolean {
        val expiry = tempUnlockExpiryMs[packageName] ?: return false
        if (System.currentTimeMillis() >= expiry) {
            tempUnlockExpiryMs.remove(packageName)
            return false
        }
        return true
    }

    fun clearTempUnlocks() {
        tempUnlockExpiryMs.clear()
    }

    fun incrementShortFormBlock() {
        ensureSameDayCounters()
        val next = _state.value.shortFormBlocksToday + 1
        prefs.edit().putInt(KEY_SHORT_FORM_BLOCKS, next).apply()
        _state.value = _state.value.copy(shortFormBlocksToday = next)
    }

    fun getLastBypassEpochMs(): Long = prefs.getLong(KEY_LAST_BYPASS_MS, 0L)

    fun isDeviceAdminEnabled(): Boolean = prefs.getBoolean(KEY_DEVICE_ADMIN_ENABLED, false)

    fun setDeviceAdminEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEVICE_ADMIN_ENABLED, enabled).apply()
    }

    fun refreshFromPrefs() {
        _state.value = loadFromPrefs()
    }

    companion object {
        private const val PREFS_NAME = "regain_blocking_policy"
        private const val KEY_STRICT_MODE = "strict_mode_active"
        private const val KEY_FOCUS_ACTIVE = "focus_session_active"
        private const val KEY_FOCUS_END_MS = "focus_session_end_ms"
        private const val KEY_MINDFUL_PAUSE = "mindful_pause_enabled"
        private const val KEY_BLOCK_SHORTS = "block_youtube_shorts"
        private const val KEY_BLOCK_REELS = "block_instagram_reels"
        private const val KEY_BLOCK_SPOTLIGHT = "block_snapchat_spotlight"
        private const val KEY_BLOCKED_PACKAGES = "blocked_packages"
        private const val KEY_SCHEDULE_PACKAGES = "active_schedule_packages"
        private const val KEY_DAILY_LIMITS = "daily_limits"
        private const val KEY_FOCUS_COINS = "focus_coins"
        private const val KEY_SHORT_FORM_BLOCKS = "short_form_blocks_today"
        private const val KEY_BYPASS_COUNT = "bypass_count_today"
        private const val KEY_LAST_BYPASS_MS = "last_bypass_epoch_ms"
        private const val KEY_COUNTERS_DAY = "counters_day_key"
        private const val KEY_DEVICE_ADMIN_ENABLED = "device_admin_enabled"

        const val MINDFUL_GO_BACK_REWARD = 10
        private const val COIN_REWARD_COOLDOWN_MS = 10 * 60_000L

        @Volatile
        private var instance: BlockingPolicyStore? = null

        fun getInstance(context: Context): BlockingPolicyStore {
            return instance ?: synchronized(this) {
                instance ?: BlockingPolicyStore(context.applicationContext).also { instance = it }
            }
        }
    }
}

class RegainAccessibilityService : AccessibilityService() {

    private lateinit var policyStore: BlockingPolicyStore
    private lateinit var overlayManager: OverlayManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val usageCache = ConcurrentHashMap<String, CachedUsage>()
    private var launcherPackages: Set<String> = emptySet()

    private var lastForegroundPackage: String? = null
    private var lastShortFormScanAtMs: Long = 0L
    private var lastShortFormBackAtMs: Long = 0L
    private var lastSettingsBlockAtMs: Long = 0L

    private data class CachedUsage(
        val minutesToday: Int,
        val fetchedAtMs: Long
    )

    private sealed class BlockDecision {
        data object Allowed : BlockDecision()
        data class Blocked(
            val reasonTitle: String,
            val reasonSubtitle: String,
            val isSettingsBlock: Boolean,
            val allowTempUnlock: Boolean
        ) : BlockDecision()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        policyStore = BlockingPolicyStore.getInstance(this)
        overlayManager = OverlayManager(this)
        launcherPackages = resolveLauncherPackages()
        serviceRef = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkgName = event.packageName?.toString() ?: return
        if (pkgName.isBlank()) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                handleWindowStateChanged(pkgName)
            }

            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                handleContentUpdate(pkgName)
            }
        }
    }

    private fun handleWindowStateChanged(pkgName: String) {
        // Never block ourselves, system UI, or home launchers.
        if (pkgName == packageName) {
            if (overlayManager.isShowing()) overlayManager.dismiss()
            lastForegroundPackage = pkgName
            return
        }

        if (pkgName in ALWAYS_IGNORED_PACKAGES || pkgName in launcherPackages) {
            if (overlayManager.isShowing()) overlayManager.dismiss()
            lastForegroundPackage = pkgName
            return
        }

        lastForegroundPackage = pkgName

        val policy = policyStore.current

        // 1. Strict Mode protection: immediately block Android Settings
        if (policy.strictModeActive && pkgName == SETTINGS_PACKAGE) {
            blockSettingsAttempt()
            return
        }

        // 2. Skip blocked-app evaluation if user currently has an active 5-minute unlock
        if (policyStore.isTemporarilyUnlocked(pkgName)) {
            if (overlayManager.currentPackage() == pkgName) {
                overlayManager.dismiss()
            }
            checkAndBlockShortFormFeed(pkgName, policy)
            return
        }

        // 3. Evaluate Focus Session / Active Schedule / Daily Limit blocks
        when (val decision = evaluateBlockDecision(pkgName, policy)) {
            is BlockDecision.Blocked -> {
                showBlockOverlay(
                    packageName = pkgName,
                    reasonTitle = decision.reasonTitle,
                    reasonSubtitle = decision.reasonSubtitle,
                    isSettingsBlock = decision.isSettingsBlock,
                    strictModeActive = !decision.allowTempUnlock,
                    countdownSeconds = if (policy.mindfulPauseEnabled && !decision.isSettingsBlock) {
                        MINDFUL_PAUSE_SECONDS
                    } else {
                        0
                    }
                )
            }

            BlockDecision.Allowed -> {
                if (overlayManager.isShowing() && overlayManager.currentPackage() != pkgName) {
                    overlayManager.dismiss()
                }
                checkAndBlockShortFormFeed(pkgName, policy)
            }
        }
    }

    private fun handleContentUpdate(pkgName: String) {
        if (pkgName == packageName || pkgName in ALWAYS_IGNORED_PACKAGES || pkgName in launcherPackages) {
            return
        }
        val policy = policyStore.current

        // Re-check Settings in case user arrived via task switcher / deep link
        if (policy.strictModeActive && pkgName == SETTINGS_PACKAGE) {
            val now = System.currentTimeMillis()
            if (now - lastSettingsBlockAtMs > SETTINGS_BLOCK_COOLDOWN_MS) {
                blockSettingsAttempt()
            }
            return
        }

        // Scan allowed apps for Shorts / Reels / Spotlight feeds
        if (!overlayManager.isShowing()) {
            checkAndBlockShortFormFeed(pkgName, policy)
        }
    }

    private fun blockSettingsAttempt() {
        lastSettingsBlockAtMs = System.currentTimeMillis()
        performGlobalAction(GLOBAL_ACTION_HOME)
        showBlockOverlay(
            packageName = SETTINGS_PACKAGE,
            reasonTitle = "Settings Locked",
            reasonSubtitle = "Strict Mode is active to protect your focus permissions.",
            isSettingsBlock = true,
            strictModeActive = true,
            countdownSeconds = 0
        )
    }

    private fun evaluateBlockDecision(
        pkgName: String,
        policy: RuntimePolicyState
    ): BlockDecision {
        val strict = policy.strictModeActive

        // Active Pomodoro / Focus session
        if (policyStore.isFocusSessionCurrentlyActive() && pkgName in policy.blockedPackages) {
            return BlockDecision.Blocked(
                reasonTitle = "Focus Session Active",
                reasonSubtitle = "Stay present until your session finishes.",
                isSettingsBlock = false,
                allowTempUnlock = !strict
            )
        }

        // Active Schedule (e.g., Study Hours / Bedtime Detox)
        if (pkgName in policy.activeSchedulePackages) {
            return BlockDecision.Blocked(
                reasonTitle = "Scheduled Focus Block",
                reasonSubtitle = "This app is paused during your active schedule.",
                isSettingsBlock = false,
                allowTempUnlock = !strict
            )
        }

        // Daily App Time Limit
        val limitMinutes = policy.dailyLimitsMinutes[pkgName]
        if (limitMinutes != null && limitMinutes > 0) {
            val usedMinutes = getUsageMinutesTodayCached(pkgName)
            if (usedMinutes >= limitMinutes) {
                return BlockDecision.Blocked(
                    reasonTitle = "Daily Limit Reached",
                    reasonSubtitle = "You've used ${usedMinutes}m of your ${limitMinutes}m limit today.",
                    isSettingsBlock = false,
                    allowTempUnlock = !strict
                )
            }
        }

        return BlockDecision.Allowed
    }

    private fun showBlockOverlay(
        packageName: String,
        reasonTitle: String,
        reasonSubtitle: String,
        isSettingsBlock: Boolean,
        strictModeActive: Boolean,
        countdownSeconds: Int
    ) {
        val appLabel = resolveAppLabel(packageName)
        val request = MindfulPauseRequest(
            packageName = packageName,
            appLabel = appLabel,
            reasonTitle = reasonTitle,
            reasonSubtitle = reasonSubtitle,
            strictModeActive = strictModeActive,
            isSettingsBlock = isSettingsBlock,
            countdownSeconds = countdownSeconds,
            rewardCoins = BlockingPolicyStore.MINDFUL_GO_BACK_REWARD
        )

        overlayManager.show(
            request = request,
            onGoBack = { shouldAttemptReward ->
                if (shouldAttemptReward && !isSettingsBlock) {
                    val awarded = policyStore.tryAwardMindfulCoins(
                        packageName = packageName,
                        amount = BlockingPolicyStore.MINDFUL_GO_BACK_REWARD
                    )
                    if (awarded) {
                        showToast("+${BlockingPolicyStore.MINDFUL_GO_BACK_REWARD} Focus Coins earned!")
                    }
                }
                performGlobalAction(GLOBAL_ACTION_HOME)
                overlayManager.dismiss()
            },
            onUnlockTemporarily = { unlockedPackage, durationMinutes ->
                policyStore.grantTempUnlock(unlockedPackage, durationMinutes)
                showToast("Unlocked for $durationMinutes mins")
                overlayManager.dismiss()
            }
        )
    }

    private fun checkAndBlockShortFormFeed(pkgName: String, policy: RuntimePolicyState) {
        val shouldScan = when (pkgName) {
            YOUTUBE_PACKAGE -> policy.blockYouTubeShorts
            INSTAGRAM_PACKAGE -> policy.blockInstagramReels
            SNAPCHAT_PACKAGE -> policy.blockSnapchatSpotlight
            else -> false
        }
        if (!shouldScan) return

        val now = System.currentTimeMillis()
        if (now - lastShortFormScanAtMs < SHORT_FORM_SCAN_INTERVAL_MS) return
        if (now - lastShortFormBackAtMs < SHORT_FORM_BACK_COOLDOWN_MS) return
        lastShortFormScanAtMs = now

        val root = rootInActiveWindow ?: return
        try {
            val detectedLabel = when (pkgName) {
                YOUTUBE_PACKAGE -> if (isYouTubeShortsOpen(root)) "YouTube Shorts" else null
                INSTAGRAM_PACKAGE -> if (isInstagramReelsOpen(root)) "Instagram Reels" else null
                SNAPCHAT_PACKAGE -> if (isSnapchatSpotlightOpen(root)) "Snapchat Spotlight" else null
                else -> null
            }

            if (detectedLabel != null) {
                lastShortFormBackAtMs = now
                policyStore.incrementShortFormBlock()
                performGlobalAction(GLOBAL_ACTION_BACK)
                showToast("$detectedLabel blocked to protect your focus")
            }
        } finally {
            safeRecycle(root)
        }
    }

    private fun isYouTubeShortsOpen(root: AccessibilityNodeInfo): Boolean {
        if (hasAnyViewId(root, YOUTUBE_SHORTS_VIEW_IDS)) return true

        // Fallback: check for selected "Shorts" tab combined with Shorts player cues
        val hasSelectedShortsTab = hasSelectedNodeWithDescription(root, "shorts")
        if (hasSelectedShortsTab && hasAnyContentDescriptionKeyword(root, YOUTUBE_SHORTS_DESC_CUES)) {
            return true
        }
        return false
    }

    private fun isInstagramReelsOpen(root: AccessibilityNodeInfo): Boolean {
        if (hasAnyViewId(root, INSTAGRAM_REELS_VIEW_IDS)) return true

        val hasSelectedReelsTab = hasSelectedNodeWithDescription(root, "reels")
        if (hasSelectedReelsTab && hasAnyContentDescriptionKeyword(root, INSTAGRAM_REELS_DESC_CUES)) {
            return true
        }
        return false
    }

    private fun isSnapchatSpotlightOpen(root: AccessibilityNodeInfo): Boolean {
        if (hasAnyViewId(root, SNAPCHAT_SPOTLIGHT_VIEW_IDS)) return true

        val hasSelectedSpotlight = hasSelectedNodeWithDescription(root, "spotlight")
        if (hasSelectedSpotlight) return true

        return hasAnyNodeWithExactText(root, "spotlight", maxDepth = 4) &&
            hasAnyContentDescriptionKeyword(root, SNAPCHAT_SPOTLIGHT_DESC_CUES)
    }

    private fun hasAnyViewId(root: AccessibilityNodeInfo, viewIds: List<String>): Boolean {
        for (id in viewIds) {
            val matches = try {
                root.findAccessibilityNodeInfosByViewId(id)
            } catch (_: Exception) {
                null
            } ?: continue

            var found = false
            for (node in matches) {
                if (node.isVisibleToUser) {
                    found = true
                }
                safeRecycle(node)
            }
            if (found) return true
        }
        return false
    }

    private fun hasSelectedNodeWithDescription(
        root: AccessibilityNodeInfo,
        keywordLower: String,
        maxDepth: Int = 6
    ): Boolean {
        var visited = 0
        fun dfs(node: AccessibilityNodeInfo?, depth: Int): Boolean {
            if (node == null || depth > maxDepth || visited > MAX_TREE_NODES) return false
            visited++
            val desc = node.contentDescription?.toString()?.trim()?.lowercase()
            if (desc != null && desc.contains(keywordLower) && node.isSelected && node.isVisibleToUser) {
                return true
            }
            val count = node.childCount
            for (i in 0 until count) {
                val child = node.getChild(i) ?: continue
                val matched = dfs(child, depth + 1)
                safeRecycle(child)
                if (matched) return true
            }
            return false
        }
        return dfs(root, 0)
    }

    private fun hasAnyNodeWithExactText(
        root: AccessibilityNodeInfo,
        textLower: String,
        maxDepth: Int = 5
    ): Boolean {
        var visited = 0
        fun dfs(node: AccessibilityNodeInfo?, depth: Int): Boolean {
            if (node == null || depth > maxDepth || visited > MAX_TREE_NODES) return false
            visited++
            val text = node.text?.toString()?.trim()?.lowercase()
            if (text == textLower && node.isVisibleToUser) {
                return true
            }
            val count = node.childCount
            for (i in 0 until count) {
                val child = node.getChild(i) ?: continue
                val matched = dfs(child, depth + 1)
                safeRecycle(child)
                if (matched) return true
            }
            return false
        }
        return dfs(root, 0)
    }

    private fun hasAnyContentDescriptionKeyword(
        root: AccessibilityNodeInfo,
        keywords: List<String>,
        maxDepth: Int = 7
    ): Boolean {
        var visited = 0
        fun dfs(node: AccessibilityNodeInfo?, depth: Int): Boolean {
            if (node == null || depth > maxDepth || visited > MAX_TREE_NODES) return false
            visited++
            val desc = node.contentDescription?.toString()?.lowercase()
            if (desc != null && node.isVisibleToUser) {
                for (keyword in keywords) {
                    if (desc.contains(keyword)) return true
                }
            }
            val count = node.childCount
            for (i in 0 until count) {
                val child = node.getChild(i) ?: continue
                val matched = dfs(child, depth + 1)
                safeRecycle(child)
                if (matched) return true
            }
            return false
        }
        return dfs(root, 0)
    }

    private fun getUsageMinutesTodayCached(pkgName: String): Int {
        val now = System.currentTimeMillis()
        val cached = usageCache[pkgName]
        if (cached != null && now - cached.fetchedAtMs < USAGE_CACHE_TTL_MS) {
            return cached.minutesToday
        }

        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val minutes = try {
            val usageStatsManager =
                getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val stats = usageStatsManager.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                startOfDay,
                now
            )
            val totalMs = stats
                ?.filter { it.packageName == pkgName }
                ?.sumOf { it.totalTimeInForeground }
                ?: 0L
            (totalMs / 60_000L).toInt()
        } catch (_: SecurityException) {
            0
        }

        usageCache[pkgName] = CachedUsage(minutesToday = minutes, fetchedAtMs = now)
        return minutes
    }

    private fun resolveAppLabel(pkgName: String): String {
        return try {
            val appInfo = packageManager.getApplicationInfo(pkgName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            pkgName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    private fun resolveLauncherPackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val flags = PackageManager.MATCH_DEFAULT_ONLY
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(flags.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, flags)
        }
        return resolveInfos.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    private fun showToast(message: String) {
        mainHandler.post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun safeRecycle(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    override fun onInterrupt() {
        if (::overlayManager.isInitialized) {
            overlayManager.dismiss()
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (::overlayManager.isInitialized) {
            overlayManager.dismiss()
        }
        serviceRef = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (::overlayManager.isInitialized) {
            overlayManager.dismiss()
        }
        serviceRef = null
        super.onDestroy()
    }

    companion object {
        private const val SETTINGS_PACKAGE = "com.android.settings"
        private const val YOUTUBE_PACKAGE = "com.google.android.youtube"
        private const val INSTAGRAM_PACKAGE = "com.instagram.android"
        private const val SNAPCHAT_PACKAGE = "com.snapchat.android"

        private const val MINDFUL_PAUSE_SECONDS = 10
        private const val SHORT_FORM_SCAN_INTERVAL_MS = 350L
        private const val SHORT_FORM_BACK_COOLDOWN_MS = 950L
        private const val SETTINGS_BLOCK_COOLDOWN_MS = 700L
        private const val USAGE_CACHE_TTL_MS = 5_000L
        private const val MAX_TREE_NODES = 120

        private val ALWAYS_IGNORED_PACKAGES = setOf(
            "com.android.systemui",
            "com.google.android.inputmethod.latin",
            "com.samsung.android.honeyboard",
            "com.touchtype.swiftkey",
            "com.android.phone",
            "com.google.android.dialer"
        )

        private val YOUTUBE_SHORTS_VIEW_IDS = listOf(
            "com.google.android.youtube:id/reel_player_page_container",
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_watch_fragment_root",
            "com.google.android.youtube:id/shorts_player_container",
            "com.google.android.youtube:id/reel_player_overlay_container",
            "com.google.android.youtube:id/reel_progress_bar"
        )

        private val YOUTUBE_SHORTS_DESC_CUES = listOf(
            "remix",
            "shorts player",
            "sound used in this short"
        )

        // Note: strictly targets Reels (clips_*) and intentionally avoids Stories (reel_viewer_root)
        private val INSTAGRAM_REELS_VIEW_IDS = listOf(
            "com.instagram.android:id/clips_viewer_view_pager",
            "com.instagram.android:id/clips_video_container",
            "com.instagram.android:id/clips_viewer_media_info",
            "com.instagram.android:id/clips_swipe_refresh_container"
        )

        private val INSTAGRAM_REELS_DESC_CUES = listOf(
            "reel by",
            "original audio",
            "remix this reel"
        )

        private val SNAPCHAT_SPOTLIGHT_VIEW_IDS = listOf(
            "com.snapchat.android:id/spotlight_container",
            "com.snapchat.android:id/spotlight_feed_container",
            "com.snapchat.android:id/spotlight_view_pager"
        )

        private val SNAPCHAT_SPOTLIGHT_DESC_CUES = listOf(
            "spotlight",
            "reply to spotlight",
            "spotlight snap"
        )

        @Volatile
        private var serviceRef: WeakReference<RegainAccessibilityService>? = null

        fun isServiceRunning(): Boolean = serviceRef?.get() != null

        fun triggerHomeAction(): Boolean {
            return serviceRef?.get()?.performGlobalAction(GLOBAL_ACTION_HOME) ?: false
        }

        fun dismissActiveOverlay() {
            serviceRef?.get()?.let { service ->
                if (service::overlayManager.isInitialized) {
                    service.overlayManager.dismiss()
                }
            }
        }
    }
}
