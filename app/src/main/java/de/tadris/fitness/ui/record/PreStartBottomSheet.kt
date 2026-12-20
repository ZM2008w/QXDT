/*
 * Copyright (c) 2026 Jannis Scheibe <jannis@tadris.de>
 *
 * This file is part of FitoTrack
 *
 * FitoTrack is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 * FitoTrack is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package de.tadris.fitness.ui.record

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.tadris.fitness.R
import de.tadris.fitness.data.WorkoutType
import de.tadris.fitness.recording.event.AggregatedRecordingValuesEvent
import de.tadris.fitness.util.Icon
import de.tadris.fitness.util.unit.DistanceUnitUtils
import de.tadris.fitness.util.unit.EnergyUnitUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

val RecordingGreen = Color(0xFF12A67C)

@Composable
fun PreStartBottomSheet(
    workoutType: WorkoutType,
    canStart: Boolean,
    voiceFeedbackAvailable: Boolean,
    useAutoPause: Boolean,
    values: AggregatedRecordingValuesEvent,
    distanceUnitUtils: DistanceUnitUtils,
    energyUnitUtils: EnergyUnitUtils,
    onStart: () -> Unit,
    onAutoStartCustomDelay: (() -> Unit)? = null,
    onAutoStartWaitForGps: (() -> Unit)? = null,
    onAutoStartOnMove: (() -> Unit)? = null,
    onBluetooth: () -> Unit,
    onIntervalSet: () -> Unit,
    onSettings: () -> Unit,
) {
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val accent = RecordingGreen
    val onAccent = Color.White
    val speedUnit = distanceUnitUtils.speedUnit

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp, bottom = navBottomPadding + 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 4.dp)
                .background(
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    RoundedCornerShape(2.dp),
                ),
        )
        Spacer(modifier = Modifier.height(6.dp))

        // 顶部小工具按钮：保留蓝牙、间歇、自动开始、设置功能
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!canStart) {
                Text(
                    text = stringResource(R.string.recording_waiting_gps_start_anyway),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            IconButton(onClick = onBluetooth, modifier = Modifier.size(40.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_bluetooth),
                    contentDescription = stringResource(R.string.recording_pair_sensor),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (voiceFeedbackAvailable) {
                IconButton(onClick = onIntervalSet, modifier = Modifier.size(40.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_list),
                        contentDescription = stringResource(R.string.recording_intervals),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            val showTimerButton = onAutoStartCustomDelay != null || onAutoStartWaitForGps != null || onAutoStartOnMove != null
            if (showTimerButton) {
                var menuExpanded by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_horiz),
                            contentDescription = stringResource(R.string.pref_auto_start_delay_title),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        if (onAutoStartCustomDelay != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.popup_auto_start_delay)) },
                                onClick = { menuExpanded = false; onAutoStartCustomDelay() },
                            )
                        }
                        if (onAutoStartWaitForGps != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.popup_auto_start_wait_for_gps)) },
                                onClick = { menuExpanded = false; onAutoStartWaitForGps() },
                            )
                        }
                        if (onAutoStartOnMove != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.popup_auto_start_on_move)) },
                                onClick = { menuExpanded = false; onAutoStartOnMove() },
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onSettings, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // 第一排四项：骑行时间、休息时间、速度、均速
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Top,
        ) {
            SmallStatCell(
                iconRes = Icon.getIcon(workoutType.icon),
                label = workoutType.title,
                value = formatShortTime(values.activeDuration),
                tint = accent,
                modifier = Modifier.weight(1f),
            )
            SmallStatCell(
                iconRes = R.drawable.ic_pause,
                label = stringResource(R.string.recording_rest_label),
                value = formatShortTime(values.pauseDuration),
                tint = accent,
                modifier = Modifier.weight(1f),
            )
            SmallStatCell(
                iconRes = R.drawable.ic_bar_chart,
                label = stringResource(R.string.recording_current_speed_label),
                value = distanceUnitUtils.getSpeedString(values.currentSpeed),
                unit = speedUnit,
                tint = accent,
                modifier = Modifier.weight(1f),
            )
            SmallStatCell(
                iconRes = R.drawable.ic_timer,
                label = stringResource(R.string.recording_average_speed_label),
                value = distanceUnitUtils.getSpeedString(values.averageSpeedMotion),
                unit = speedUnit,
                tint = accent,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 中间：热量 + 长按开始大圆按钮 + 爬升
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SideStatCell(
                iconRes = R.drawable.ic_distance,
                label = stringResource(R.string.recording_calories_label),
                value = energyUnitUtils.getEnergy(values.energy),
                tint = accent,
                modifier = Modifier.weight(1f),
            )
            HoldActionCircle(
                color = RecordingGreen,
                shortPressMessage = stringResource(R.string.recording_please_hold_to_start),
                onHold = onStart,
                diameter = 152.dp,
                holdMillis = 1500L,
            ) {
                Text(
                    text = stringResource(R.string.startWorkoutAction, workoutType.title),
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    lineHeight = 26.sp,
                    maxLines = 2,
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = stringResource(R.string.recording_hold_to_start),
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                )
            }
            SideStatCell(
                iconRes = R.drawable.ic_timer,
                label = stringResource(R.string.recording_ascent_label),
                value = distanceUnitUtils.getDistance(values.ascent.roundToInt()),
                tint = accent,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 底部时间行
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = distanceUnitUtils.getHourMinuteSecondTime(values.activeDuration),
                fontSize = 30.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.size(14.dp))
            Surface(
                shape = CircleShape,
                color = accent,
                modifier = Modifier.size(28.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_clock),
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallStatCell(
    iconRes: Int,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier,
    unit: String = "",
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (iconRes != 0) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(23.dp),
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                fontSize = 19.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            if (unit.isNotBlank()) {
                Text(
                    text = " $unit",
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SideStatCell(
    iconRes: Int,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            fontSize = 17.sp,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/**
 * 大圆形按钮：按住时画进度圈并持续震动；圈画满才触发；短按或提前松手会取消并退回。
 */
@Composable
fun HoldActionCircle(
    color: Color,
    shortPressMessage: String,
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 152.dp,
    holdMillis: Long = 1500L,
    ringColor: Color = Color.White,
    content: @Composable ColumnScope.() -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val currentOnHold by rememberUpdatedState(onHold)
    val currentMessage by rememberUpdatedState(shortPressMessage)
    var pressing by remember { mutableStateOf(false) }

    LaunchedEffect(pressing) {
        if (pressing) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            while (pressing) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                delay(90L)
            }
        }
    }

    Box(
        modifier = modifier.size(diameter),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = color,
            shadowElevation = 4.dp,
            modifier = Modifier.size(diameter),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content,
                )
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 5.dp.toPx()
            drawCircle(
                color = ringColor.copy(alpha = 0.28f),
                radius = (size.minDimension - stroke) / 2f,
                style = Stroke(width = stroke),
            )
            val p = progress.value
            if (p > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * p,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            pressing = true
                            val job = scope.launch {
                                progress.animateTo(
                                    1f,
                                    animationSpec = tween(holdMillis.toInt(), easing = LinearEasing),
                                )
                                pressing = false
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnHold()
                            }
                            tryAwaitRelease()
                            if (job.isActive) {
                                job.cancel()
                                pressing = false
                                if (progress.value < 0.35f) {
                                    Toast.makeText(context, currentMessage, Toast.LENGTH_SHORT).show()
                                }
                                scope.launch {
                                    progress.animateTo(0f, animationSpec = tween(200))
                                }
                            } else {
                                pressing = false
                            }
                        }
                    )
                },
        )
    }
}

private fun formatShortTime(timeMs: Long): String {
    val total = timeMs / 1000
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d'%02d\"", minutes, seconds)
    }
}
