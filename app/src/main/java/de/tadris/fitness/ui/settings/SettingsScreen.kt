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
 *     FitoTrack is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.tadris.fitness.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.tadris.fitness.Instance
import de.tadris.fitness.R
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onNavigateToProfile: () -> Unit = {},
    onNavigateToInterfaceSettings: () -> Unit = {},
    onNavigateToRecordingSettings: () -> Unit = {},
    onNavigateToStepTracking: () -> Unit = {},
    onNavigateToBackupSettings: () -> Unit = {},
    onNavigateToWorkoutTypes: () -> Unit = {},
    onNavigateToDebugSettings: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember { Instance.getInstance(context).userPreferences }
    var amapKey by remember { mutableStateOf(prefs.amapKey) }
    var roadAnnouncementEnabled by remember { mutableStateOf(prefs.amapRoadAnnouncementEnabled) }
    var mapTextScale by remember { mutableFloatStateOf(prefs.mapTextScale.coerceIn(0.8f, 2.5f)) }
    var showAmapKeyDialog by remember { mutableStateOf(false) }
    var amapKeyInput by remember { mutableStateOf(amapKey) }

    if (showAmapKeyDialog) {
        AlertDialog(
            onDismissRequest = { showAmapKeyDialog = false },
            title = { Text(stringResource(R.string.amapKeyTitle)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.amapKeyDialogHelp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = amapKeyInput,
                        onValueChange = { amapKeyInput = it },
                        label = { Text(stringResource(R.string.amapKeyDialogHint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = amapKeyInput.trim()
                    prefs.amapKey = value
                    amapKey = value
                    showAmapKeyDialog = false
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAmapKeyDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                ClickableSettingsItem(
                    title = stringResource(R.string.preferencesProfileTitle),
                    supporting = stringResource(R.string.preferencesProfileSummary),
                    icon = { Icon(painter = painterResource(R.drawable.ic_person), contentDescription = null) },
                    onClick = onNavigateToProfile,
                )
            }
            item {
                ClickableSettingsItem(
                    title = stringResource(R.string.preferencesUserInterfaceTitle),
                    supporting = stringResource(R.string.preferencesUserInterfaceSummary),
                    icon = { Icon(painter = painterResource(R.drawable.ic_palette), contentDescription = null) },
                    onClick = onNavigateToInterfaceSettings,
                )
            }
            item {
                ClickableSettingsItem(
                    title = stringResource(R.string.preferencesRecordingTitle),
                    supporting = stringResource(R.string.preferencesRecordingSummary),
                    icon = { Icon(painter = painterResource(R.drawable.ic_walk), contentDescription = null) },
                    onClick = onNavigateToRecordingSettings,
                )
            }
            item {
                ClickableSettingsItem(
                    title = stringResource(R.string.amapKeyTitle),
                    supporting = if (amapKey.isBlank()) {
                        stringResource(R.string.amapKeySummaryNotSet)
                    } else {
                        stringResource(R.string.amapKeySummarySet, maskAmapKey(amapKey))
                    },
                    icon = { Icon(painter = painterResource(R.drawable.ic_map_zoomout), contentDescription = null) },
                    onClick = {
                        amapKeyInput = amapKey
                        showAmapKeyDialog = true
                    },
                )
            }
            item {
                SwitchSettingsItem(
                    title = stringResource(R.string.amapRoadAnnouncementTitle),
                    supporting = stringResource(R.string.amapRoadAnnouncementSummary),
                    checked = roadAnnouncementEnabled,
                    onCheckedChange = {
                        roadAnnouncementEnabled = it
                        prefs.amapRoadAnnouncementEnabled = it
                    },
                )
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.mapTextScaleTitle),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f×", mapTextScale),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.mapTextScaleSummary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = mapTextScale,
                        onValueChange = { raw ->
                            val snapped = (Math.round(raw * 10f) / 10f).coerceIn(0.8f, 2.5f)
                            mapTextScale = snapped
                            prefs.mapTextScale = snapped
                        },
                        valueRange = 0.8f..2.5f,
                        steps = 16,
                    )
                }
            }
            item {
                ClickableSettingsItem(
                    title = stringResource(R.string.stepTrackingTitle),
                    supporting = stringResource(R.string.stepTrackingDescription),
                    icon = { Icon(painter = painterResource(R.drawable.ic_steps), contentDescription = null) },
                    onClick = onNavigateToStepTracking,
                )
            }
            item {
                ClickableSettingsItem(
                    title = stringResource(R.string.customWorkoutTypesTitle),
                    icon = { Icon(painter = painterResource(R.drawable.ic_list), contentDescription = null) },
                    onClick = onNavigateToWorkoutTypes,
                )
            }
            item {
                ClickableSettingsItem(
                    title = stringResource(R.string.preferencesBackupTitle),
                    supporting = stringResource(R.string.preferencesBackupSummary),
                    icon = { Icon(painter = painterResource(R.drawable.ic_database), contentDescription = null) },
                    onClick = onNavigateToBackupSettings,
                )
            }
            item {
                ClickableSettingsItem(
                    title = stringResource(R.string.preferencesDebugTitle),
                    icon = { Icon(painter = painterResource(R.drawable.ic_bug_report), contentDescription = null) },
                    onClick = onNavigateToDebugSettings,
                )
            }
            item {
                ClickableSettingsItem(
                    title = stringResource(R.string.aboutTitle),
                    icon = { Icon(painter = painterResource(R.drawable.ic_info), contentDescription = null) },
                    onClick = onNavigateToAbout,
                )
            }
        }
    }
}

private fun maskAmapKey(key: String): String {
    val trimmed = key.trim()
    return if (trimmed.length <= 8) {
        "••••••"
    } else {
        trimmed.take(4) + "••••" + trimmed.takeLast(4)
    }
}
