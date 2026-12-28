package com.regain.focus.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageStatsManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import androidx.core.content.ContextCompat

data class PermissionStatus(
    val usageAccessGranted: Boolean,
    val accessibilityGranted: Boolean,
    val overlayGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val deviceAdminActive: Boolean,
    val notificationsGranted: Boolean,
    val exactAlarmGranted: Boolean
) {
    val coreGrantedCount: Int
        get() = listOf(
            usageAccessGranted,
            accessibilityGranted,
            overlayGranted,
            batteryOptimizationIgnored,
            deviceAdminActive
        ).count { it }

    val coreTotalCount: Int = 5

    val areCorePermissionsGranted: Boolean
        get() = usageAccessGranted &&
            accessibilityGranted &&
            overlayGranted &&
            batteryOptimizationIgnored &&
            deviceAdminActive

    val areAllPermissionsGranted: Boolean
        get() = areCorePermissionsGranted && notificationsGranted && exactAlarmGranted
}

object PermissionHelper {

    private const val ACCESSIBILITY_SERVICE_CLASS =
        "com.regain.focus.service.AppBlockerAccessibilityService"
    private const val DEVICE_ADMIN_RECEIVER_CLASS =
        "com.regain.focus.receiver.FocusDeviceAdminReceiver"

    fun deviceAdminComponent(context: Context): ComponentName {
        return ComponentName(context, DEVICE_ADMIN_RECEIVER_CLASS)
    }

    fun accessibilityComponent(context: Context): ComponentName {
        return ComponentName(context, ACCESSIBILITY_SERVICE_CLASS)
    }

    fun getStatus(context: Context): PermissionStatus {
        return PermissionStatus(
            usageAccessGranted = hasUsageAccess(context),
            accessibilityGranted = isAccessibilityServiceEnabled(context),
            overlayGranted = hasOverlayPermission(context),
            batteryOptimizationIgnored = isBatteryOptimizationIgnored(context),
            deviceAdminActive = isDeviceAdminActive(context),
            notificationsGranted = hasNotificationPermission(context),
            exactAlarmGranted = canScheduleExactAlarms(context)
        )
    }

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }

        if (mode == AppOpsManager.MODE_ALLOWED) {
            return true
        }

        if (mode == AppOpsManager.MODE_DEFAULT) {
            val usageStatsManager =
                context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val stats = usageStatsManager.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                now - 60_000L * 60L,
                now
            )
            return !stats.isNullOrEmpty()
        }

        return false
    }

    fun openUsageAccessSettings(context: Context) {
        val scopedIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        val fallbackIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        launchSafely(context, scopedIntent, fallbackIntent)
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val accessibilityEnabled = try {
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED
            )
        } catch (_: Settings.SettingNotFoundException) {
            0
        }
        if (accessibilityEnabled != 1) return false

        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val expectedComponent = accessibilityComponent(context)
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)

        while (splitter.hasNext()) {
            val entry = splitter.next()
            val component = ComponentName.unflattenFromString(entry)
            if (component != null && component == expectedComponent) {
                return true
            }
        }
        return false
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        val fallback = Intent(Settings.ACTION_SETTINGS)
        launchSafely(context, intent, fallback)
    }

    fun hasOverlayPermission(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun openOverlaySettings(context: Context) {
        val scopedIntent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        val fallbackIntent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        launchSafely(context, scopedIntent, fallbackIntent)
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizations(context: Context) {
        if (isBatteryOptimizationIgnored(context)) return
        val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        launchSafely(context, directIntent, fallbackIntent)
    }

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(deviceAdminComponent(context))
    }

    fun buildDeviceAdminActivationIntent(
        context: Context,
        explanation: String = "Prevents uninstalling Regain Focus during active focus sessions and Strict Mode schedules."
    ): Intent {
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, deviceAdminComponent(context))
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, explanation)
        }
    }

    fun requestDeviceAdmin(
        context: Context,
        explanation: String = "Prevents uninstalling Regain Focus during active focus sessions and Strict Mode schedules."
    ) {
        val intent = buildDeviceAdminActivationIntent(context, explanation)
        val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS)
        launchSafely(context, intent, fallback)
    }

    fun deactivateDeviceAdmin(context: Context) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val component = deviceAdminComponent(context)
        if (dpm.isAdminActive(component)) {
            dpm.removeActiveAdmin(component)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        val fallback = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
        launchSafely(context, intent, fallback)
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            val fallback = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
            launchSafely(context, intent, fallback)
        }
    }

    private fun launchSafely(context: Context, primary: Intent, fallback: Intent) {
        val preparedPrimary = primary.apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(preparedPrimary)
        } catch (_: ActivityNotFoundException) {
            val preparedFallback = fallback.apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            try {
                context.startActivity(preparedFallback)
            } catch (_: ActivityNotFoundException) {
                val appDetails = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    if (context !is Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(appDetails)
            }
        }
    }
}
