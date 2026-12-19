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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import de.tadris.fitness.R
import de.tadris.fitness.ui.record.RecordingMapView
import org.mapsforge.core.model.LatLong

private val RideScreenGreen = Color(0xFF12A67C)

/**
 * Map-first home screen with a single, large cycling start button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RideHomeScreen(
    onStartCycling: () -> Unit,
    onOpenWorkouts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStatistics: () -> Unit,
) {
    val context = LocalContext.current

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

    Scaffold(
        topBar = {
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
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            RecordingMapView(
                routePositions = emptyList(),
                currentPosition = currentPosition,
                primaryColor = 0xFF12A67C.toInt(),
                followPosition = true,
                modifier = Modifier.fillMaxSize(),
            )

            FloatingActionButton(
                onClick = onStartCycling,
                modifier = Modifier
                    .align(Alignment.Center)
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