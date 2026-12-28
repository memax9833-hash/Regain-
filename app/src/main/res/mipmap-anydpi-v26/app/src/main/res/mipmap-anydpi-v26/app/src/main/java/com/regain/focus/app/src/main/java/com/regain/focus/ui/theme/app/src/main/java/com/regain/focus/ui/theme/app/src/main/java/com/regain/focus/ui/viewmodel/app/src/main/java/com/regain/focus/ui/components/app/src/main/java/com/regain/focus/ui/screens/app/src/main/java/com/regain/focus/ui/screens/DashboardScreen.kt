package com.regain.focus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.regain.focus.ui.components.AppIconImage
import com.regain.focus.ui.components.GlassCard
import com.regain.focus.ui.components.ScreenTimeGoalRing
import com.regain.focus.ui.components.formatMinutesCompact
import com.regain.focus.ui.theme.RegainAmber
import com.regain.focus.ui.theme.RegainBackground
import com.regain.focus.ui.theme.RegainEmerald
import com.regain.focus.ui.theme.RegainIndigo
import com.regain.focus.ui.theme.RegainIndigoSoft
import com.regain.focus.ui.theme.RegainRose
import com.regain.focus.ui.theme.RegainTextMuted
import com.regain.focus.ui.theme.RegainTextPrimary
import com.regain.focus.ui.theme.RegainTextSecondary
import com.regain.focus.ui.viewmodel.RegainUiState

@Composable
fun DashboardScreen(
    state: RegainUiState,
    onRefresh: () -> Unit,
    onOpenPermissions: () -> Unit,
    onToggleYouTubeShorts: (Boolean) -> Unit,
    onToggleInstagramReels: (Boolean) -> Unit,
    onToggleSnapchatSpotlight: (Boolean) -> Unit,
    onToggleMindfulPause: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RegainBackground),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Regain Focus",
                        style = MaterialTheme.typography.headlineMedium,
                        color = RegainTextPrimary
                    )
                    Text(
                        text = if (state.userStats.isStrictModeActive) {
                            "Strict Mode active"
                        } else {
                            "Your mindful day at a glance"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.userStats.isStrictModeActive) RegainAmber else RegainTextSecondary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            tint = RegainTextSecondary
                        )
                    }
                    IconButton(onClick = onOpenPermissions) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Permissions",
                            tint = if (state.permissions.areCorePermissionsGranted) {
                                RegainEmerald
                            } else {
                                RegainAmber
                            }
                        )
                    }
                }
            }
        }

        // Permission reminder banner if missing core permissions
        if (!state.permissions.areCorePermissionsGranted) {
            item {
                GlassCard(
                    padding = 14.dp,
                    containerColor = Color(0xFF281D0D),
                    modifier = Modifier.clickable(onClick = onOpenPermissions)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = RegainAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Setup incomplete (${state.permissions.coreGrantedCount}/${state.permissions.coreTotalCount})",
                                style = MaterialTheme.typography.titleMedium,
                                color = RegainTextPrimary
                            )
                            Text(
                                text = "Tap to enable remaining blocking & tracking permissions.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = RegainTextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Hero Daily Screen Time Goal Ring + Stats Row
        item {
            GlassCard(padding = 20.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ScreenTimeGoalRing(
                        usedMinutes = state.totalScreenTimeMinutes,
                        goalMinutes = state.dailyGoalMinutes
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MiniMetricBox(
                            icon = Icons.Rounded.TouchApp,
                            label = "Pickups",
                            value = state.pickupCount.toString(),
                            tint = RegainIndigoSoft,
                            modifier = Modifier.weight(1f)
                        )
                        MiniMetricBox(
                            icon = Icons.Rounded.LocalFireDepartment,
                            label = "Streak",
                            value = "${state.userStats.currentStreakDays}d",
                            tint = RegainAmber,
                            modifier = Modifier.weight(1f)
                        )
                        MiniMetricBox(
                            icon = Icons.Rounded.MonetizationOn,
                            label = "Coins",
                            value = state.userStats.totalCoins.toString(),
                            tint = RegainEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Short-Form Video Blocker Quick Toggles
        item {
            GlassCard(padding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(RegainRose.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircle,
                                contentDescription = null,
                                tint = RegainRose,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Short-Form Video Shield",
                                style = MaterialTheme.typography.titleMedium,
                                color = RegainTextPrimary
                            )
                            Text(
                                text = "${state.shortFormBlocksToday} feeds blocked today",
                                style = MaterialTheme.typography.bodyMedium,
                                color = RegainTextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                QuickToggleRow(
                    title = "YouTube Shorts",
                    subtitle = "Auto-exit Shorts feed inside YouTube",
                    checked = state.blockYouTubeShorts,
                    onCheckedChange = onToggleYouTubeShorts
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                QuickToggleRow(
                    title = "Instagram Reels",
                    subtitle = "Blocks Reels while keeping DMs & Stories",
                    checked = state.blockInstagramReels,
                    onCheckedChange = onToggleInstagramReels
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                QuickToggleRow(
                    title = "Snapchat Spotlight",
                    subtitle = "Auto-exit Spotlight video feed",
                    checked = state.blockSnapchatSpotlight,
                    onCheckedChange = onToggleSnapchatSpotlight
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                QuickToggleRow(
                    title = "Mindful Pause Overlay",
                    subtitle = "10-second breathing prompt before opening blocked apps",
                    checked = state.mindfulPauseEnabled,
                    onCheckedChange = onToggleMindfulPause
                )
            }
        }

        // Top 5 Used Apps
        item {
            GlassCard(padding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Top 5 Apps Today",
                        style = MaterialTheme.typography.titleMedium,
                        color = RegainTextPrimary
                    )
                    Text(
                        text = "Live usage",
                        style = MaterialTheme.typography.labelMedium,
                        color = RegainEmerald
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (state.topUsedApps.isEmpty()) {
                    Text(
                        text = if (state.permissions.usageAccessGranted) {
                            "No significant foreground app usage recorded yet today."
                        } else {
                            "Grant Usage Access to see your most used apps."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = RegainTextMuted,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    val maxUsed = state.topUsedApps.maxOfOrNull { it.usedMinutesToday }?.coerceAtLeast(1) ?: 1
                    state.topUsedApps.forEachIndexed { index, app ->
                        val ratio = (app.usedMinutesToday.toFloat() / maxUsed.toFloat()).coerceIn(0.05f, 1f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconImage(
                                icon = app.icon,
                                contentDescription = app.appName,
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = app.appName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = RegainTextPrimary
                                        )
                                        if (app.isBlocked) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.Block,
                                                contentDescription = "Blocked",
                                                tint = RegainRose,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = formatMinutesCompact(app.usedMinutesToday),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (app.dailyLimitMinutes > 0 && app.usedMinutesToday >= app.dailyLimitMinutes) {
                                            RegainRose
                                        } else {
                                            RegainTextSecondary
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50)),
                                    color = if (app.dailyLimitMinutes > 0 && app.usedMinutesToday >= app.dailyLimitMinutes) {
                                        RegainRose
                                    } else {
                                        RegainIndigo
                                    },
                                    trackColor = Color.White.copy(alpha = 0.08f),
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }
                        if (index < state.topUsedApps.lastIndex) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniMetricBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = RegainTextPrimary
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = RegainTextMuted
        )
    }
}

@Composable
private fun QuickToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = RegainTextPrimary,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = RegainTextMuted
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = RegainEmerald,
                uncheckedThumbColor = RegainTextSecondary,
                uncheckedTrackColor = Color(0xFF1F2937)
            )
        )
    }
}
