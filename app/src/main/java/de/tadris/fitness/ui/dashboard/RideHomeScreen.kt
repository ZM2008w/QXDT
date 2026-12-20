/*
 * Copyright (c) 2026 Jannis Scheibe <jannis@tadris.de>
 *
 * This file is part of FitoTrack.
 *
 * FitoTrack is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package de.tadris.fitness.ui.dashboard

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.tadris.fitness.Instance
import de.tadris.fitness.R
import de.tadris.fitness.data.WorkoutType
import de.tadris.fitness.ui.map.AmapHomeMapView
import de.tadris.fitness.ui.record.RecordingMapView
import de.tadris.fitness.util.Icon
import org.mapsforge.core.model.LatLong

private val RideScreenGreen = Color(0xFF12A67C)

/**
 * Map-first home screen. The center button is the old dashboard "+" FAB:
 * tapping it expands the workout options.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RideHomeScreen(
    onStartCycling: () -> Unit,
    onRecord: () -> Unit,
    onRecordLast: (WorkoutType) -> Unit,
    onEnterWorkout: () -> Unit,
    onImport: () -> Unit,
    onOpenWorkouts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStatistics: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { Instance.getInstance(context).userPreferences }
    var useAmapMap by remember { mutableStateOf(prefs.useAmapMap) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val currentPosition = rememberCurrentPosition()

    val dashboardVm: DashboardViewModel = viewModel()
    val workouts by dashboardVm.workouts.collectAsStateWithLifecycle()
    val lastWorkoutType = remember(workouts) {
        workouts.firstOrNull()?.getWorkoutType(context)
    }

    var fabExpanded by rememberSaveable { mutableStateOf(false) }
    // TopAppBar 自带状态栏高度，直接把按钮居中会比标题偏高半个状态栏
    val statusBarHeight = with(LocalDensity.current) {
        WindowInsets.statusBars.getTop(this).toDp()
    }

    Scaffold(
        topBar = {
            Box(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    title = { Text("骑行") },
                    navigationIcon = {
                        IconButton(onClick = onOpenWorkouts) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "锻炼记录",
                                tint = Color.White,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenStatistics) {
                            Icon(
                                painter = painterResource(R.drawable.ic_bar_chart),
                                contentDescription = "统计",
                                tint = Color.White,
                            )
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "设置",
                                tint = Color.White,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = RideScreenGreen,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White,
                    ),
                )
                // 顶部标题栏正中间的加号：点开显示原版锻炼菜单
                IconButton(
                    onClick = { fabExpanded = !fabExpanded },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(y = statusBarHeight / 2),
                ) {
                    Icon(
                        imageVector = if (fabExpanded) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = if (fabExpanded) "关闭" else "添加",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useAmapMap) {
                AmapHomeMapView(
                    currentPosition = currentPosition,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                RecordingMapView(
                    routePositions = emptyList(),
                    currentPosition = currentPosition,
                    primaryColor = 0xFF12A67C.toInt(),
                    followPosition = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // 点一下切换地图来源：旧离线地图 <-> 高德地图
            Surface(
                onClick = {
                    val next = !useAmapMap
                    if (next && prefs.amapSdkKey.trim().isBlank()) {
                        Toast.makeText(context, R.string.amapMapNoKeyHint, Toast.LENGTH_LONG).show()
                    } else {
                        useAmapMap = next
                        prefs.useAmapMap = next
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 108.dp),
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.94f),
                contentColor = RideScreenGreen,
                shadowElevation = 4.dp,
            ) {
                Text(
                    text = stringResource(
                        if (useAmapMap) R.string.amapMapSwitchToOffline
                        else R.string.amapMapSwitchToAmap
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            if (fabExpanded) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (lastWorkoutType != null) {
                        RideMenuAction(
                            label = lastWorkoutType.title,
                            iconRes = Icon.getIcon(lastWorkoutType.icon),
                            onClick = {
                                fabExpanded = false
                                onRecordLast(lastWorkoutType)
                            },
                        )
                    }
                    RideMenuAction(
                        label = stringResource(R.string.recordWorkout),
                        iconRes = R.drawable.ic_record_24dp,
                        onClick = {
                            fabExpanded = false
                            onRecord()
                        },
                    )
                    RideMenuAction(
                        label = stringResource(R.string.enterWorkout),
                        iconRes = R.drawable.ic_edit,
                        onClick = {
                            fabExpanded = false
                            onEnterWorkout()
                        },
                    )
                    RideMenuAction(
                        label = stringResource(R.string.importWorkout),
                        iconRes = R.drawable.ic_storage,
                        onClick = {
                            fabExpanded = false
                            onImport()
                        },
                    )
                }
            }

            FloatingActionButton(
                onClick = onStartCycling,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = 24.dp)
                    .size(92.dp),
                shape = CircleShape,
                containerColor = RideScreenGreen,
                contentColor = Color.White,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_bike),
                    contentDescription = "开始骑行",
                    modifier = Modifier.size(48.dp),
                )
            }
        }
    }
}

@Composable
private fun rememberCurrentPosition(): LatLong? {
    val context = LocalContext.current
    var position by remember { mutableStateOf<LatLong?>(null) }

    DisposableEffect(context) {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                position = LatLong(location.latitude, location.longitude)
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
            }

            override fun onProviderEnabled(provider: String) {
            }

            override fun onProviderDisabled(provider: String) {
            }
        }

        fun hasLocationPermission(): Boolean {
            return ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(
                        context, Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
        }

        if (hasLocationPermission()) {
            try {
                val lastGps = manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                val lastNetwork = manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                val last = listOfNotNull(lastGps, lastNetwork).maxByOrNull { it.time }
                if (last != null) {
                    position = LatLong(last.latitude, last.longitude)
                }
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }

            try {
                manager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    0f,
                    listener,
                    Looper.getMainLooper(),
                )
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }

            try {
                manager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    2000L,
                    0f,
                    listener,
                    Looper.getMainLooper(),
                )
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
        }

        onDispose {
            manager.removeUpdates(listener)
        }
    }

    return position
}

@Composable
private fun RideMenuAction(
    label: String,
    iconRes: Int,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 2.dp,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        SmallFloatingActionButton(onClick = onClick) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
            )
        }
    }
}
