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
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.tadris.fitness.recording.component

import android.location.Location
import de.tadris.fitness.data.RouteSample
import de.tadris.fitness.data.WorkoutTypeManager
import de.tadris.fitness.recording.RecorderService
import de.tadris.fitness.recording.RecordingState
import de.tadris.fitness.recording.component.GpsComponent.Companion.locationToLatLong
import de.tadris.fitness.recording.event.LocationChangeEvent
import de.tadris.fitness.recording.event.PressureChangeEvent
import de.tadris.fitness.recording.event.RouteSampleEvent
import de.tadris.fitness.util.LocationUtils
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.mapsforge.core.model.LatLong
import kotlin.math.abs

class GpsSampleComponent : RecorderServiceComponent {

    companion object {
        // 定位精度差于这个值（米）的点直接丢弃；系统“信号弱”的判定线是 30 米
        private const val MAX_ACCURACY_METERS = 25f

        // 系统报的速度低于这个值（m/s），却一下跳出很远，按静止漂移处理
        private const val STATIONARY_SPEED = 0.5

        // 各运动类型最高合理速度（m/s），超过就当成瞬间跳点
        private const val MAX_SPEED_CYCLING = 25.0   // 90 km/h
        private const val MAX_SPEED_RUNNING = 12.0   // 43.2 km/h
        private const val MAX_SPEED_WALKING = 8.0    // 28.8 km/h
        private const val MAX_SPEED_DEFAULT = 15.0

        // 平滑系数：越小越平滑、滞后越多
        private const val SMOOTHING_GOOD = 0.85      // 精度 <= 10 米
        private const val SMOOTHING_MEDIUM = 0.65    // 精度 <= 20 米
        private const val SMOOTHING_POOR = 0.5       // 精度 <= 25 米

        // 高度平滑系数，以及垂直精度超过多少米就不采信这次高度
        private const val SMOOTHING_ALTITUDE = 0.2
        private const val MAX_VERTICAL_ACCURACY_METERS = 20f

        // 距离上一个点超过这么久（毫秒）就重新起步，不做平滑，避免长暂停后轨迹被拉偏
        private const val SMOOTHING_RESET_GAP_MS = 10_000L
    }

    private var minDistance = 10
    private var workoutTypeId = ""
    private lateinit var service: RecorderService
    private var lastPressure: Float = -1f

    // 上一个被接受点的原始坐标与时间，用来判断新点是不是真的移动了
    private var lastRawLatitude = Double.NaN
    private var lastRawLongitude = Double.NaN
    private var lastRawTimestamp = 0L

    // 平滑后的坐标与高度
    private var filteredLatitude = Double.NaN
    private var filteredLongitude = Double.NaN
    private var filteredElevation = Double.NaN

    override fun register(service: RecorderService) {
        this.service = service
        minDistance = service.stateHolder.workoutType.minDistance
        workoutTypeId = service.stateHolder.workoutType.id
        EventBus.getDefault().register(this)
    }

    override fun unregister() {
        EventBus.getDefault().unregister(this)
    }

    @Subscribe
    fun onPressureChanged(e: PressureChangeEvent) {
        this.lastPressure = e.pressure
    }

    @Subscribe
    fun onLocationChanged(e: LocationChangeEvent) {
        val state = service.stateHolder.state
        if (state != RecordingState.RUNNING && state != RecordingState.AUTO_PAUSE) {
            return
        }

        val location = e.location

        // 1. 精度太差的点直接丢掉（没有精度信息的点也不收）
        if (!location.hasAccuracy() || location.accuracy <= 0f || location.accuracy > MAX_ACCURACY_METERS) {
            return
        }

        val rawLatLong = locationToLatLong(location)
        val timestamp = LocationUtils.getTimeFor(location)

        if (!lastRawLatitude.isNaN()) {
            val lastRawLatLong = LatLong(lastRawLatitude, lastRawLongitude)
            val distance = abs(rawLatLong.sphericalDistance(lastRawLatLong))
            val timediff = abs(timestamp - lastRawTimestamp)

            // 和官方一样的采样门槛
            if (distance < minDistance || timediff < RecorderService.MIN_DURATION_DIFF) {
                return
            }

            val dtSeconds = timediff / 1000.0
            val impliedSpeed = distance / dtSeconds

            // 2. 超过该运动类型的最高合理速度，判定为跳点
            if (impliedSpeed > maxPlausibleSpeed()) {
                return
            }

            // 3. 系统报的速度很小，位移却远超这段时间该走的距离，判定为静止漂移
            if (location.hasSpeed()) {
                val reportedSpeed = location.speed
                if (reportedSpeed >= 0f) {
                    if (reportedSpeed < STATIONARY_SPEED) {
                        val allowedDistance = reportedSpeed * dtSeconds * 1.5 + 4.0
                        if (distance > allowedDistance) {
                            return
                        }
                    }
                    // 位移算出来的速度远高于系统报的速度，也是跳点
                    val maxByReportedSpeed = reportedSpeed * 2.5 + 3.0
                    if (timediff <= 5000L && impliedSpeed > maxByReportedSpeed) {
                        return
                    }
                }
            }
        }

        // 4. 通过检查的点做平滑后入库
        val alpha = when {
            location.accuracy <= 10f -> SMOOTHING_GOOD
            location.accuracy <= 20f -> SMOOTHING_MEDIUM
            else -> SMOOTHING_POOR
        }
        val gapTooLong = timestamp - lastRawTimestamp > SMOOTHING_RESET_GAP_MS
        if (filteredLatitude.isNaN() || gapTooLong) {
            filteredLatitude = location.latitude
            filteredLongitude = location.longitude
        } else {
            filteredLatitude += alpha * (location.latitude - filteredLatitude)
            filteredLongitude += alpha * (location.longitude - filteredLongitude)
        }

        if (filteredElevation.isNaN()) {
            filteredElevation = if (location.hasAltitude()) location.altitude else 0.0
        } else if (location.hasAltitude() &&
            (!location.hasVerticalAccuracy() || location.verticalAccuracyMeters <= MAX_VERTICAL_ACCURACY_METERS)
        ) {
            filteredElevation += SMOOTHING_ALTITUDE * (location.altitude - filteredElevation)
        }

        lastRawLatitude = location.latitude
        lastRawLongitude = location.longitude
        lastRawTimestamp = timestamp

        val sample = createSampleFromLocation(location, timestamp)
        saveSample(sample)
        EventBus.getDefault().post(RouteSampleEvent(sample))
    }

    private fun maxPlausibleSpeed(): Double = when (workoutTypeId) {
        WorkoutTypeManager.WORKOUT_TYPE_ID_CYCLING -> MAX_SPEED_CYCLING
        WorkoutTypeManager.WORKOUT_TYPE_ID_RUNNING -> MAX_SPEED_RUNNING
        WorkoutTypeManager.WORKOUT_TYPE_ID_WALKING,
        WorkoutTypeManager.WORKOUT_TYPE_ID_HIKING -> MAX_SPEED_WALKING
        else -> MAX_SPEED_DEFAULT
    }

    private fun createSampleFromLocation(location: Location, timestamp: Long) = RouteSample(
        service.stateHolder.workoutId,
        0,
        timestamp,
        service.stateHolder.relativeTime,
        filteredLatitude,
        filteredLongitude,
        filteredElevation,
        0.0,
        location.speed.toDouble(),
        lastPressure
    )

    private fun saveSample(sample: RouteSample) {
        service.instance.db.workoutDao().insertSample(sample)
    }

}