package com.regain.focus.util

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable
)

data class AppUsageInfo(
    val packageName: String,
    val appName: String,
    val foregroundTimeMs: Long,
    val minutesUsed: Int,
    val icon: Drawable? = null
)

data class DailyUsageSummary(
    val dayStartEpochMs: Long,
    val dayLabel: String,
    val totalMinutes: Int,
    val pickupCount: Int,
    val isToday: Boolean
)

data class TodayUsageSnapshot(
    val totalScreenTimeMinutes: Int,
    val pickupCount: Int,
    val perAppUsage: List<AppUsageInfo>,
    val weeklyHistory: List<DailyUsageSummary>
)

object UsageTrackerHelper {

    private const val EVENT_ACTIVITY_RESUMED = 1
    private const val EVENT_ACTIVITY_PAUSED = 2
    private const val EVENT_SCREEN_INTERACTIVE = 15
    private const val EVENT_KEYGUARD_HIDDEN = 18
    private const val EVENT_ACTIVITY_STOPPED = 23

    private const val PICKUP_BURST_GAP_MS = 90_000L

    /**
     * Computes a full snapshot for the dashboard: today's total screen time,
     * pickup/unlock count, sorted per-app foreground time, and 7-day history.
     */
    fun getTodaySnapshot(context: Context): TodayUsageSnapshot {
        if (!PermissionHelper.hasUsageAccess(context)) {
            return TodayUsageSnapshot(
                totalScreenTimeMinutes = 0,
                pickupCount = 0,
                perAppUsage = emptyList(),
                weeklyHistory = buildEmptyWeeklyHistory()
            )
        }

        val now = System.currentTimeMillis()
        val startOfToday = startOfDayMillis(0)
        val installedApps = getInstalledLaunchableApps(context)
        val appMap = installedApps.associateBy { it.packageName }

        val todayReport = computeWindowUsage(
            context = context,
            startMs = startOfToday,
            endMs = now,
            allowedPackages = appMap.keys
        )

        val perAppList = todayReport.perAppMs
            .filterValues { it >= 60_000L }
            .map { (pkg, durationMs) ->
                val info = appMap[pkg]
                AppUsageInfo(
                    packageName = pkg,
                    appName = info?.appName ?: resolveAppLabelFallback(context, pkg),
                    foregroundTimeMs = durationMs,
                    minutesUsed = (durationMs / 60_000L).toInt(),
                    icon = info?.icon
                )
            }
            .sortedByDescending { it.foregroundTimeMs }

        val weekly = getWeeklyUsageHistory(context, appMap.keys)

        return TodayUsageSnapshot(
            totalScreenTimeMinutes = (todayReport.totalMs / 60_000L).toInt(),
            pickupCount = todayReport.pickupCount,
            perAppUsage = perAppList,
            weeklyHistory = weekly
        )
    }

    /**
     * Returns today's foreground minutes per package (for syncing into Room).
     */
    fun getTodayUsageMinutesByPackage(context: Context): Map<String, Int> {
        if (!PermissionHelper.hasUsageAccess(context)) return emptyMap()
        val now = System.currentTimeMillis()
        val startOfToday = startOfDayMillis(0)
        val launchablePackages = getInstalledLaunchableApps(context)
            .map { it.packageName }
            .toSet()

        val report = computeWindowUsage(
            context = context,
            startMs = startOfToday,
            endMs = now,
            allowedPackages = launchablePackages
        )
        return report.perAppMs.mapValues { (_, ms) -> (ms / 60_000L).toInt() }
    }

    /**
     * Returns today's total screen time in minutes across all launchable apps.
     */
    fun getTotalDailyScreenTimeMinutes(context: Context): Int {
        if (!PermissionHelper.hasUsageAccess(context)) return 0
        val now = System.currentTimeMillis()
        val startOfToday = startOfDayMillis(0)
        val launchablePackages = getInstalledLaunchableApps(context)
            .map { it.packageName }
            .toSet()
        val report = computeWindowUsage(context, startOfToday, now, launchablePackages)
        return (report.totalMs / 60_000L).toInt()
    }

    /**
     * Returns phone unlock / pickup count since local midnight.
     */
    fun getTodayPickupCount(context: Context): Int {
        if (!PermissionHelper.hasUsageAccess(context)) return 0
        val now = System.currentTimeMillis()
        val startOfToday = startOfDayMillis(0)
        val report = computeWindowUsage(context, startOfToday, now, allowedPackages = null)
        return report.pickupCount
    }

    /**
     * Returns daily usage summaries for the last 7 days (oldest first, today last).
     */
    fun getWeeklyUsageHistory(
        context: Context,
        allowedPackages: Set<String>? = null
    ): List<DailyUsageSummary> {
        if (!PermissionHelper.hasUsageAccess(context)) {
            return buildEmptyWeeklyHistory()
        }

        val resolvedAllowed = allowedPackages ?: getInstalledLaunchableApps(context)
            .map { it.packageName }
            .toSet()

        val dayFormatter = SimpleDateFormat("EEE", Locale.getDefault())
        val now = System.currentTimeMillis()
        val results = mutableListOf<DailyUsageSummary>()

        for (daysAgo in 6 downTo 0) {
            val dayStart = startOfDayMillis(-daysAgo)
            val dayEnd = if (daysAgo == 0) now else endOfDayMillis(-daysAgo)
            val report = computeWindowUsage(context, dayStart, dayEnd, resolvedAllowed)
            results += DailyUsageSummary(
                dayStartEpochMs = dayStart,
                dayLabel = dayFormatter.format(Date(dayStart)),
                totalMinutes = (report.totalMs / 60_000L).toInt(),
                pickupCount = report.pickupCount,
                isToday = daysAgo == 0
            )
        }
        return results
    }

    /**
     * Queries all user-installed launchable apps (excluding Regain Focus itself)
     * with display names and launcher icons.
     */
    fun getInstalledLaunchableApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val seenPackages = HashSet<String>()
        val apps = mutableListOf<InstalledAppInfo>()

        for (resolveInfo in resolveInfos) {
            val activityInfo = resolveInfo.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == context.packageName || !seenPackages.add(pkg)) continue

            val appName = try {
                resolveInfo.loadLabel(pm).toString()
            } catch (_: Exception) {
                pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            }

            val icon = try {
                resolveInfo.loadIcon(pm)
            } catch (_: Exception) {
                pm.defaultActivityIcon
            }

            apps += InstalledAppInfo(
                packageName = pkg,
                appName = appName,
                icon = icon
            )
        }

        return apps.sortedBy { it.appName.lowercase(Locale.getDefault()) }
    }

    private data class WindowUsageReport(
        val totalMs: Long,
        val perAppMs: Map<String, Long>,
        val pickupCount: Int
    )

    private fun computeWindowUsage(
        context: Context,
        startMs: Long,
        endMs: Long,
        allowedPackages: Set<String>?
    ): WindowUsageReport {
        if (endMs <= startMs) {
            return WindowUsageReport(0L, emptyMap(), 0)
        }

        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

        val events = try {
            usageStatsManager.queryEvents(startMs, endMs)
        } catch (_: SecurityException) {
            return WindowUsageReport(0L, emptyMap(), 0)
        } ?: return WindowUsageReport(0L, emptyMap(), 0)

        val event = UsageEvents.Event()
        val activeStartByPackage = HashMap<String, Long>()
        val durationByPackage = HashMap<String, Long>()

        var keyguardUnlockCount = 0
        var screenOnCount = 0
        var fallbackPickupCount = 0
        var lastForegroundEventMs = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: ""
            val timeMs = event.timeStamp

            when (event.eventType) {
                EVENT_KEYGUARD_HIDDEN -> {
                    keyguardUnlockCount++
                }

                EVENT_SCREEN_INTERACTIVE -> {
                    screenOnCount++
                }

                EVENT_ACTIVITY_RESUMED -> {
                    if (timeMs - lastForegroundEventMs > PICKUP_BURST_GAP_MS) {
                        fallbackPickupCount++
                    }
                    lastForegroundEventMs = timeMs

                    if (pkg.isNotEmpty() &&
                        pkg != context.packageName &&
                        (allowedPackages == null || pkg in allowedPackages)
                    ) {
                        if (!activeStartByPackage.containsKey(pkg)) {
                            activeStartByPackage[pkg] = timeMs.coerceIn(startMs, endMs)
                        }
                    }
                }

                EVENT_ACTIVITY_PAUSED,
                EVENT_ACTIVITY_STOPPED -> {
                    val sessionStart = activeStartByPackage.remove(pkg)
                    if (sessionStart != null && timeMs > sessionStart) {
                        val delta = (timeMs.coerceAtMost(endMs) - sessionStart).coerceAtLeast(0L)
                        durationByPackage[pkg] = (durationByPackage[pkg] ?: 0L) + delta
                    }
                }
            }
        }

        // Close any app still open in the foreground at endMs
        for ((pkg, sessionStart) in activeStartByPackage) {
            val delta = (endMs - sessionStart).coerceAtLeast(0L)
            if (delta > 0L) {
                durationByPackage[pkg] = (durationByPackage[pkg] ?: 0L) + delta
            }
        }

        val totalMs = durationByPackage.values.sum()
        val resolvedPickups = when {
            keyguardUnlockCount > 0 -> keyguardUnlockCount
            screenOnCount > 0 -> screenOnCount
            else -> fallbackPickupCount
        }

        return WindowUsageReport(
            totalMs = totalMs,
            perAppMs = durationByPackage,
            pickupCount = resolvedPickups
        )
    }

    private fun buildEmptyWeeklyHistory(): List<DailyUsageSummary> {
        val dayFormatter = SimpleDateFormat("EEE", Locale.getDefault())
        return (6 downTo 0).map { daysAgo ->
            val dayStart = startOfDayMillis(-daysAgo)
            DailyUsageSummary(
                dayStartEpochMs = dayStart,
                dayLabel = dayFormatter.format(Date(dayStart)),
                totalMinutes = 0,
                pickupCount = 0,
                isToday = daysAgo == 0
            )
        }
    }

    private fun resolveAppLabelFallback(context: Context, packageName: String): String {
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    fun startOfDayMillis(dayOffset: Int = 0): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun endOfDayMillis(dayOffset: Int): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }
}
