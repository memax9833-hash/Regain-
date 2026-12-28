package com.regain.focus.service

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val OverlayBgDark = Color(0xFF070A12)
private val OverlaySurface = Color(0xFF0F1629)
private val AccentIndigo = Color(0xFF6366F1)
private val AccentIndigoGlow = Color(0xFF4F46E5)
private val AccentEmerald = Color(0xFF10B981)
private val AccentAmber = Color(0xFFF59E0B)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFF94A3B8)
private val GlassBorder = Color(0x26FFFFFF)

@Composable
fun MindfulPauseOverlayView(
    request: MindfulPauseRequest,
    onBreathPhaseTick: () -> Unit,
    onGoBack: () -> Unit,
    onUnlockFiveMinutes: () -> Unit
) {
    val totalSeconds = request.countdownSeconds.coerceAtLeast(0)
    var secondsRemaining by remember(request.triggerId) { mutableIntStateOf(totalSeconds) }
    val breathScale = remember(request.triggerId) { Animatable(0.58f) }
    val countdownComplete = secondsRemaining <= 0

    // Countdown timer with gentle haptics at breathing phase changes
    LaunchedEffect(request.triggerId) {
        if (totalSeconds > 0) {
            onBreathPhaseTick()
            while (secondsRemaining > 0) {
                delay(1_000L)
                secondsRemaining -= 1
                if (secondsRemaining == 6 || secondsRemaining == 4 || secondsRemaining == 0) {
                    onBreathPhaseTick()
                }
            }
        }
    }

    // 10-second breathing cycle animation: 4s inhale -> 2s hold -> 4s exhale
    LaunchedEffect(request.triggerId) {
        if (totalSeconds > 0) {
            breathScale.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(durationMillis = 4_000, easing = FastOutSlowInEasing)
            )
            delay(2_000L)
            breathScale.animateTo(
                targetValue = 0.62f,
                animationSpec = tween(durationMillis = 4_000, easing = FastOutSlowInEasing)
            )
            breathScale.animateTo(
                targetValue = 0.78f,
                animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
            )
        } else {
            breathScale.snapTo(0.82f)
        }
    }

    val breathPhaseLabel = when {
        request.isSettingsBlock -> "Strict Mode Guard"
        totalSeconds == 0 -> "Focus Shield Active"
        secondsRemaining >= 7 -> "Inhale slowly..."
        secondsRemaining >= 5 -> "Hold gently..."
        secondsRemaining >= 1 -> "Exhale calmly..."
        else -> "Mindful choice ready"
    }

    val ringProgress = if (totalSeconds > 0) {
        (totalSeconds - secondsRemaining).toFloat() / totalSeconds.toFloat()
    } else {
        1f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        OverlayBgDark,
                        OverlaySurface,
                        Color(0xFF0A1220)
                    )
                )
            )
    ) {
        // Subtle ambient radial glow
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (request.isSettingsBlock) {
                            AccentAmber.copy(alpha = 0.16f)
                        } else {
                            AccentIndigoGlow.copy(alpha = 0.22f)
                        },
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.36f),
                    radius = size.minDimension * 0.85f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.36f),
                radius = size.minDimension * 0.85f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AccentEmerald.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.82f, size.height * 0.88f),
                    radius = size.minDimension * 0.6f
                ),
                center = Offset(size.width * 0.82f, size.height * 0.88f),
                radius = size.minDimension * 0.6f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Status Pill & Blocked App Label
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, GlassBorder, RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (request.isSettingsBlock) {
                            Icons.Rounded.Lock
                        } else {
                            Icons.Rounded.Shield
                        },
                        contentDescription = null,
                        tint = if (request.isSettingsBlock) AccentAmber else AccentIndigo,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = request.reasonTitle.uppercase(),
                        color = TextPrimary.copy(alpha = 0.9f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = request.appLabel,
                    color = TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = request.reasonSubtitle,
                    color = TextSecondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            // Center Breathing Circle & Prompt
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(240.dp)
                ) {
                    val currentScale = breathScale.value
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val maxRadius = size.minDimension / 2f
                        val strokeWidth = 6.dp.toPx()

                        // Outer progress track
                        drawCircle(
                            color = Color.White.copy(alpha = 0.08f),
                            radius = maxRadius - strokeWidth,
                            style = Stroke(width = strokeWidth)
                        )

                        // Countdown sweep arc
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(AccentIndigo, AccentEmerald, AccentIndigo)
                            ),
                            startAngle = -90f,
                            sweepAngle = ringProgress * 360f,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )

                        // Outer breathing halo
                        drawCircle(
                            color = (if (request.isSettingsBlock) AccentAmber else AccentIndigo)
                                .copy(alpha = 0.16f),
                            radius = (maxRadius * 0.86f) * currentScale
                        )

                        // Inner breathing orb
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = if (request.isSettingsBlock) {
                                    listOf(
                                        AccentAmber.copy(alpha = 0.72f),
                                        AccentIndigoGlow.copy(alpha = 0.4f)
                                    )
                                } else {
                                    listOf(
                                        AccentEmerald.copy(alpha = 0.75f),
                                        AccentIndigoGlow.copy(alpha = 0.65f)
                                    )
                                }
                            ),
                            radius = (maxRadius * 0.64f) * currentScale
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (request.isSettingsBlock || totalSeconds == 0) {
                            Icon(
                                imageVector = if (request.isSettingsBlock) {
                                    Icons.Rounded.Lock
                                } else {
                                    Icons.Rounded.Spa
                                },
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(44.dp)
                            )
                        } else if (!countdownComplete) {
                            Text(
                                text = secondsRemaining.toString(),
                                color = TextPrimary,
                                fontSize = 54.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "seconds",
                                color = TextPrimary.copy(alpha = 0.75f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Spa,
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = breathPhaseLabel,
                    color = if (countdownComplete && !request.isSettingsBlock) {
                        AccentEmerald
                    } else {
                        AccentIndigo
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (request.isSettingsBlock) {
                        "Your focus commitment is locked.\nReturn home to keep your streak alive."
                    } else {
                        "Take a deep breath...\nDo you really need this?"
                    },
                    color = TextPrimary,
                    fontSize = 23.sp,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }

            // Bottom Action Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, GlassBorder, RoundedCornerShape(24.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = onGoBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentEmerald,
                        contentColor = Color(0xFF042F2E)
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Icon(
                        imageVector = if (request.isSettingsBlock) {
                            Icons.Rounded.ArrowBack
                        } else {
                            Icons.Rounded.MonetizationOn
                        },
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (request.isSettingsBlock) {
                            "Go Back Home"
                        } else {
                            "Go Back (+${request.rewardCoins} Focus Coins)"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // "Unlock for 5 Mins" is ONLY visible when Strict Mode is OFF
                AnimatedVisibility(
                    visible = !request.strictModeActive && !request.isSettingsBlock,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onUnlockFiveMinutes,
                            enabled = countdownComplete,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                width = 1.dp,
                                color = if (countdownComplete) {
                                    Color.White.copy(alpha = 0.25f)
                                } else {
                                    Color.White.copy(alpha = 0.1f)
                                }
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = TextPrimary,
                                disabledContentColor = TextSecondary.copy(alpha = 0.55f)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (countdownComplete) {
                                    "Unlock for 5 Mins"
                                } else {
                                    "Unlock for 5 Mins (${secondsRemaining}s)"
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (request.strictModeActive && !request.isSettingsBlock) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(AccentAmber)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Strict Mode enabled • Bypass unavailable",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}
