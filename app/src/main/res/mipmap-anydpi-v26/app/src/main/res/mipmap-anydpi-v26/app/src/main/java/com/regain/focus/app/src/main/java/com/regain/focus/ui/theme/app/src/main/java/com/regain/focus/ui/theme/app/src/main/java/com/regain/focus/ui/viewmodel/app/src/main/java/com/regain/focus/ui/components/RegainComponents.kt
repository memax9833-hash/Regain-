package com.regain.focus.ui.components

import android.graphics.drawable.Drawable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.regain.focus.data.local.entity.UserStatsEntity
import com.regain.focus.ui.theme.RegainAmber
import com.regain.focus.ui.theme.RegainEmerald
import com.regain.focus.ui.theme.RegainEmeraldSoft
import com.regain.focus.ui.theme.RegainIndigo
import com.regain.focus.ui.theme.RegainIndigoSoft
import com.regain.focus.ui.theme.RegainRose
import com.regain.focus.ui.theme.RegainSurface
import com.regain.focus.ui.theme.RegainSurfaceBorder
import com.regain.focus.ui.theme.RegainSurfaceElevated
import com.regain.focus.ui.theme.RegainTextMuted
import com.regain.focus.ui.theme.RegainTextPrimary
import com.regain.focus.ui.theme.RegainTextSecondary
import com.regain.focus.util.DailyUsageSummary

fun formatMinutesCompact(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: Dp = 18.dp,
    containerColor: Color = RegainSurface,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        containerColor.copy(alpha = 0.96f),
                        RegainSurfaceElevated.copy(alpha = 0.65f)
                    )
                )
            )
            .border(1.dp, RegainSurfaceBorder, RoundedCornerShape(22.dp))
            .padding(padding),
        content = content
    )
}

@Composable
fun AppIconImage(
    icon: Drawable?,
    contentDescription: String,
    modifier: Modifier = Modifier.size(40.dp)
) {
    val bitmap = remember(icon) {
        try {
            icon?.toBitmap(width = 96, height = 96)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = modifier.clip(RoundedCornerShape(12.dp))
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(RegainIndigo.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Smartphone,
                contentDescription = contentDescription,
                tint = RegainIndigoSoft,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun ScreenTimeGoalRing(
    usedMinutes: Int,
    goalMinutes: Int,
    modifier: Modifier = Modifier.size(210.dp)
) {
    val rawRatio = if (goalMinutes > 0) usedMinutes.toFloat() / goalMinutes.toFloat() else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = rawRatio.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "goal_ring_progress"
    )
    val overGoal = rawRatio > 1f

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 18.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)

            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            val sweepBrush = if (overGoal) {
                Brush.sweepGradient(listOf(RegainAmber, RegainRose, RegainAmber))
            } else {
                Brush.sweepGradient(listOf(RegainEmerald, RegainIndigo, RegainEmerald))
            }

            drawArc(
                brush = sweepBrush,
                startAngle = 140f,
                sweepAngle = 260f * animatedProgress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "TODAY",
                style = MaterialTheme.typography.labelMedium,
                color = RegainTextMuted,
                letterSpacing = 1.4.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatMinutesCompact(usedMinutes),
                style = MaterialTheme.typography.displaySmall,
                color = if (overGoal) RegainRose else RegainTextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Goal: ${formatMinutesCompact(goalMinutes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = RegainTextSecondary
            )
            if (overGoal) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "+${formatMinutesCompact(usedMinutes - goalMinutes)} over",
                    style = MaterialTheme.typography.labelMedium,
                    color = RegainRose,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun FocusTreeArtwork(
    stage: Int,
    isWithered: Boolean,
    modifier: Modifier = Modifier.size(210.dp)
) {
    val leafPrimary = if (isWithered) Color(0xFF9A6B3F) else RegainEmerald
    val leafSecondary = if (isWithered) Color(0xFF785233) else Color(0xFF059669)
    val leafGlow = if (isWithered) Color(0xFF7C2D12) else RegainIndigo
    val trunkColor = if (isWithered) Color(0xFF574437) else Color(0xFF78533A)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f

            // Ambient halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(leafGlow.copy(alpha = 0.25f), Color.Transparent),
                    center = Offset(cx, h * 0.45f),
                    radius = w * 0.48f
                ),
                center = Offset(cx, h * 0.45f),
                radius = w * 0.48f
            )

            // Ground mound
            drawOval(
                color = Color(0xFF1F2937),
                topLeft = Offset(cx - w * 0.34f, h * 0.78f),
                size = Size(w * 0.68f, h * 0.14f)
            )
            drawOval(
                color = if (isWithered) Color(0xFF451A03).copy(alpha = 0.7f) else Color(0xFF065F46).copy(alpha = 0.7f),
                topLeft = Offset(cx - w * 0.28f, h * 0.79f),
                size = Size(w * 0.56f, h * 0.08f)
            )

            when (stage) {
                UserStatsEntity.STAGE_SEED -> {
                    // Seed resting in soil
                    drawCircle(
                        color = leafPrimary.copy(alpha = 0.25f),
                        radius = w * 0.13f,
                        center = Offset(cx, h * 0.72f)
                    )
                    drawOval(
                        brush = Brush.verticalGradient(listOf(RegainEmeraldSoft, leafSecondary)),
                        topLeft = Offset(cx - w * 0.07f, h * 0.65f),
                        size = Size(w * 0.14f, h * 0.16f)
                    )
                }

                UserStatsEntity.STAGE_SPROUT -> {
                    // Slender stem
                    drawLine(
                        color = leafPrimary,
                        start = Offset(cx, h * 0.80f),
                        end = Offset(cx, h * 0.50f),
                        strokeWidth = 7.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    // Left leaf
                    val leftLeaf = Path().apply {
                        moveTo(cx, h * 0.57f)
                        quadraticBezierTo(cx - w * 0.22f, h * 0.46f, cx - w * 0.16f, h * 0.36f)
                        quadraticBezierTo(cx - w * 0.04f, h * 0.42f, cx, h * 0.57f)
                    }
                    drawPath(leftLeaf, color = leafPrimary)

                    // Right leaf
                    val rightLeaf = Path().apply {
                        moveTo(cx, h * 0.52f)
                        quadraticBezierTo(cx + w * 0.23f, h * 0.43f, cx + w * 0.18f, h * 0.31f)
                        quadraticBezierTo(cx + w * 0.04f, h * 0.38f, cx, h * 0.52f)
                    }
                    drawPath(rightLeaf, color = if (isWithered) leafSecondary else RegainEmeraldSoft)
                }

                UserStatsEntity.STAGE_SAPLING -> {
                    // Trunk
                    drawRoundRect(
                        color = trunkColor,
                        topLeft = Offset(cx - w * 0.04f, h * 0.48f),
                        size = Size(w * 0.08f, h * 0.33f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    // Layered canopy
                    drawCircle(
                        color = leafSecondary,
                        radius = w * 0.17f,
                        center = Offset(cx - w * 0.11f, h * 0.44f)
                    )
                    drawCircle(
                        color = leafSecondary,
                        radius = w * 0.16f,
                        center = Offset(cx + w * 0.11f, h * 0.45f)
                    )
                    drawCircle(
                        color = leafPrimary,
                        radius = w * 0.20f,
                        center = Offset(cx, h * 0.34f)
                    )
                }

                else -> {
                    // Blooming tree trunk & branches
                    drawRoundRect(
                        color = trunkColor,
                        topLeft = Offset(cx - w * 0.055f, h * 0.45f),
                        size = Size(w * 0.11f, h * 0.37f),
                        cornerRadius = CornerRadius(16f, 16f)
                    )
                    drawLine(
                        color = trunkColor,
                        start = Offset(cx, h * 0.56f),
                        end = Offset(cx - w * 0.16f, h * 0.42f),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = trunkColor,
                        start = Offset(cx, h * 0.54f),
                        end = Offset(cx + w * 0.16f, h * 0.41f),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    // Lush full canopy
                    drawCircle(leafSecondary, radius = w * 0.18f, center = Offset(cx - w * 0.18f, h * 0.40f))
                    drawCircle(leafSecondary, radius = w * 0.18f, center = Offset(cx + w * 0.18f, h * 0.40f))
                    drawCircle(leafPrimary, radius = w * 0.22f, center = Offset(cx - w * 0.09f, h * 0.28f))
                    drawCircle(leafPrimary, radius = w * 0.22f, center = Offset(cx + w * 0.09f, h * 0.29f))
                    drawCircle(
                        color = if (isWithered) leafPrimary else RegainEmeraldSoft.copy(alpha = 0.9f),
                        radius = w * 0.21f,
                        center = Offset(cx, h * 0.24f)
                    )

                    if (!isWithered) {
                        // Glowing blossoms
                        val blossoms = listOf(
                            Offset(cx - w * 0.14f, h * 0.26f) to RegainAmber,
                            Offset(cx + w * 0.15f, h * 0.28f) to RegainIndigoSoft,
                            Offset(cx, h * 0.19f) to Color(0xFFF9A8D4),
                            Offset(cx - w * 0.21f, h * 0.41f) to RegainIndigoSoft,
                            Offset(cx + w * 0.21f, h * 0.42f) to RegainAmber,
                            Offset(cx + w * 0.04f, h * 0.36f) to Color(0xFFF9A8D4)
                        )
                        for ((pos, color) in blossoms) {
                            drawCircle(color = color.copy(alpha = 0.35f), radius = 10.dp.toPx(), center = pos)
                            drawCircle(color = color, radius = 4.5.dp.toPx(), center = pos)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WeeklyScreenTimeBarChart(
    history: List<DailyUsageSummary>,
    goalMinutes: Int,
    selectedIndex: Int,
    onSelectDay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxMinutes = maxOf(
        goalMinutes,
        history.maxOfOrNull { it.totalMinutes } ?: 60,
        60
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
        ) {
            // Dashed goal reference line
            val goalRatio = (goalMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 6.dp)
            ) {
                val y = size.height * (1f - goalRatio)
                drawLine(
                    color = RegainAmber.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                history.forEachIndexed { index, summary ->
                    val heightRatio = (summary.totalMinutes.toFloat() / maxMinutes.toFloat())
                        .coerceIn(0.04f, 1f)
                    val isSelected = index == selectedIndex
                    val barBrush = when {
                        summary.totalMinutes > goalMinutes -> Brush.verticalGradient(
                            listOf(RegainRose, RegainAmber)
                        )
                        summary.isToday || isSelected -> Brush.verticalGradient(
                            listOf(RegainEmerald, RegainIndigo)
                        )
                        else -> Brush.verticalGradient(
                            listOf(RegainIndigo.copy(alpha = 0.65f), RegainIndigoContainerTint)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelectDay(index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        if (isSelected) {
                            Text(
                                text = formatMinutesCompact(summary.totalMinutes),
                                fontSize = 10.sp,
                                color = RegainEmeraldSoft,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .fillMaxHeight(heightRatio * 0.86f)
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                .background(barBrush)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.6f),
                                            RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            history.forEachIndexed { index, summary ->
                val isSelected = index == selectedIndex
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectDay(index) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (summary.isToday) "Today" else summary.dayLabel,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected || summary.isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected || summary.isToday) RegainTextPrimary else RegainTextMuted
                    )
                    if (summary.isToday) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(RegainEmerald)
                        )
                    }
                }
            }
        }
    }
}

private val RegainIndigoContainerTint = Color(0xFF312E81)
