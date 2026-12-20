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

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.tadris.fitness.R
import de.tadris.fitness.recording.event.AggregatedRecordingValuesEvent
import de.tadris.fitness.util.unit.DistanceUnitUtils
import de.tadris.fitness.util.unit.EnergyUnitUtils
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecordingActiveBottomSheet(
    activeDuration: Long,
    values: AggregatedRecordingValuesEvent,
    infoSlots: List<InfoSlot>,
    distanceUnitUtils: DistanceUnitUtils,
    energyUnitUtils: EnergyUnitUtils,
    currentSpeedText: String = "--",
    collapsed: Boolean = false,
    onCollapsedChange: (Boolean) -> Unit = {},
    onStop: () -> Unit,
    onSlotClick: (slot: Int, isLongClick: Boolean) -> Unit,
) {
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    val dragThreshold = with(density) { 56.dp.toPx() }
    var dragTotal by remember { mutableStateOf(0f) }
    val currentCollapsed by rememberUpdatedState(collapsed)
    val currentOnCollapsedChange by rememberUpdatedState(onCollapsedChange)
    val accent = RecordingGreen
    val onAccent = Color.White
    var detailSlot by remember { mutableStateOf<InfoSlot?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragTotal = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        dragTotal += dragAmount
                        change.consume()
                    },
                    onDragEnd = {
                        if (dragTotal > dragThreshold && !currentCollapsed) {
                            currentOnCollapsedChange(true)
                        } else if (dragTotal < -dragThreshold && currentCollapsed) {
                            currentOnCollapsedChange(false)
                        }
                        dragTotal = 0f
                    },
                    onDragCancel = { dragTotal = 0f },
                )
            }
            .padding(horizontal = 16.dp),
    ) {
        if (collapsed) {
            // 收起状态：只显示当前速度，向上滑展开
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 40.dp, height = 4.dp)
                    .background(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        RoundedCornerShape(2.dp),
                    )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.currentSpeed),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Text(
                text = currentSpeedText,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(navBottomPadding + 10.dp))
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 40.dp, height = 4.dp)
                    .background(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        RoundedCornerShape(2.dp),
                    )
            )
            Spacer(modifier = Modifier.height(10.dp))

            // 顶部四个可长按更换的统计格：四等分，文字不挤在一起
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.Top,
            ) {
                for (slot in 0..3) {
                    val info = infoSlots.getOrNull(slot)
                    val iconRes = when (slot) {
                        0 -> R.drawable.ic_bike
                        1 -> R.drawable.ic_pause
                        2 -> R.drawable.ic_bar_chart
                        else -> R.drawable.ic_timer
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .combinedClickable(
                                onClick = { if (info != null && info.value.isNotBlank()) detailSlot = info },
                                onLongClick = { onSlotClick(slot, true) },
                            )
                            .padding(horizontal = 1.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(23.dp),
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = info?.title ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false,
                        )
                        Text(
                            text = info?.value ?: "",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 中间：热量 + 显示总里程的大圆按钮（长按 3 秒停止）+ 爬升
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ActiveSideStat(
                    iconRes = R.drawable.ic_distance,
                    label = stringResource(R.string.recording_calories_label),
                    value = energyUnitUtils.getEnergy(values.energy),
                    tint = accent,
                    modifier = Modifier.weight(1f),
                )
                HoldActionCircle(
                    color = RecordingGreen,
                    onHold = onStop,
                    diameter = 120.dp,
                    holdMillis = 3000L,
                ) {
                    Text(
                        text = stringResource(R.string.circlePauseLabel),
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                ActiveSideStat(
                    iconRes = R.drawable.ic_timer,
                    label = stringResource(R.string.recording_ascent_label),
                    value = distanceUnitUtils.getDistance(values.ascent.roundToInt()),
                    tint = accent,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 底部只保留时间和时钟图标（已去掉暂停/继续按钮）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = navBottomPadding + 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = distanceUnitUtils.getHourMinuteSecondTime(activeDuration),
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

    val detail = detailSlot
    if (detail != null) {
        val shownValue = detail.valueWithUnit.ifBlank {
            listOf(detail.value, detail.unit).filter { it.isNotBlank() }.joinToString(" ")
        }
        AlertDialog(
            onDismissRequest = { detailSlot = null },
            title = {
                Text(
                    text = detail.fullTitle.ifBlank { detail.title },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    text = shownValue,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = RecordingGreen,
                )
            },
            confirmButton = {
                TextButton(onClick = { detailSlot = null }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
}

@Composable
private fun ActiveSideStat(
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
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
