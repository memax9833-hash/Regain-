package com.regain.focus.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.regain.focus.data.local.entity.FocusSessionEntity
import com.regain.focus.ui.components.GlassCard
import com.regain.focus.ui.components.WeeklyScreenTimeBarChart
import com.regain.focus.ui.components.formatMinutesCompact
import com.regain.focus.ui.theme.RegainAmber
import com.regain.focus.ui.theme.RegainBackground
import com.regain.focus.ui.theme.RegainEmerald
import com.regain.focus.ui.theme.RegainIndigoSoft
import com.regain.focus.ui.theme.RegainRose
import com.regain.focus.ui.theme.RegainTextMuted
import com.regain.focus.ui.theme.RegainTextPrimary
import com.regain.focus.ui.theme.RegainTextSecondary
import com.regain.focus.ui.viewmodel.RegainUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InsightsScreen(
    state: RegainUiState
) {
    val history = state.weeklyHistory
    var selectedDayIndex by remember(history.size) {
        mutableIntStateOf((history.size - 1).coerceAtLeast(0))
    }

    val averageDailyMinutes = remember(history) {
        if (history.isEmpty()) 0 else history.sumOf { it.totalMinutes } / history.size
    }
    val totalWeeklyMinutes = remember(history) {
        history.sumOf { it.totalMinutes }
    }
    val selectedDay = history.getOrNull(selectedDayIndex)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RegainBackground),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Insights",
                    style = MaterialTheme.typography.headlineMedium,
                    color = RegainTextPrimary
                )
                Text(
                    text = "Your 7-day screen time trends and focus log",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RegainTextSecondary
                )
            }
        }

        // Summary Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InsightStatCard(
                    label = "Daily Avg",
                    value = formatMinutesCompact(averageDailyMinutes),
                    tint = RegainIndigoSoft,
                    modifier = Modifier.weight(1f)
                )
                InsightStatCard(
                    label = "7-Day Total",
                    value = formatMinutesCompact(totalWeeklyMinutes),
                    tint = RegainEmerald,
                    modifier = Modifier.weight(1f)
                )
                InsightStatCard(
                    label = "Bypasses",
                    value = state.bypassCountToday.toString(),
                    tint = if (state.bypassCountToday > 0) RegainAmber else RegainEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 7-Day Bar Chart Card
        item {
            GlassCard(padding = 18.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = RegainEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Last 7 Days",
                            style = MaterialTheme.typography.titleMedium,
                            color = RegainTextPrimary
                        )
                    }
                    Text(
                        text = "Goal: ${formatMinutesCompact(state.dailyGoalMinutes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = RegainAmber
                    )
                }

                if (selectedDay != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${if (selectedDay.isToday) "Today" else selectedDay.dayLabel}: " +
                            "${formatMinutesCompact(selectedDay.totalMinutes)} • ${selectedDay.pickupCount} pickups",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RegainTextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                WeeklyScreenTimeBarChart(
                    history = history,
                    goalMinutes = state.dailyGoalMinutes,
                    selectedIndex = selectedDayIndex,
                    onSelectDay = { selectedDayIndex = it }
                )
            }
        }

        // Focus Session History Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = RegainIndigoSoft,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Focus Session History",
                    style = MaterialTheme.typography.titleMedium,
                    color = RegainTextPrimary
                )
            }
        }

        if (state.focusSessions.isEmpty()) {
            item {
                GlassCard(padding = 18.dp) {
                    Text(
                        text = "No focus sessions yet. Complete your first Pomodoro on the Focus tab to start growing your tree!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RegainTextMuted
                    )
                }
            }
        } else {
            items(state.focusSessions, key = { it.id }) { session ->
                FocusSessionRow(session = session)
            }
        }
    }
}

@Composable
private fun InsightStatCard(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(padding = 14.dp, modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = RegainTextMuted
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = tint
        )
    }
}

@Composable
private fun FocusSessionRow(session: FocusSessionEntity) {
    val formatter = remember { SimpleDateFormat("MMM d • h:mm a", Locale.getDefault()) }
    val dateText = remember(session.date) { formatter.format(Date(session.date)) }

    GlassCard(padding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        if (session.completedSuccessfully) {
                            RegainEmerald.copy(alpha = 0.16f)
                        } else {
                            RegainRose.copy(alpha = 0.16f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (session.completedSuccessfully) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.Warning
                    },
                    contentDescription = null,
                    tint = if (session.completedSuccessfully) RegainEmerald else RegainRose,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (session.completedSuccessfully) {
                        "Completed • ${session.durationMinutes} min"
                    } else {
                        "Ended Early • ${session.durationMinutes} min"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = RegainTextPrimary
                )
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = RegainTextMuted
                )
            }

            Text(
                text = if (session.coinsEarned > 0) "+${session.coinsEarned}" else "0",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = if (session.coinsEarned > 0) RegainAmber else RegainTextMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}
