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
package de.tadris.fitness.ui.record

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.Surface as AndroidSurface
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.tadris.fitness.R
import de.tadris.fitness.ui.map.MapManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Path
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.download.TileDownloadLayer
import org.mapsforge.map.layer.overlay.Polyline
import kotlin.math.abs

// 方向箭头重绘阈值：角度变化小于该值时不重绘，避免传感器每次上报都重画整张地图
private const val HEADING_REDRAW_THRESHOLD_DEGREES = 3f
// 两次重绘的最短间隔（毫秒），防止角度突跳时连续重画
private const val HEADING_REDRAW_MIN_INTERVAL_MS = 150L

class RecordingMapController(initialHeadingUpEnabled: Boolean = true) {
    internal var mapView: MapView? = null
    internal var navigationModeHandler: NavigationModeHandler? = null

    private val _navigationMode = MutableStateFlow(NavigationModeHandler.NavigationMode.Automatic)
    val navigationMode: StateFlow<NavigationModeHandler.NavigationMode> = _navigationMode.asStateFlow()

    private val _headingUpEnabled = MutableStateFlow(initialHeadingUpEnabled)
    val headingUpEnabled: StateFlow<Boolean> = _headingUpEnabled.asStateFlow()

    internal fun updateNavigationMode(mode: NavigationModeHandler.NavigationMode) {
        _navigationMode.value = mode
    }

    fun toggleHeadingUp(): Boolean {
        val enabled = !_headingUpEnabled.value
        _headingUpEnabled.value = enabled
        navigationModeHandler?.setHeadingUpEnabled(enabled)
        return enabled
    }

    fun zoomIn() {
        mapView?.model?.mapViewPosition?.zoomIn()
    }

    fun zoomOut() {
        mapView?.model?.mapViewPosition?.zoomOut()
    }

    fun focusGps() {
        navigationModeHandler?.onClick(null)
    }
}

private class LocationMarkerLayer(
    private var latLong: LatLong,
    private var headingDegrees: Float,
    fillColor: Int,
    strokeColor: Int,
) : Layer() {
    private val fillPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setStyle(Style.FILL)
        color = fillColor
    }
    private val strokePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setStyle(Style.STROKE)
        strokeWidth = 20f
        color = strokeColor
    }
    private val markerPath = AndroidGraphicFactory.INSTANCE.createPath()

    fun setPosition(position: LatLong) {
        if (latLong != position) {
            latLong = position
            requestRedraw()
        }
    }

    private var lastHeadingRedrawAt = 0L

    fun setHeadingDegrees(degrees: Float) {
        var delta = degrees - headingDegrees
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        if (abs(delta) < HEADING_REDRAW_THRESHOLD_DEGREES) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastHeadingRedrawAt < HEADING_REDRAW_MIN_INTERVAL_MS) return
        headingDegrees = degrees
        lastHeadingRedrawAt = now
        requestRedraw()
    }

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        val model = displayModel ?: return
        val mapSize = MercatorProjection.getMapSize(zoomLevel, model.tileSize)
        val pixelX = (MercatorProjection.longitudeToPixelX(latLong.longitude, mapSize) - topLeftPoint.x).toFloat()
        val pixelY = (MercatorProjection.latitudeToPixelY(latLong.latitude, mapSize) - topLeftPoint.y).toFloat()
        val scale = model.scaleFactor
        val halfWidth = 15f * scale
        val tipY = pixelY - 18f * scale
        val wingY = pixelY + 14f * scale
        val notchY = pixelY + 5f * scale

        if (pixelX + halfWidth < 0f || pixelX - halfWidth > canvas.width
            || tipY > canvas.height || wingY < 0f
        ) {
            return
        }

        canvas.save()
        canvas.rotate(headingDegrees, pixelX, pixelY)
        markerPath.clear()
        markerPath.moveTo(pixelX, tipY)
        markerPath.lineTo(pixelX + halfWidth, wingY)
        markerPath.lineTo(pixelX, notchY)
        markerPath.lineTo(pixelX - halfWidth, wingY)
        markerPath.close()
        canvas.drawPath(markerPath, strokePaint)
        canvas.drawPath(markerPath, fillPaint)
        canvas.restore()
    }
}

@Composable
fun RecordingMapView(
    routePositions: List<LatLong>,
    currentPosition: LatLong?,
    primaryColor: Int,
    controller: RecordingMapController = remember { RecordingMapController() },
    followPosition: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val activity = LocalActivity.current ?: return
    val lifecycleOwner = LocalLifecycleOwner.current

    val locationCircleArgb = colorResource(R.color.locationCircle).toArgb()
    val locationCircleStrokeArgb = colorResource(R.color.locationCircleStroke).toArgb()

    // Track layers across updates
    val layerHolder = remember { object {
        var polyline: Polyline? = null
        var locationMarker: LocationMarkerLayer? = null
        var centeredInitially: Boolean = false
        var compassHeading: Float = 0f
    }}

    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(context, view) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.let {
            it.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                ?: it.getDefaultSensor(Sensor.TYPE_ORIENTATION)
        }
        if (sensorManager != null && sensor != null) {
            val listener = object : SensorEventListener {
                private val rotationMatrix = FloatArray(9)
                private val adjustedMatrix = FloatArray(9)
                private val orientation = FloatArray(3)
                private var hasHeading = false
                private var smoothedHeading = 0f

                override fun onSensorChanged(event: SensorEvent) {
                    val azimuth = when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                            val displayRotation = view.display?.rotation ?: AndroidSurface.ROTATION_0
                            val axisX: Int
                            val axisY: Int
                            when (displayRotation) {
                                AndroidSurface.ROTATION_90 -> {
                                    axisX = SensorManager.AXIS_Y
                                    axisY = SensorManager.AXIS_MINUS_X
                                }
                                AndroidSurface.ROTATION_180 -> {
                                    axisX = SensorManager.AXIS_MINUS_X
                                    axisY = SensorManager.AXIS_MINUS_Y
                                }
                                AndroidSurface.ROTATION_270 -> {
                                    axisX = SensorManager.AXIS_MINUS_Y
                                    axisY = SensorManager.AXIS_X
                                }
                                else -> {
                                    axisX = SensorManager.AXIS_X
                                    axisY = SensorManager.AXIS_Y
                                }
                            }
                            SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, adjustedMatrix)
                            SensorManager.getOrientation(adjustedMatrix, orientation)
                            orientation[0]
                        }
                        Sensor.TYPE_ORIENTATION -> event.values[0]
                        else -> return
                    }
                    val degrees = (Math.toDegrees(azimuth.toDouble()).toFloat() % 360f + 360f) % 360f
                    if (!hasHeading) {
                        smoothedHeading = degrees
                        hasHeading = true
                    } else {
                        var delta = degrees - smoothedHeading
                        if (delta > 180f) delta -= 360f
                        if (delta < -180f) delta += 360f
                        // 采样频率降低后把平滑系数从 0.35 提到 0.5，保证箭头跟得上转向
                        smoothedHeading = (smoothedHeading + delta * 0.5f + 360f) % 360f
                    }
                    layerHolder.compassHeading = smoothedHeading
                    layerHolder.locationMarker?.setHeadingDegrees(smoothedHeading)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            // 用 SENSOR_DELAY_NORMAL（约 200ms 一次）代替 SENSOR_DELAY_UI（约 60ms 一次），降低耗电
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            onDispose { sensorManager.unregisterListener(listener) }
        } else {
            onDispose {}
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val mv = controller.mapView ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    mv.layerManager.layers.forEach { layer ->
                        if (layer is TileDownloadLayer) layer.onResume()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    mv.layerManager.layers.forEach { layer ->
                        if (layer is TileDownloadLayer) layer.onPause()
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    AndroidView(
        factory = { _ ->
            val mapView = MapManager(activity).setupMap()

            val navHandler = NavigationModeHandler(mapView)
            navHandler.init()
            navHandler.setNavigationModeListener { mode -> controller.updateNavigationMode(mode) }
            navHandler.setHeadingUpEnabled(controller.headingUpEnabled.value)
            mapView.setOnTouchListener(navHandler)

            controller.mapView = mapView
            controller.navigationModeHandler = navHandler

            mapView
        },
        update = { mapView ->
            val layers = mapView.layerManager.layers

            // Remove old route polyline
            layerHolder.polyline?.let { layers.remove(it) }
            layerHolder.polyline = null

            // Add polyline if we have positions
            if (routePositions.isNotEmpty()) {
                val paint = AndroidGraphicFactory.INSTANCE.createPaint()
                paint.color = primaryColor
                paint.strokeWidth = 20f
                paint.setStyle(Style.STROKE)
                val polyline = Polyline(paint, AndroidGraphicFactory.INSTANCE)
                polyline.setPoints(routePositions)
                mapView.addLayer(polyline)
                layerHolder.polyline = polyline
            }

            // Add or update the rotating arrow location marker
            if (currentPosition != null) {
                val marker = layerHolder.locationMarker
                if (marker == null) {
                    val newMarker = LocationMarkerLayer(
                        currentPosition,
                        layerHolder.compassHeading,
                        locationCircleArgb,
                        locationCircleStrokeArgb,
                    )
                    mapView.addLayer(newMarker)
                    layerHolder.locationMarker = newMarker
                } else {
                    marker.setPosition(currentPosition)
                    marker.setHeadingDegrees(layerHolder.compassHeading)
                }
            } else {
                layerHolder.locationMarker?.let { layers.remove(it) }
                layerHolder.locationMarker = null
            }
            if (followPosition && currentPosition != null && !layerHolder.centeredInitially) {
                mapView.model.mapViewPosition.setCenter(currentPosition)
                layerHolder.centeredInitially = true
            }
        },
        onRelease = { mapView ->
            controller.navigationModeHandler?.removeNavigationModeListener()
            controller.navigationModeHandler?.deinit()
            controller.mapView = null
            controller.navigationModeHandler = null
            mapView.destroyAll()
        },
        modifier = modifier.clipToBounds(),
    )
}
