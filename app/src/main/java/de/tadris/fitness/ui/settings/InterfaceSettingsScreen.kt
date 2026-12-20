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

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import de.tadris.fitness.ui.map.AmapMapSupport
import de.tadris.fitness.ui.map.GradientColoringStrategy
import de.tadris.fitness.ui.map.TrackStyles
import com.amap.api.maps.offlinemap.OfflineMapActivity
import com.amap.api.maps.offlinemap.OfflineMapManager
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.IOException
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InterfaceSettingsScreen(
    onBack: () -> Unit,
    onNavigateToProfile: () -> Unit = {},
) {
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

    // --- AMap key and road announcements (moved into the map group) ---
    var amapKey by remember { mutableStateOf(prefs.amapKey) }
    var roadAnnouncementEnabled by remember { mutableStateOf(prefs.amapRoadAnnouncementEnabled) }
    var detailedOfflineMap by remember { mutableStateOf(prefs.detailedOfflineMap) }
    var mapTextScale by remember { mutableFloatStateOf(prefs.mapTextScale.coerceIn(0.8f, 2.5f)) }
    var showAmapKeyDialog by remember { mutableStateOf(false) }
    var amapKeyInput by remember { mutableStateOf(amapKey) }
    var amapSdkKey by remember { mutableStateOf(prefs.amapSdkKey) }
    var showAmapSdkKeyDialog by remember { mutableStateOf(false) }
    var amapSdkKeyInput by remember { mutableStateOf(amapSdkKey) }
    var showAmapDiagDialog by remember { mutableStateOf(false) }
    var amapDiagText by remember { mutableStateOf("") }
    var showAmapTestDialog by remember { mutableStateOf(false) }
    var amapTestLog by remember { mutableStateOf("") }
    var amapTestManager by remember { mutableStateOf<OfflineMapManager?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            try { amapTestManager?.destroy() } catch (_: Throwable) {}
            amapTestManager = null
        }
    }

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

    SettingsTheme {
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

        if (showAmapSdkKeyDialog) {
            AlertDialog(
                onDismissRequest = { showAmapSdkKeyDialog = false },
                title = { Text(stringResource(R.string.amapSdkKeyTitle)) },
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.amapSdkKeyDialogHelp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = amapSdkKeyInput,
                            onValueChange = { amapSdkKeyInput = it },
                            label = { Text(stringResource(R.string.amapSdkKeyDialogHint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val value = amapSdkKeyInput.trim()
                        prefs.amapSdkKey = value
                        amapSdkKey = value
                        showAmapSdkKeyDialog = false
                        Toast.makeText(context, R.string.amapSdkKeySaved, Toast.LENGTH_SHORT).show()
                    }) {
                        Text(stringResource(R.string.save))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAmapSdkKeyDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }

        if (showAmapTestDialog) {
            AlertDialog(
                onDismissRequest = {
                    try { amapTestManager?.destroy() } catch (_: Throwable) {}
                    amapTestManager = null
                    showAmapTestDialog = false
                },
                title = { Text(stringResource(R.string.amapTestTitle)) },
                text = {
                    SelectionContainer {
                        Text(text = amapTestLog, style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        try { amapTestManager?.destroy() } catch (_: Throwable) {}
                        amapTestManager = null
                        showAmapTestDialog = false
                    }) {
                        Text(stringResource(R.string.amapDiagClose))
                    }
                },
            )
        }

        if (showAmapDiagDialog) {
            AlertDialog(
                onDismissRequest = { showAmapDiagDialog = false },
                title = { Text(stringResource(R.string.amapDiagTitle)) },
                text = {
                    Column {
                        SelectionContainer {
                            Text(
                                text = amapDiagText,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.amapDiagHelp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAmapDiagDialog = false }) {
                        Text(stringResource(R.string.amapDiagClose))
                    }
                },
            )
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.preferencesUserInterfaceTitle)) },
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
                    SettingsGroup(title = stringResource(R.string.settingsGroupGeneral)) {
                        ClickableSettingsItem(
                            title = stringResource(R.string.preferencesProfileTitle),
                            supporting = stringResource(R.string.preferencesProfileSummary),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_person), SettingsGreen) },
                            onClick = onNavigateToProfile,
                        )

                        // Language (API 33+ only — system per-app language picker)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            SettingsDivider()
                            ClickableSettingsItem(
                                title = stringResource(R.string.language),
                                icon = { SettingsIcon(painterResource(R.drawable.ic_info), SettingsTeal) },
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APP_LOCALE_SETTINGS).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                    )
                                },
                            )
                        }

                        SettingsDivider()
                        ListPreferenceItem(
                            title = stringResource(R.string.pref_unit_system),
                            entries = stringArrayResource(R.array.pref_unit_systems),
                            entryValues = stringArrayResource(R.array.pref_unit_system_values),
                            selectedValue = unitSystemId,
                            icon = { SettingsIcon(painterResource(R.drawable.ic_swap_vertical), SettingsTeal) },
                            onValueChange = { value ->
                                unitSystemId = value
                                prefs.distanceUnitSystemId = value
                            },
                        )
                    }
                }

                item {
                    SettingsGroup(title = stringResource(R.string.settingsGroupMapAnnouncement)) {
                        ListPreferenceItem(
                            title = stringResource(R.string.mapStyle),
                            entries = stringArrayResource(R.array.pref_map_layers),
                            entryValues = stringArrayResource(R.array.pref_map_layers_values),
                            selectedValue = mapStyle,
                            icon = { SettingsIcon(painterResource(R.drawable.ic_map_zoomout), SettingsTeal) },
                            onValueChange = { value ->
                                mapStyle = value
                                prefs.mapStyle = value
                            },
                        )

                        SettingsDivider()
                        ListPreferenceItem(
                            title = stringResource(R.string.mapTheme),
                            entries = stringArrayResource(R.array.pref_map_theme),
                            entryValues = stringArrayResource(R.array.pref_map_theme_values),
                            selectedValue = mapTheme,
                            icon = { SettingsIcon(painterResource(R.drawable.ic_palette), SettingsTeal) },
                            onValueChange = { value ->
                                mapTheme = value
                                prefs.mapTheme = value
                            },
                        )

                        SettingsDivider()
                        ListPreferenceItem(
                            title = stringResource(R.string.prefTrackStyleUsageTitle),
                            entries = stringArrayResource(R.array.pref_track_style_usage),
                            entryValues = stringArrayResource(R.array.pref_track_style_usage_values),
                            selectedValue = trackStyleMode,
                            icon = { SettingsIcon(painterResource(R.drawable.ic_record_24dp), SettingsTeal) },
                            onValueChange = { value ->
                                trackStyleMode = value
                                prefs.trackStyleMode = value
                            },
                        )

                        SettingsDivider()
                        val trackStyleValues = stringArrayResource(R.array.pref_track_style_values)
                        ListPreferenceItem(
                            title = stringResource(R.string.trackStyle),
                            entries = stringArrayResource(R.array.pref_track_style),
                            entryValues = trackStyleValues,
                            selectedValue = trackStyle,
                            icon = { SettingsIcon(painterResource(R.drawable.ic_bar_chart), SettingsTeal) },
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

                        SettingsDivider()
                        val isOffline = mapStyle == "offline"
                        ClickableSettingsItem(
                            title = stringResource(R.string.pref_map_directory),
                            supporting = when {
                                !isOffline -> stringResource(R.string.offlineMapRequiresOfflineStyle)
                                offlineMapDir.isNotBlank() -> friendlyDirectoryName(context, offlineMapDir)
                                else -> null
                            },
                            icon = { SettingsIcon(painterResource(R.drawable.ic_storage), SettingsTeal) },
                            enabled = isOffline,
                            onClick = { folderPickerLauncher.launch(null) },
                        )

                        SettingsDivider()
                        ClickableSettingsItem(
                            title = stringResource(R.string.importOfflineMapTitle),
                            supporting = when {
                                importingMap -> stringResource(R.string.importOfflineMapImporting)
                                importedMapName != null -> stringResource(R.string.importOfflineMapImported, importedMapName!!)
                                else -> stringResource(R.string.importOfflineMapSummary)
                            },
                            icon = { SettingsIcon(painterResource(R.drawable.ic_storage), SettingsGreen) },
                            enabled = !importingMap,
                            onClick = { importMapLauncher.launch(arrayOf("*/*")) },
                        )

                        SettingsDivider()
                        SwitchSettingsItem(
                            title = stringResource(R.string.detailedOfflineMapTitle),
                            supporting = if (!isOffline) {
                                stringResource(R.string.offlineMapRequiresOfflineStyle)
                            } else {
                                stringResource(R.string.detailedOfflineMapSummary)
                            },
                            icon = { SettingsIcon(painterResource(R.drawable.ic_map_zoomout), SettingsGreen) },
                            checked = detailedOfflineMap,
                            enabled = isOffline,
                            onCheckedChange = { value ->
                                detailedOfflineMap = value
                                prefs.detailedOfflineMap = value
                                Toast.makeText(context, R.string.detailedOfflineMapHint, Toast.LENGTH_SHORT).show()
                            },
                        )

                        SettingsDivider()
                        ClickableSettingsItem(
                            title = stringResource(R.string.downloadMapsTitle),
                            supporting = if (!isOffline) stringResource(R.string.offlineMapRequiresOfflineStyle) else null,
                            icon = { SettingsIcon(painterResource(R.drawable.ic_map_zoomout), SettingsBlue) },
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

                        SettingsDivider()
                        ClickableSettingsItem(
                            title = stringResource(R.string.amapKeyTitle),
                            supporting = if (amapKey.isBlank()) {
                                stringResource(R.string.amapKeySummaryNotSet)
                            } else {
                                stringResource(R.string.amapKeySummarySet, maskAmapKey(amapKey))
                            },
                            icon = { SettingsIcon(painterResource(R.drawable.ic_map_zoomout), SettingsGreen) },
                            onClick = {
                                amapKeyInput = amapKey
                                showAmapKeyDialog = true
                            },
                        )

                        SettingsDivider()
                        ClickableSettingsItem(
                            title = stringResource(R.string.amapSdkKeyTitle),
                            supporting = if (amapSdkKey.isBlank()) {
                                stringResource(R.string.amapSdkKeySummaryNotSet)
                            } else {
                                stringResource(R.string.amapSdkKeySummarySet, maskAmapKey(amapSdkKey))
                            },
                            icon = { SettingsIcon(painterResource(R.drawable.ic_map_zoomout), SettingsGreen) },
                            onClick = {
                                amapSdkKeyInput = amapSdkKey
                                showAmapSdkKeyDialog = true
                            },
                        )

                        SettingsDivider()
                        ClickableSettingsItem(
                            title = stringResource(R.string.amapDiagTitle),
                            supporting = stringResource(R.string.amapDiagSummary),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_map_zoomout), SettingsGreen) },
                            onClick = {
                                amapDiagText = AmapMapSupport.buildDiagnostic(context, amapSdkKey)
                                showAmapDiagDialog = true
                            },
                        )

                        SettingsDivider()
                        ClickableSettingsItem(
                            title = stringResource(R.string.amapSdkOfflineManagerTitle),
                            supporting = if (amapSdkKey.isBlank()) {
                                stringResource(R.string.amapSdkOfflineManagerNeedKey)
                            } else {
                                stringResource(R.string.amapSdkOfflineManagerSummary)
                            },
                            icon = { SettingsIcon(painterResource(R.drawable.ic_map_zoomout), SettingsBlue) },
                            enabled = amapSdkKey.isNotBlank(),
                            onClick = {
                                if (AmapMapSupport.ensureInitialized(context, amapSdkKey)) {
                                    try {
                                        context.startActivity(Intent(context, OfflineMapActivity::class.java))
                                    } catch (e: Exception) {
                                        Toast.makeText(
                                            context,
                                            context.getString(
                                                R.string.amapSdkOfflineManagerFailed,
                                                e.message ?: e.javaClass.simpleName
                                            ),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                } else {
                                    Toast.makeText(context, R.string.amapSdkInitFailed, Toast.LENGTH_LONG).show()
                                }
                            },
                        )

                        SettingsDivider()
                        ClickableSettingsItem(
                            title = stringResource(R.string.amapTestTitle),
                            supporting = stringResource(R.string.amapTestSummary),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_map_zoomout), SettingsBlue) },
                            enabled = amapSdkKey.isNotBlank(),
                            onClick = {
                                if (AmapMapSupport.ensureInitialized(context, amapSdkKey)) {
                                    try {
                                        amapTestManager?.destroy()
                                        amapTestLog = "正在测试下载安康市离线包…"
                                        showAmapTestDialog = true
                                        val manager = OfflineMapManager(context, object : OfflineMapManager.OfflineMapDownloadListener {
                                            override fun onDownload(state: Int, progress: Int, city: String) {
                                                val stateName = when (state) {
                                                    0 -> "下载中"; 1 -> "解压中"; 2 -> "等待"; 3 -> "暂停"
                                                    4 -> "成功"; 5 -> "停止"; 6 -> "检查更新"; 7 -> "有新版本"
                                                    -1 -> "错误"; 101 -> "网络异常"; 102 -> "高德鉴权异常"
                                                    103 -> "存储/文件异常"; 1002 -> "启动下载失败"
                                                    else -> "未知状态"
                                                }
                                                amapTestLog = "城市：$city\n状态码：$state（$stateName）\n进度：$progress%"
                                                if (state == 101 || state == 102 || state == 103 || state == -1) {
                                                    amapTestLog += "\n高德鉴权信息：" + AmapMapSupport.lastAuthDiagnostic()
                                                }
                                            }
                                            override fun onCheckUpdate(containsNewVersion: Boolean, city: String) {}
                                            override fun onRemove(success: Boolean, city: String, msg: String) {}
                                        })
                                        amapTestManager = manager
                                        manager.downloadByCityName("安康市")
                                    } catch (e: Exception) {
                                        amapTestLog = "启动下载诊断失败：${e.message ?: e.javaClass.simpleName}"
                                    }
                                } else {
                                    Toast.makeText(context, R.string.amapSdkInitFailed, Toast.LENGTH_LONG).show()
                                }
                            },
                        )

                        SettingsDivider()
                        SwitchSettingsItem(
                            title = stringResource(R.string.amapRoadAnnouncementTitle),
                            supporting = stringResource(R.string.amapRoadAnnouncementSummary),
                            icon = { SettingsIcon(painterResource(R.drawable.ic_record_24dp), SettingsGreen) },
                            checked = roadAnnouncementEnabled,
                            onCheckedChange = {
                                roadAnnouncementEnabled = it
                                prefs.amapRoadAnnouncementEnabled = it
                            },
                        )

                        SettingsDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SettingsIcon(painterResource(R.drawable.ic_map_zoomout), SettingsTeal)
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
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
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.mapTextScaleSummary),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("0.8×", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("2.5×", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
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
                }

                item {
                    SettingsGroup(title = stringResource(R.string.preferencesCategoryAppearance)) {
                        ListPreferenceItem(
                            title = stringResource(R.string.theme),
                            entries = stringArrayResource(R.array.pref_theme_setting),
                            entryValues = stringArrayResource(R.array.pref_theme_setting_values),
                            selectedValue = themeSetting,
                            icon = { SettingsIcon(painterResource(R.drawable.ic_palette), SettingsBlue) },
                            onValueChange = { value ->
                                themeSetting = value
                                prefs.themeSetting = value
                                Toast.makeText(context, R.string.hintRestart, Toast.LENGTH_LONG).show()
                            },
                        )

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            SettingsDivider()
                            SwitchSettingsItem(
                                title = stringResource(R.string.pref_use_system_colors),
                                icon = { SettingsIcon(painterResource(R.drawable.ic_palette), SettingsGreen) },
                                checked = useSystemColors,
                                onCheckedChange = { value ->
                                    useSystemColors = value
                                    prefs.useSystemColors = value
                                    Toast.makeText(context, R.string.hintRestart, Toast.LENGTH_LONG).show()
                                },
                            )
                        }

                        SettingsDivider()
                        ListPreferenceItem(
                            title = stringResource(R.string.preferenceDateFormat),
                            entries = stringArrayResource(R.array.pref_date_format),
                            entryValues = stringArrayResource(R.array.pref_date_format_values),
                            selectedValue = dateFormat,
                            icon = { SettingsIcon(painterResource(R.drawable.ic_record_24dp), SettingsBlue) },
                            onValueChange = { value ->
                                dateFormat = value
                                prefs.dateFormatSetting = value
                            },
                        )

                        SettingsDivider()
                        ListPreferenceItem(
                            title = stringResource(R.string.preferenceTimeFormat),
                            entries = stringArrayResource(R.array.pref_time_format),
                            entryValues = stringArrayResource(R.array.pref_time_format_values),
                            selectedValue = timeFormat,
                            icon = { SettingsIcon(painterResource(R.drawable.ic_timer), SettingsBlue) },
                            onValueChange = { value ->
                                timeFormat = value
                                prefs.timeFormatSetting = value
                            },
                        )

                        SettingsDivider()
                        ListPreferenceItem(
                            title = stringResource(R.string.preferenceFirstDayOfWeek),
                            entries = stringArrayResource(R.array.pref_first_day_of_week),
                            entryValues = stringArrayResource(R.array.pref_first_day_of_week_values),
                            selectedValue = firstDayOfWeek,
                            icon = { SettingsIcon(painterResource(R.drawable.ic_list), SettingsBlue) },
                            onValueChange = { value ->
                                firstDayOfWeek = value
                                sharedPrefs.edit().putString("firstDayOfWeek", value).apply()
                            },
                        )

                        SettingsDivider()
                        ListPreferenceItem(
                            title = stringResource(R.string.pref_energy_unit),
                            entries = stringArrayResource(R.array.pref_energy_units),
                            entryValues = stringArrayResource(R.array.pref_energy_unit_values),
                            selectedValue = energyUnit,
                            icon = { SettingsIcon(painterResource(R.drawable.ic_bar_chart), SettingsGreen) },
                            onValueChange = { value ->
                                energyUnit = value
                                prefs.energyUnit = value
                            },
                        )
                    }
                }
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


private fun queryMapDisplayName(context: Context, uri: Uri): String {
    var name: String? = null
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0) name = cursor.getString(index)
        }
    }
    return (name ?: uri.lastPathSegment ?: "imported.map").substringAfterLast('/').ifBlank { "imported.map" }
}

private fun friendlyDirectoryName(context: Context, raw: String): String {
    val fromDocument = runCatching {
        DocumentFile.fromTreeUri(context, Uri.parse(raw))?.name
    }.getOrNull()
    if (!fromDocument.isNullOrBlank()) return fromDocument
    return Uri.decode(raw).substringAfterLast('/').substringAfterLast(':').ifBlank { raw }
}

private fun maskAmapKey(key: String): String {
    val trimmed = key.trim()
    return if (trimmed.length <= 8) {
        "••••••"
    } else {
        trimmed.take(4) + "••••" + trimmed.takeLast(4)
    }
}
