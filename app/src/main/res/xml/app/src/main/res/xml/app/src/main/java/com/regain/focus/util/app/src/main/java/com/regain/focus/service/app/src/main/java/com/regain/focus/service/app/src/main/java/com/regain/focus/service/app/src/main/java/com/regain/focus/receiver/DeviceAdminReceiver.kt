package com.regain.focus.receiver

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.regain.focus.service.BlockingPolicyStore

/**
 * Prevents direct uninstallation of Regain Focus while active as a Device Administrator.
 * Combined with RegainAccessibilityService blocking com.android.settings during Strict Mode,
 * this protects active focus sessions and schedules from impulsive bypassing.
 */
class RegainDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        BlockingPolicyStore.getInstance(context).setDeviceAdminEnabled(true)
        Toast.makeText(
            context,
            "Uninstall protection enabled for Regain Focus.",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val policyStore = BlockingPolicyStore.getInstance(context)
        val policy = policyStore.current
        val sessionRunning = policyStore.isFocusSessionCurrentlyActive()

        return when {
            policy.strictModeActive -> {
                "Strict Mode is currently ACTIVE. Disabling Uninstall Protection now will " +
                    "weaken your Focus Guard and put your streak and Focus Garden at risk."
            }

            sessionRunning -> {
                "You have an active focus session running. Please finish your session before " +
                    "disabling Uninstall Protection."
            }

            policy.activeSchedulePackages.isNotEmpty() -> {
                "A scheduled focus block is currently active. Disabling protection now may " +
                    "interrupt your detox schedule."
            }

            else -> {
                "Disabling Device Admin allows Regain Focus to be uninstalled directly."
            }
        }
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        val policyStore = BlockingPolicyStore.getInstance(context)
        policyStore.setDeviceAdminEnabled(false)
        Toast.makeText(
            context,
            "Uninstall protection disabled.",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onPasswordChanged(context: Context, intent: Intent) {
        super.onPasswordChanged(context, intent)
    }
}
