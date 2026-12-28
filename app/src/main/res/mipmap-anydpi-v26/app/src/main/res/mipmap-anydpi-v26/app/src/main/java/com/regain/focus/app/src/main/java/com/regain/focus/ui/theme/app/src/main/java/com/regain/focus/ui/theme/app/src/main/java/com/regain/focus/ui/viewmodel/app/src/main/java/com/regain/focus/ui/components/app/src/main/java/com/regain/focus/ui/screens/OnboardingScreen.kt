package com.regain.focus.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.regain.focus.ui.components.GlassCard
import com.regain.focus.ui.theme.RegainBackground
import com.regain.focus.ui.theme.RegainEmerald
import com.regain.focus.ui.theme.RegainIndigo
import com.regain.focus.ui.theme.RegainIndigoSoft
import com.regain.focus.ui.theme.RegainSurfaceBorder
import com.regain.focus.ui.theme.RegainTextMuted
import com.regain.focus.ui.theme.RegainTextPrimary
import com.regain.focus.ui.theme.RegainTextSecondary
import com.regain.focus.util.PermissionHelper
import com.regain.focus.util.PermissionStatus

@Composable
fun OnboardingScreen(
    permissions: PermissionStatus,
    onRefreshPermissions: () -> Unit,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }

    val progress = permissions.coreGrantedCount.toFloat() / permissions.coreTotalCount.toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(RegainBackground, Color(0xFF0D1426), RegainBackground)
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 32.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(listOf(RegainIndigo, RegainEmerald))
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Protect your focus",
            style = MaterialTheme.typography.headlineMedium,
            color = RegainTextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Enable these core Android permissions so Regain Focus can track screen time, block short-form feeds, and guard your sessions.",
            style = MaterialTheme.typography.bodyLarge,
            color = RegainTextSecondary
        )

        Spacer(modifier = Modifier.height(20.dp))

        GlassCard(padding = 16.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Setup Progress",
                    style = MaterialTheme.typography.titleMedium,
                    color = RegainTextPrimary
                )
                Text(
                    text = "${permissions.coreGrantedCount}/${permissions.coreTotalCount} granted",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (permissions.areCorePermissionsGranted) RegainEmerald else RegainIndigoSoft
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = RegainEmerald,
                trackColor = Color.White.copy(alpha = 0.08f),
                strokeCap = StrokeCap.Round
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        PermissionStepItem(
            icon = Icons.Rounded.QueryStats,
            title = "Usage Access",
            subtitle = "Tracks daily screen time, app limits, and phone pickups.",
            granted = permissions.usageAccessGranted,
            onClick = { PermissionHelper.openUsageAccessSettings(context) }
        )
        Spacer(modifier = Modifier.height(10.dp))

        PermissionStepItem(
            icon = Icons.Rounded.AccessibilityNew,
            title = "Accessibility Service",
            subtitle = "Enforces app blocks, Shorts/Reels blocker, and Strict Mode guard.",
            granted = permissions.accessibilityGranted,
            onClick = { PermissionHelper.openAccessibilitySettings(context) }
        )
        Spacer(modifier = Modifier.height(10.dp))

        PermissionStepItem(
            icon = Icons.Rounded.Layers,
            title = "Display Over Other Apps",
            subtitle = "Shows the 10-second Mindful Pause breathing overlay.",
            granted = permissions.overlayGranted,
            onClick = { PermissionHelper.openOverlaySettings(context) }
        )
        Spacer(modifier = Modifier.height(10.dp))

        PermissionStepItem(
            icon = Icons.Rounded.BatteryChargingFull,
            title = "Battery Optimization Exemption",
            subtitle = "Prevents Android from killing schedules and focus timers.",
            granted = permissions.batteryOptimizationIgnored,
            onClick = { PermissionHelper.requestIgnoreBatteryOptimizations(context) }
        )
        Spacer(modifier = Modifier.height(10.dp))

        PermissionStepItem(
            icon = Icons.Rounded.Shield,
            title = "Device Admin Protection",
            subtitle = "Blocks uninstalling the app during active Strict Mode.",
            granted = permissions.deviceAdminActive,
            onClick = { PermissionHelper.requestDeviceAdmin(context) }
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Spacer(modifier = Modifier.height(10.dp))
            PermissionStepItem(
                icon = Icons.Rounded.NotificationsActive,
                title = "Notifications (Recommended)",
                subtitle = "Displays your live Pomodoro timer and session rewards.",
                granted = permissions.notificationsGranted,
                onClick = {
                    if (permissions.notificationsGranted) {
                        PermissionHelper.openNotificationSettings(context)
                    } else {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        Button(
            onClick = onContinue,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (permissions.areCorePermissionsGranted) RegainEmerald else RegainIndigo,
                contentColor = if (permissions.areCorePermissionsGranted) Color(0xFF042F2E) else Color.White
            )
        ) {
            Text(
                text = if (permissions.areCorePermissionsGranted) {
                    "Enter Regain Focus"
                } else {
                    "Continue (${permissions.coreGrantedCount}/${permissions.coreTotalCount} Ready)"
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (!permissions.areCorePermissionsGranted) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = onRefreshPermissions,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    text = "Re-check permissions",
                    color = RegainTextMuted,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun PermissionStepItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (granted) {
                    RegainEmerald.copy(alpha = 0.08f)
                } else {
                    Color.White.copy(alpha = 0.04f)
                }
            )
            .border(
                width = 1.dp,
                color = if (granted) RegainEmerald.copy(alpha = 0.35f) else RegainSurfaceBorder,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    if (granted) RegainEmerald.copy(alpha = 0.2f) else RegainIndigo.copy(alpha = 0.18f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) RegainEmerald else RegainIndigoSoft,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = RegainTextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = RegainTextSecondary
            )
        }

        if (granted) {
            Text(
                text = "ON",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = RegainEmerald,
                modifier = Modifier.padding(start = 8.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Enable",
                tint = RegainTextMuted,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}
