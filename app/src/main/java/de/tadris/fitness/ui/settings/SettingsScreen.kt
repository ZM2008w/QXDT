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

package de.tadris.fitness.ui.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.tadris.fitness.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onNavigateToInterfaceSettings: () -> Unit = {},
    onNavigateToRecordingSettings: () -> Unit = {},
    onNavigateToStepTracking: () -> Unit = {},
    onNavigateToBackupSettings: () -> Unit = {},
    onNavigateToWorkoutTypes: () -> Unit = {},
    onNavigateToDebugSettings: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
) {
    SettingsTheme {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.settings)) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                item {
                    SettingsGroup(title = stringResource(R.string.settingsGroupWorkouts)) {
                        ClickableSettingsItem(
                            title = stringResource(R.string.preferencesRecordingTitle),
                            supporting = stringResource(R.string.preferencesRecordingSummary),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_walk), SettingsGreen) },
                            onClick = onNavigateToRecordingSettings,
                        )
                        SettingsDivider()
                        ClickableSettingsItem(
                            title = stringResource(R.string.stepTrackingTitle),
                            supporting = stringResource(R.string.stepTrackingDescription),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_steps), SettingsGreen) },
                            onClick = onNavigateToStepTracking,
                        )
                        SettingsDivider()
                        ClickableSettingsItem(
                            title = stringResource(R.string.customWorkoutTypesTitle),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_list), SettingsGreen) },
                            onClick = onNavigateToWorkoutTypes,
                        )
                    }
                }

                item {
                    SettingsGroup(title = stringResource(R.string.settingsGroupInterface)) {
                        ClickableSettingsItem(
                            title = stringResource(R.string.preferencesUserInterfaceTitle),
                            supporting = stringResource(R.string.preferencesUserInterfaceSummary),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_palette), SettingsTeal) },
                            onClick = onNavigateToInterfaceSettings,
                        )
                    }
                }

                item {
                    SettingsGroup(title = stringResource(R.string.settingsGroupData)) {
                        ClickableSettingsItem(
                            title = stringResource(R.string.preferencesBackupTitle),
                            supporting = stringResource(R.string.preferencesBackupSummary),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_database), SettingsBlue) },
                            onClick = onNavigateToBackupSettings,
                        )
                    }
                }

                item {
                    SettingsGroup(title = stringResource(R.string.settingsGroupOther)) {
                        ClickableSettingsItem(
                            title = stringResource(R.string.aboutTitle),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_info), SettingsGrey) },
                            onClick = onNavigateToAbout,
                        )
                        SettingsDivider()
                        ClickableSettingsItem(
                            title = stringResource(R.string.preferencesDebugTitle),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_bug_report), SettingsGrey) },
                            onClick = onNavigateToDebugSettings,
                        )
                    }
                }
            }
        }
    }
}
