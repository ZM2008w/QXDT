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

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import de.tadris.fitness.Instance
import de.tadris.fitness.R
import de.tadris.fitness.ui.map.GradientColoringStrategy
import de.tadris.fitness.ui.map.TrackStyles
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.IOException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InterfaceSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val instance = remember { Instance.getInstance(context) }
    val prefs = remember { instance.userPreferences }
    val sharedPrefs = remember { prefs.preferences }

    // Refresh unit system so conversions are up-to-date
    remember { instance.distanceUnitUtils.setUnit(); true }
    val unitSystem = remember { instance.distanceUnitUtils.distanceUnitSystem }

    // --- Unit system ---
    var unitSystemId by remember { mutableStateOf(prefs.distanceUnitSystemId) }

    // --- Map preferences ---
    var mapStyle by remember { mutableStateOf(prefs.mapStyle) }
    var mapTheme by remember { mutableStateOf(prefs.mapTheme) }
    var trackStyleMode by remember { mutableStateOf(prefs.trackStyleMode) }
    var trackStyle by remember { mutableStateOf(prefs.trackStyle) }
    var offlineMapDir by remember { mutableStateOf(prefs.offlineMapDirectoryName ?: "") }
    var importedMapName by remember {
        mutableStateOf(
            File(context.filesDir, "offline_maps")
                .listFiles()
                ?.firstOrNull { it.isFile && it.name.endsWith(".map", ignoreCase = true) }
                ?.name
        )
    }
    var importingMap by remember { mutableStateOf(false) }

    // --- Appearance ---
    var themeSetting by remember { mutableStateOf(prefs.themeSetting) }
    var useSystemColors by remember { mutableStateOf(prefs.useSystemColors) }
    var dateFormat by remember { mutableStateOf(prefs.dateFormatSetting) }
    var timeFormat by remember { mutableStateOf(prefs.timeFormatSetting) }
    var firstDayOfWeek by remember { mutableStateOf(sharedPrefs.getString("firstDayOfWeek", "system") ?: "system") }
    var energyUnit by remember { mutableStateOf(prefs.energyUnit) }

    // --- File picker ---
    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            sharedPrefs.edit().putString("offlineMapDirectoryName", uri.toString()).apply()
            offlineMapDir = uri.toString()
        }
    }

    // 导入单个 .map 文件：走系统“打开文档”界面，可从 MT 管理器等来源选择；
    // 选完后复制到应用内部目录，以后不再依赖外部存储卡挂载或文件夹授权。
    val importMapLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            importingMap = true
            Thread {
                val mainHandler = Handler(Looper.getMainLooper())
                try {
                    val displayName = queryMapDisplayName(context, uri)
                    if (!displayName.endsWith(".map", ignoreCase = true)) {
                        throw IOException("请选择 .map 格式的离线地图文件")
                    }
                    val mapDir = File(context.filesDir, "offline_maps").apply { mkdirs() }
                    val tempFile = File(mapDir, "importing.tmp")
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IOException("打不开所选文件")
                    input.use { source ->
                        tempFile.outputStream().use { target ->
                            source.copyTo(target)
                        }
                    }
                    if (tempFile.length() <= 0L) {
                        tempFile.delete()
                        throw IOException("所选地图文件是空的或没有下载完整")
                    }
                    val targetFile = File(mapDir, displayName.replace('/', '_'))
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                    mapDir.listFiles()?.forEach { file ->
                        if (file != targetFile && file.name.endsWith(".map", ignoreCase = true)) {
                            file.delete()
                        }
                    }
                    sharedPrefs.edit().putString("mapStyle", "offline").apply()
                    mainHandler.post {
                        importingMap = false
                        importedMapName = targetFile.name
                        mapStyle = "offline"
                        Toast.makeText(
                            context,
                            context.getString(R.string.importOfflineMapSuccess, targetFile.name),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } catch (e: Exception) {
                    mainHandler.post {
                        importingMap = false
                        Toast.makeText(
                            context,
                            context.getString(
                                R.string.importOfflineMapFailed,
                                e.message ?: e.javaClass.simpleName
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }.start()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.preferencesUserInterfaceTitle)) },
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

            // Language (API 33+ only — system per-app language picker)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    ClickableSettingsItem(
                        title = stringResource(R.string.language),
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_LOCALE_SETTINGS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                            )
                        },
                    )
                }
            }

            item {
                ListPreferenceItem(
                    title = stringResource(R.string.pref_unit_system),
                    entries = stringArrayResource(R.array.pref_unit_systems),
                    entryValues = stringArrayResource(R.array.pref_unit_system_values),
                    selectedValue = unitSystemId,
                    onValueChange = { value ->
                        unitSystemId = value
                        prefs.distanceUnitSystemId = value
                    },
                )
            }

            item {
                SettingsCategory(title = stringResource(R.string.preferencesCategoryMap))
            }

            item {
                ListPreferenceItem(
                    title = stringResource(R.string.mapStyle),
                    entries = stringArrayResource(R.array.pref_map_layers),
                    entryValues = stringArrayResource(R.array.pref_map_layers_values),
                    selectedValue = mapStyle,
                    onValueChange = { value ->
                        mapStyle = value
                        prefs.mapStyle = value
                    },
                )
            }

            item {
                ListPreferenceItem(
                    title = stringResource(R.string.mapTheme),
                    entries = stringArrayResource(R.array.pref_map_theme),
                    entryValues = stringArrayResource(R.array.pref_map_theme_values),
                    selectedValue = mapTheme,
                    onValueChange = { value ->
                        mapTheme = value
                        prefs.mapTheme = value
                    },
                )
            }

            item {
                ListPreferenceItem(
                    title = stringResource(R.string.prefTrackStyleUsageTitle),
                    entries = stringArrayResource(R.array.pref_track_style_usage),
                    entryValues = stringArrayResource(R.array.pref_track_style_usage_values),
                    selectedValue = trackStyleMode,
                    onValueChange = { value ->
                        trackStyleMode = value
                        prefs.trackStyleMode = value
                    },
                )
            }

            item {
                val trackStyleValues = stringArrayResource(R.array.pref_track_style_values)
                ListPreferenceItem(
                    title = stringResource(R.string.trackStyle),
                    entries = stringArrayResource(R.array.pref_track_style),
                    entryValues = trackStyleValues,
                    selectedValue = trackStyle,
                    onValueChange = { value ->
                        trackStyle = value
                        prefs.trackStyle = value
                    },
                    itemSupportingContent = { index ->
                        val strategy = remember(trackStyleValues[index]) {
                            TrackStyles.gradientStrategy(trackStyleValues[index])
                        }
                        if (strategy != null) {
                            GradientSwatch(strategy)
                        }
                    },
                )
            }

            item {
                val isOffline = mapStyle == "offline"
                ClickableSettingsItem(
                    title = stringResource(R.string.pref_map_directory),
                    supporting = if (isOffline) offlineMapDir.ifEmpty { null } else stringResource(R.string.offlineMapRequiresOfflineStyle),
                    enabled = isOffline,
                    onClick = { folderPickerLauncher.launch(null) },
                )
            }

            item {
                ClickableSettingsItem(
                    title = stringResource(R.string.importOfflineMapTitle),
                    supporting = when {
                        importingMap -> stringResource(R.string.importOfflineMapImporting)
                        importedMapName != null -> stringResource(R.string.importOfflineMapImported, importedMapName!!)
                        else -> stringResource(R.string.importOfflineMapSummary)
                    },
                    icon = { Icon(painter = painterResource(R.drawable.ic_storage), contentDescription = null) },
                    enabled = !importingMap,
                    onClick = { importMapLauncher.launch(arrayOf("*/*")) },
                )
            }

            item {
                val isOffline = mapStyle == "offline"
                ClickableSettingsItem(
                    title = stringResource(R.string.downloadMapsTitle),
                    supporting = if (!isOffline) stringResource(R.string.offlineMapRequiresOfflineStyle) else null,
                    enabled = isOffline,
                    onClick = {
                        val mapDir = prefs.offlineMapDirectoryName
                        if (mapDir != null) {
                            val docFile = DocumentFile.fromTreeUri(context, Uri.parse(mapDir))
                            if (docFile != null && docFile.canWrite()) {
                                context.startActivity(
                                    Intent(context, DownloadMapsActivity::class.java)
                                )
                                return@ClickableSettingsItem
                            }
                        }
                        Toast.makeText(
                            context,
                            R.string.downloadMapsSpecifyDirectory,
                            Toast.LENGTH_LONG
                        ).show()
                    },
                )
            }

            item {
                SettingsCategory(title = stringResource(R.string.preferencesCategoryAppearance))
            }

            item {
                ListPreferenceItem(
                    title = stringResource(R.string.theme),
                    entries = stringArrayResource(R.array.pref_theme_setting),
                    entryValues = stringArrayResource(R.array.pref_theme_setting_values),
                    selectedValue = themeSetting,
                    onValueChange = { value ->
                        themeSetting = value
                        prefs.themeSetting = value
                        Toast.makeText(context, R.string.hintRestart, Toast.LENGTH_LONG).show()
                    },
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item {
                    SwitchSettingsItem(
                        title = stringResource(R.string.pref_use_system_colors),
                        checked = useSystemColors,
                        onCheckedChange = { value ->
                            useSystemColors = value
                            prefs.useSystemColors = value
                            Toast.makeText(context, R.string.hintRestart, Toast.LENGTH_LONG).show()
                        },
                    )
                }
            }

            item {
                ListPreferenceItem(
                    title = stringResource(R.string.preferenceDateFormat),
                    entries = stringArrayResource(R.array.pref_date_format),
                    entryValues = stringArrayResource(R.array.pref_date_format_values),
                    selectedValue = dateFormat,
                    onValueChange = { value ->
                        dateFormat = value
                        prefs.dateFormatSetting = value
                    },
                )
            }

            item {
                ListPreferenceItem(
                    title = stringResource(R.string.preferenceTimeFormat),
                    entries = stringArrayResource(R.array.pref_time_format),
                    entryValues = stringArrayResource(R.array.pref_time_format_values),
                    selectedValue = timeFormat,
                    onValueChange = { value ->
                        timeFormat = value
                        prefs.timeFormatSetting = value
                    },
                )
            }

            item {
                ListPreferenceItem(
                    title = stringResource(R.string.preferenceFirstDayOfWeek),
                    entries = stringArrayResource(R.array.pref_first_day_of_week),
                    entryValues = stringArrayResource(R.array.pref_first_day_of_week_values),
                    selectedValue = firstDayOfWeek,
                    onValueChange = { value ->
                        firstDayOfWeek = value
                        sharedPrefs.edit().putString("firstDayOfWeek", value).apply()
                    },
                )
            }

            item {
                ListPreferenceItem(
                    title = stringResource(R.string.pref_energy_unit),
                    entries = stringArrayResource(R.array.pref_energy_units),
                    entryValues = stringArrayResource(R.array.pref_energy_unit_values),
                    selectedValue = energyUnit,
                    onValueChange = { value ->
                        energyUnit = value
                        prefs.energyUnit = value
                    },
                )
            }
        }
    }

}

@Composable
private fun GradientSwatch(drawable: GradientColoringStrategy) {
    val gradient = remember(drawable) { drawable.asGradientDrawable() }
    Spacer(
        modifier = Modifier
            .padding(top = 6.dp)
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp))
            .drawBehind {
                val bmp = createBitmap(
                    size.width.toInt().coerceAtLeast(1),
                    size.height.toInt().coerceAtLeast(1),
                )
                val canvas = android.graphics.Canvas(bmp)
                gradient.setBounds(0, 0, bmp.width, bmp.height)
                gradient.draw(canvas)
                drawImage(bmp.asImageBitmap())
                bmp.recycle()
            }
    )
}


private fun queryMapDisplayName(context: android.content.Context, uri: Uri): String {
    var name: String? = null
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0) name = cursor.getString(index)
        }
    }
    return (name ?: uri.lastPathSegment ?: "imported.map").substringAfterLast('/').ifBlank { "imported.map" }
}
