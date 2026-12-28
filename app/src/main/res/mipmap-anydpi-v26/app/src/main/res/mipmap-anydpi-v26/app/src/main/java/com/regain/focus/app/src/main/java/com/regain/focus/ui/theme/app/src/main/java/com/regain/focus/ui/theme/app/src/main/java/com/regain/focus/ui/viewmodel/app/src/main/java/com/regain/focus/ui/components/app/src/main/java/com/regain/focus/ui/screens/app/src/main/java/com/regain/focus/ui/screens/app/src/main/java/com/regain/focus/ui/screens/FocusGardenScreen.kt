package com.regain.focus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.regain.focus.data.local.entity.UserStatsEntity
import com.regain.focus.service.FocusTimerService
import com.regain.focus.ui.components.FocusTreeArtwork
import com.regain.focus.ui.components.GlassCard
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
import com.regain.focus.util.PermissionHelper

@Composable
fun FocusGardenScreen(
    state: RegainUiState,
    onStartSession: (Int, String) -> Unit,
    onPauseSession: () -> Unit,
    onResumeSession: () -> Unit,
    onStopEarly: () -> Unit,
    onToggleStrictMode: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var selectedMinutes by remember { mutableIntStateOf(25) }
    var showStopConfirm by remember { mutableStateOf(false) }
    var showStrictConfirm by remember { mutableStateOf(false) }

    val timer = state.timerState
    val stats = state.userStats
    val stageName = UserStatsEntity.stageLabel(stats.treeGrowthStage)
    val nextStageMinutes = when (stats.treeGrowthStage) {
        UserStatsEntity.STAGE_SEED -> 60
        UserStatsEntity.STAGE_SPROUT -> 300
        UserStatsEntity.STAGE_SAPLING -> 900
        else -> 900
    }
    val growthProgress = (stats.totalFocusMinutes.toFloat() / nextStageMinutes.toFloat())
        .coerceIn(0f, 1f)

    val presets = listOf(15, 25, 45, 60, 90)

    if (showStopConfirm) {
        AlertDialog(
            onDismissRequest = { showStopConfirm = false },
            containerColor = Color(0xFF131B2E),
            title = { Text("End session early?", color = RegainTextPrimary) },
            text = {
                Text(
                    "Ending early will wither your Focus Tree and forfeit this session's coins.",
                    color = RegainTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showStopConfirm = false
                    onStopEarly()
                }) {
                    Text("End Early", color = RegainRose, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopConfirm = false }) {
                    Text("Keep Focusing", color = RegainEmerald)
                }
            }
        )
    }

    if (showStrictConfirm) {
        AlertDialog(
            onDismissRequest = { showStrictConfirm = false },
            containerColor = Color(0xFF131B2E),
            title = { Text("Enable Strict Mode?", color = RegainTextPrimary) },
            text = {
                Text(
                    "Strict Mode hides the 5-minute bypass button on blocked apps and blocks access to Android Settings so permissions cannot be disabled.",
                    color = RegainTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showStrictConfirm = false
                    if (!PermissionHelper.isDeviceAdminActive(context)) {
                        PermissionHelper.requestDeviceAdmin(context)
                    }
                    onToggleStrictMode(true)
                }) {
                    Text("Lock In", color = RegainAmber, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStrictConfirm = false }) {
                    Text("Cancel", color = RegainTextSecondary)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RegainBackground),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header with Streak & Coins badges
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Focus Garden",
                    style = MaterialTheme.typography.headlineMedium,
                    color = RegainTextPrimary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBadge(
                        icon = Icons.Rounded.LocalFireDepartment,
                        value = "${stats.currentStreakDays}d",
                        tint = RegainAmber
                    )
                    StatBadge(
                        icon = Icons.Rounded.MonetizationOn,
                        value = stats.totalCoins.toString(),
                        tint = RegainEmerald
                    )
                }
            }
        }

        // Virtual Focus Tree Display
        item {
            GlassCard(padding = 18.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    FocusTreeArtwork(
                        stage = stats.treeGrowthStage,
                        isWithered = stats.isTreeWithered,
                        modifier = Modifier.size(195.dp)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = stageName,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (stats.isTreeWithered) RegainAmber else RegainEmerald
                    )
                    Text(
                        text = if (stats.isTreeWithered) {
                            "Withered • Complete a focus session to revive"
                        } else if (stats.treeGrowthStage == UserStatsEntity.STAGE_BLOOMING_TREE) {
                            "Fully grown • ${formatMinutesCompact(stats.totalFocusMinutes)} focused"
                        } else {
                            "${formatMinutesCompact(stats.totalFocusMinutes)} / ${formatMinutesCompact(nextStageMinutes)} to next stage"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = RegainTextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    LinearProgressIndicator(
                        progress = { growthProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                        color = if (stats.isTreeWithered) RegainAmber else RegainEmerald,
                        trackColor = Color.White.copy(alpha = 0.08f),
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }

        // Pomodoro Timer Card
        item {
            GlassCard(padding = 20.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (timer.isRunning) {
                            if (timer.isPaused) "SESSION PAUSED" else "FOCUS ACTIVE"
                        } else {
                            "POMODORO TIMER"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (timer.isRunning) RegainEmerald else RegainIndigoSoft,
                        letterSpacing = 1.4.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = if (timer.isRunning) {
                            FocusTimerService.formatCountdown(timer.remainingSeconds)
                        } else {
                            FocusTimerService.formatCountdown(selectedMinutes * 60)
                        },
                        fontSize = 52.sp,
                        fontWeight = FontWeight.Bold,
                        color = RegainTextPrimary
                    )

                    val rewardPreview = if (timer.isRunning) {
                        timer.coinsRewardPreview
                    } else {
                        FocusTimerService.calculateCoinsReward(selectedMinutes)
                    }
                    Text(
                        text = "Reward: +$rewardPreview Focus Coins",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RegainAmber
                    )

                    if (!timer.isRunning) {
                        Spacer(modifier = Modifier.height(16.dp))

                        // Quick presets selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { preset ->
                                val selected = preset == selectedMinutes
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) RegainIndigo else Color.White.copy(alpha = 0.05f)
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) RegainIndigoSoft else Color.White.copy(alpha = 0.08f),
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { selectedMinutes = preset }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${preset}m",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = if (selected) Color.White else RegainTextSecondary
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Slider(
                            value = selectedMinutes.toFloat(),
                            onValueChange = { selectedMinutes = (it.toInt() / 5) * 5 },
                            valueRange = 5f..120f,
                            colors = SliderDefaults.colors(
                                thumbColor = RegainEmerald,
                                activeTrackColor = RegainIndigo,
                                inactiveTrackColor = Color.White.copy(alpha = 0.1f)
                            )
                        )
                    } else {
                        Spacer(modifier = Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { timer.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50)),
                            color = RegainIndigo,
                            trackColor = Color.White.copy(alpha = 0.08f),
                            strokeCap = StrokeCap.Round
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (!timer.isRunning) {
                        Button(
                            onClick = { onStartSession(selectedMinutes, "Deep Focus") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RegainEmerald,
                                contentColor = Color(0xFF042F2E)
                            )
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Start Focus Session",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (timer.isPaused) onResumeSession() else onPauseSession()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RegainIndigo,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(
                                    imageVector = if (timer.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (timer.isPaused) "Resume" else "Pause")
                            }

                            OutlinedButton(
                                onClick = { showStopConfirm = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    RegainRose.copy(alpha = 0.6f)
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RegainRose)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("End Early")
                            }
                        }
                    }
                }
            }
        }

        // Strict Mode Lock Card
        item {
            GlassCard(
                padding = 16.dp,
                containerColor = if (stats.isStrictModeActive) Color(0xFF281D0D) else Color(0xFF111827)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(RegainAmber.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (stats.isStrictModeActive) {
                                Icons.Rounded.Lock
                            } else {
                                Icons.Rounded.Warning
                            },
                            contentDescription = null,
                            tint = RegainAmber,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Strict Mode & Settings Lock",
                            style = MaterialTheme.typography.titleMedium,
                            color = RegainTextPrimary
                        )
                        Text(
                            text = "Blocks bypasses, Android Settings, and uninstallation.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RegainTextSecondary
                        )
                    }
                    Switch(
                        checked = stats.isStrictModeActive,
                        onCheckedChange = { enable ->
                            if (enable) {
                                showStrictConfirm = true
                            } else {
                                onToggleStrictMode(false)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = RegainAmber
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun StatBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    tint: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = value,
            color = RegainTextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}
