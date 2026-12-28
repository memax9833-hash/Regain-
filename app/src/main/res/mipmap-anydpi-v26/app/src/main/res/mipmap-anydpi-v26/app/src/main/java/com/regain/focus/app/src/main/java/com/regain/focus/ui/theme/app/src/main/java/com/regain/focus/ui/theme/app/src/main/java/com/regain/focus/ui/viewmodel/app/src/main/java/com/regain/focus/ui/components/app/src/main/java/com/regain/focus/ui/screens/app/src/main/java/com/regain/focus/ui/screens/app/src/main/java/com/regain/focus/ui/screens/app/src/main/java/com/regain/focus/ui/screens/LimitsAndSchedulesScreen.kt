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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.regain.focus.data.local.entity.ScheduleEntity
import com.regain.focus.ui.components.AppIconImage
import com.regain.focus.ui.components.GlassCard
import com.regain.focus.ui.components.formatMinutesCompact
import com.regain.focus.ui.theme.RegainBackground
import com.regain.focus.ui.theme.RegainEmerald
import com.regain.focus.ui.theme.RegainIndigo
import com.regain.focus.ui.theme.RegainIndigoSoft
import com.regain.focus.ui.theme.RegainRose
import com.regain.focus.ui.theme.RegainSurfaceBorder
import com.regain.focus.ui.theme.RegainTextMuted
import com.regain.focus.ui.theme.RegainTextPrimary
import com.regain.focus.ui.theme.RegainTextSecondary
import com.regain.focus.ui.viewmodel.AppControlItem
import com.regain.focus.ui.viewmodel.RegainUiState

@Composable
fun LimitsAndSchedulesScreen(
    state: RegainUiState,
    onSearchChange: (String) -> Unit,
    onToggleAppBlocked: (String, Boolean) -> Unit,
    onSetAppLimit: (String, Int) -> Unit,
    onAddSchedule: (String, Int, Int, Int, Int, Set<Int>) -> Unit,
    onToggleSchedule: (Long, Boolean) -> Unit,
    onDeleteSchedule: (ScheduleEntity) -> Unit
) {
    var activeSubTab by remember { mutableIntStateOf(0) } // 0 = Apps, 1 = Schedules
    var editingLimitApp by remember { mutableStateOf<AppControlItem?>(null) }
    var showCreateScheduleDialog by remember { mutableStateOf(false) }

    editingLimitApp?.let { app ->
        DailyLimitDialog(
            app = app,
            onDismiss = { editingLimitApp = null },
            onSave = { minutes ->
                onSetAppLimit(app.packageName, minutes)
                editingLimitApp = null
            }
        )
    }

    if (showCreateScheduleDialog) {
        CreateScheduleDialog(
            onDismiss = { showCreateScheduleDialog = false },
            onSave = { title, startH, startM, endH, endM, days ->
                onAddSchedule(title, startH, startM, endH, endM, days)
                showCreateScheduleDialog = false
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RegainBackground)
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Limits & Rules",
                style = MaterialTheme.typography.headlineMedium,
                color = RegainTextPrimary
            )
            if (activeSubTab == 1) {
                Button(
                    onClick = { showCreateScheduleDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RegainIndigo)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Segmented sub-tab switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.05f))
                .padding(4.dp)
        ) {
            SegmentedOption(
                text = "App Limits (${state.appItems.size})",
                selected = activeSubTab == 0,
                onClick = { activeSubTab = 0 },
                modifier = Modifier.weight(1f)
            )
            SegmentedOption(
                text = "Schedules (${state.schedules.size})",
                selected = activeSubTab == 1,
                onClick = { activeSubTab = 1 },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (activeSubTab == 0) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search installed apps...", color = RegainTextMuted) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = RegainTextMuted)
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = RegainTextMuted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RegainIndigo,
                    unfocusedBorderColor = RegainSurfaceBorder,
                    focusedTextColor = RegainTextPrimary,
                    unfocusedTextColor = RegainTextPrimary,
                    focusedContainerColor = Color(0xFF111827),
                    unfocusedContainerColor = Color(0xFF111827)
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            val filteredApps = remember(state.appItems, state.searchQuery) {
                if (state.searchQuery.isBlank()) {
                    state.appItems
                } else {
                    val q = state.searchQuery.trim().lowercase()
                    state.appItems.filter {
                        it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    AppRuleRow(
                        app = app,
                        onToggleBlock = { onToggleAppBlocked(app.packageName, it) },
                        onEditLimit = { editingLimitApp = app }
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(state.schedules, key = { it.id }) { schedule ->
                    ScheduleCard(
                        schedule = schedule,
                        onToggle = { onToggleSchedule(schedule.id, it) },
                        onDelete = { onDeleteSchedule(schedule) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentedOption(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) RegainIndigo else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else RegainTextSecondary
        )
    }
}

@Composable
private fun AppRuleRow(
    app: AppControlItem,
    onToggleBlock: (Boolean) -> Unit,
    onEditLimit: () -> Unit
) {
    GlassCard(padding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconImage(
                icon = app.icon,
                contentDescription = app.appName,
                modifier = Modifier.size(42.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = RegainTextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onEditLimit)
                ) {
                    Text(
                        text = "Used ${formatMinutesCompact(app.usedMinutesToday)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RegainTextSecondary
                    )
                    Text(
                        text = "  •  ",
                        color = RegainTextMuted
                    )
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = if (app.dailyLimitMinutes > 0) RegainEmerald else RegainIndigoSoft,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (app.dailyLimitMinutes > 0) {
                            "${formatMinutesCompact(app.dailyLimitMinutes)} limit"
                        } else {
                            "Set limit"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (app.dailyLimitMinutes > 0) RegainEmerald else RegainIndigoSoft
                    )
                }
            }
            Switch(
                checked = app.isBlocked,
                onCheckedChange = onToggleBlock,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = RegainRose
                )
            )
        }
    }
}

@Composable
private fun ScheduleCard(
    schedule: ScheduleEntity,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val dayLetters = listOf(1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S", 7 to "S")
    val activeDays = schedule.parsedDays()

    GlassCard(padding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (schedule.isEnabled) RegainEmerald.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = if (schedule.isEnabled) RegainEmerald else RegainTextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = schedule.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = RegainTextPrimary
                )
                Text(
                    text = schedule.formattedTimeRange(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = RegainTextSecondary
                )
            }
            Switch(
                checked = schedule.isEnabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = RegainEmerald
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                dayLetters.forEach { (isoDay, letter) ->
                    val included = isoDay in activeDays
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                if (included) RegainIndigo.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.06f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (included) Color.White else RegainTextMuted
                        )
                    }
                }
            }

            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete schedule",
                    tint = RegainTextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DailyLimitDialog(
    app: AppControlItem,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var limitMinutes by remember(app.packageName) { mutableIntStateOf(app.dailyLimitMinutes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131B2E),
        title = {
            Text("Daily Limit: ${app.appName}", color = RegainTextPrimary)
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (limitMinutes == 0) "No daily limit" else formatMinutesCompact(limitMinutes),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (limitMinutes == 0) RegainTextMuted else RegainEmerald
                )
                Spacer(modifier = Modifier.height(10.dp))
                Slider(
                    value = limitMinutes.toFloat(),
                    onValueChange = { limitMinutes = (it.toInt() / 5) * 5 },
                    valueRange = 0f..240f,
                    colors = SliderDefaults.colors(
                        thumbColor = RegainEmerald,
                        activeTrackColor = RegainIndigo
                    )
                )
                Text(
                    text = "Set to 0m to remove the daily time limit.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RegainTextMuted
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(limitMinutes) }) {
                Text("Save", color = RegainEmerald, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RegainTextSecondary)
            }
        }
    )
}

@Composable
private fun CreateScheduleDialog(
    onDismiss: () -> Unit,
    onSave: (String, Int, Int, Int, Int, Set<Int>) -> Unit
) {
    var title by remember { mutableStateOf("Study Hours") }
    var startHour by remember { mutableIntStateOf(9) }
    var startMinute by remember { mutableIntStateOf(0) }
    var endHour by remember { mutableIntStateOf(13) }
    var endMinute by remember { mutableIntStateOf(0) }
    var selectedDays by remember { mutableStateOf(setOf(1, 2, 3, 4, 5)) }

    val dayOptions = listOf(1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S", 7 to "S")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131B2E),
        title = { Text("New Focus Schedule", color = RegainTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Schedule Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RegainIndigo,
                        unfocusedBorderColor = RegainSurfaceBorder,
                        focusedTextColor = RegainTextPrimary,
                        unfocusedTextColor = RegainTextPrimary
                    )
                )

                TimeStepperRow(
                    label = "Start Time",
                    hour = startHour,
                    minute = startMinute,
                    onHourChange = { startHour = (it + 24) % 24 },
                    onMinuteChange = { startMinute = (it + 60) % 60 }
                )

                TimeStepperRow(
                    label = "End Time",
                    hour = endHour,
                    minute = endMinute,
                    onHourChange = { endHour = (it + 24) % 24 },
                    onMinuteChange = { endMinute = (it + 60) % 60 }
                )

                Column {
                    Text(
                        text = "Repeat Days",
                        style = MaterialTheme.typography.labelLarge,
                        color = RegainTextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        dayOptions.forEach { (isoDay, label) ->
                            val selected = isoDay in selectedDays
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) RegainEmerald else Color.White.copy(alpha = 0.08f)
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) RegainEmerald else RegainSurfaceBorder,
                                        CircleShape
                                    )
                                    .clickable {
                                        selectedDays = if (selected) {
                                            selectedDays - isoDay
                                        } else {
                                            selectedDays + isoDay
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color(0xFF042F2E) else RegainTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    title,
                    startHour,
                    startMinute,
                    endHour,
                    endMinute,
                    selectedDays.ifEmpty { setOf(1, 2, 3, 4, 5, 6, 7) }
                )
            }) {
                Text("Create", color = RegainEmerald, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RegainTextSecondary)
            }
        }
    )
}

@Composable
private fun TimeStepperRow(
    label: String,
    hour: Int,
    minute: Int,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = RegainTextSecondary
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onHourChange(hour - 1) }, contentPadding = PaddingValues(4.dp)) {
                Text("-", color = RegainIndigoSoft, fontSize = 18.sp)
            }
            Text(
                text = ScheduleEntity.formatTime(hour, minute),
                style = MaterialTheme.typography.titleMedium,
                color = RegainTextPrimary
            )
            TextButton(onClick = { onHourChange(hour + 1) }, contentPadding = PaddingValues(4.dp)) {
                Text("+", color = RegainIndigoSoft, fontSize = 18.sp)
            }
            TextButton(onClick = { onMinuteChange(minute + 15) }, contentPadding = PaddingValues(4.dp)) {
                Text("+15m", color = RegainEmerald, fontSize = 11.sp)
            }
        }
    }
}
