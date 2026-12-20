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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.tadris.fitness.R

private const val SECTION_INTERFACE = "interface"
private const val SECTION_WORKOUTS = "workouts"
private const val SECTION_DATA = "data"
private const val SECTION_OTHER = "other"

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
    var openSection by rememberSaveable { mutableStateOf<String?>(null) }
    val sectionTitle = when (openSection) {
        SECTION_INTERFACE -> stringResource(R.string.settingsGroupInterface)
        SECTION_WORKOUTS -> stringResource(R.string.settingsGroupWorkouts)
        SECTION_DATA -> stringResource(R.string.settingsGroupData)
        SECTION_OTHER -> stringResource(R.string.settingsGroupOther)
        else -> stringResource(R.string.settings)
    }

    BackHandler(enabled = openSection != null) {
        openSection = null
    }

    SettingsTheme {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text(sectionTitle) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                    navigationIcon = {
                        IconButton(onClick = {
                            if (openSection != null) openSection = null else onBack()
                        }) {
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
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (openSection == null) {
                    // 只显示四个大类，按用户标注顺序：1 界面与显示、2 运动与记录、3 数据与备份、4 其他
                    item {
                        CategoryCard(
                            title = stringResource(R.string.settingsGroupInterface),
                            supporting = stringResource(R.string.settingsGroupInterfaceSummary),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_palette), SettingsTeal) },
                            onClick = { openSection = SECTION_INTERFACE },
                        )
                    }
                    item {
                        CategoryCard(
                            title = stringResource(R.string.settingsGroupWorkouts),
                            supporting = stringResource(R.string.settingsGroupWorkoutsSummary),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_walk), SettingsGreen) },
                            onClick = { openSection = SECTION_WORKOUTS },
                        )
                    }
                    item {
                        CategoryCard(
                            title = stringResource(R.string.settingsGroupData),
                            supporting = stringResource(R.string.settingsGroupDataSummary),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_database), SettingsBlue) },
                            onClick = { openSection = SECTION_DATA },
                        )
                    }
                    item {
                        CategoryCard(
                            title = stringResource(R.string.settingsGroupOther),
                            supporting = stringResource(R.string.settingsGroupOtherSummary),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_info), SettingsGrey) },
                            onClick = { openSection = SECTION_OTHER },
                        )
                    }
                } else {
                    when (openSection) {
                        SECTION_INTERFACE -> item {
                            SettingsGroup {
                                ClickableSettingsItem(
                                    title = stringResource(R.string.preferencesUserInterfaceTitle),
                                    supporting = stringResource(R.string.preferencesUserInterfaceSummary),
                                    icon = { SettingsIcon(painterResource(R.drawable.ic_palette), SettingsTeal) },
                                    trailing = { CategoryChevron() },
                                    onClick = onNavigateToInterfaceSettings,
                                )
                            }
                        }
                        SECTION_WORKOUTS -> item {
                            SettingsGroup {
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
                        SECTION_DATA -> item {
                            SettingsGroup {
                                ClickableSettingsItem(
                                    title = stringResource(R.string.preferencesBackupTitle),
                                    supporting = stringResource(R.string.preferencesBackupSummary),
                                    icon = { SettingsIcon(painterResource(R.drawable.ic_database), SettingsBlue) },
                                    onClick = onNavigateToBackupSettings,
                                )
                            }
                        }
                        SECTION_OTHER -> item {
                            SettingsGroup {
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
    }
}

@Composable
private fun CategoryCard(
    title: String,
    supporting: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        shadowElevation = 1.dp,
    ) {
        ClickableSettingsItem(
            title = title,
            supporting = supporting,
            icon = icon,
            trailing = { CategoryChevron() },
            onClick = onClick,
        )
    }
}

@Composable
private fun CategoryChevron() {
    Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
    )
}
