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

package de.tadris.fitness.recording.component

import android.location.Location
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import de.tadris.fitness.data.WorkoutCapability
import de.tadris.fitness.data.WorkoutTypeManager
import de.tadris.fitness.recording.RecorderService
import de.tadris.fitness.recording.RecordingState
import de.tadris.fitness.recording.announcement.TTSController
import de.tadris.fitness.recording.event.LocationChangeEvent
import de.tadris.fitness.recording.event.TTSReadyEvent
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 所有会产生真实位移/距离的运动（骑行、跑步、步行、徒步、轮滑、滑板、划船、游泳等 GPS 类运动）
 * 通过高德 Web 服务逆地理编码查询当前道路、路口，并用 TTS 播报。
 * 跑步机等原地运动没有 GPS 定位，不会启用；只在设置里填写了高德 Web 服务 Key 时工作。
 */
class AmapRoadAnnouncementComponent : RecorderServiceComponent {

    companion object {
        private const val TAG = "AmapRoadAnnouncer"
        private const val QUERY_MIN_INTERVAL_MS = 8_000L
        private const val QUERY_FORCE_INTERVAL_MS = 20_000L
        private const val QUERY_MIN_DISTANCE_M = 25f
        private const val INTERSECTION_NEAR_M = 60
        private const val INTERSECTION_PASSED_DELTA_M = 12
    }

    private lateinit var service: RecorderService
    private lateinit var tts: TTSController
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val querying = AtomicBoolean(false)

    private var enabledForType = false
    private var registered = false
    private var activityName = "运动"
    private var distanceAction = "行进"

    private var lastQueryAt = 0L
    private var distanceSinceQuery = 0f
    private var lastLocation: Location? = null
    private var totalDistanceM = 0f
    private var lastDistanceAnnouncementM = 0f
    private var lastPeriodicAt = 0L

    private var startRoad: String? = null
    private var currentRoad: String? = null

    private var nearIntersectionName: String? = null
    private var nearIntersectionDistance = Double.MAX_VALUE
    private var nearIntersectionSeenAt = 0L
    private val recentlyAnnouncedIntersections = mutableMapOf<String, Long>()

    private val pendingSpeech = ArrayDeque<String>()

    override fun register(service: RecorderService) {
        this.service = service
        val workoutType = service.stateHolder.workoutType
        // 只要有 GPS 位移（会产生真实距离）的运动都启用；跑步机等原地运动没有 GPS，不启用。
        enabledForType = workoutType.hasCapability(WorkoutCapability.GPS) &&
                workoutType.id != WorkoutTypeManager.WORKOUT_TYPE_ID_TREADMILL
        activityName = when (workoutType.id) {
            WorkoutTypeManager.WORKOUT_TYPE_ID_CYCLING -> "骑行"
            WorkoutTypeManager.WORKOUT_TYPE_ID_RUNNING -> "跑步"
            WorkoutTypeManager.WORKOUT_TYPE_ID_WALKING -> "步行"
            WorkoutTypeManager.WORKOUT_TYPE_ID_HIKING -> "徒步"
            WorkoutTypeManager.WORKOUT_TYPE_ID_INLINE_SKATING -> "轮滑"
            WorkoutTypeManager.WORKOUT_TYPE_ID_SKATEBOARDING -> "滑板"
            WorkoutTypeManager.WORKOUT_TYPE_ID_ROWING -> "划船"
            WorkoutTypeManager.WORKOUT_TYPE_ID_SWIMMING -> "游泳"
            else -> workoutType.title.takeIf { it.isNotBlank() } ?: "运动"
        }
        distanceAction = when (workoutType.id) {
            WorkoutTypeManager.WORKOUT_TYPE_ID_RUNNING -> "跑"
            WorkoutTypeManager.WORKOUT_TYPE_ID_CYCLING -> "骑行"
            WorkoutTypeManager.WORKOUT_TYPE_ID_WALKING -> "步行"
            WorkoutTypeManager.WORKOUT_TYPE_ID_HIKING -> "徒步"
            WorkoutTypeManager.WORKOUT_TYPE_ID_INLINE_SKATING,
            WorkoutTypeManager.WORKOUT_TYPE_ID_SKATEBOARDING -> "滑行"
            WorkoutTypeManager.WORKOUT_TYPE_ID_ROWING -> "划行"
            WorkoutTypeManager.WORKOUT_TYPE_ID_SWIMMING -> "游"
            else -> activityName
        }
        tts = TTSController(service, "AmapRoadAnnouncer", ignoreAnnouncementMode = true)
        EventBus.getDefault().register(this)
        registered = true
    }

    override fun unregister() {
        if (registered) {
            EventBus.getDefault().unregister(this)
            registered = false
        }
        executor.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
        tts.destroy()
    }

    @Subscribe
    fun onLocationChanged(e: LocationChangeEvent) {
        if (!enabledForType) return
        val location = e.location
        val prefs = service.instance.userPreferences
        val key = prefs.amapKey.trim()
        if (key.isEmpty() || !prefs.amapRoadAnnouncementEnabled) return
        if (service.stateHolder.state != RecordingState.RUNNING) {
            lastLocation = null
            return
        }
        if (location.hasAccuracy() && location.accuracy > 90f) {
            lastLocation = null
            return
        }

        val now = SystemClock.elapsedRealtime()
        val prev = lastLocation
        if (prev != null) {
            val d = prev.distanceTo(location)
            if (d in 0.5f..150f) {
                totalDistanceM += d
                distanceSinceQuery += d
            }
        }
        lastLocation = Location(location)

        if (now - lastPeriodicAt >= 300_000L) {
            if (lastPeriodicAt != 0L) announceProgress()
            lastPeriodicAt = now
        }
        if (totalDistanceM - lastDistanceAnnouncementM >= 1000f) {
            lastDistanceAnnouncementM = totalDistanceM
            announceProgress()
        }

        val due = (now - lastQueryAt >= QUERY_MIN_INTERVAL_MS && distanceSinceQuery >= QUERY_MIN_DISTANCE_M) ||
                now - lastQueryAt >= QUERY_FORCE_INTERVAL_MS
        if (!due || !querying.compareAndSet(false, true)) return
        lastQueryAt = now
        distanceSinceQuery = 0f
        executor.execute { queryRoad(key, location) }
    }

    @Subscribe
    fun onTtsReady(e: TTSReadyEvent) {
        if (e.id != "AmapRoadAnnouncer" || !e.ttsAvailable) return
        while (pendingSpeech.isNotEmpty()) {
            tts.speak(pendingSpeech.removeFirst())
        }
    }

    private fun queryRoad(key: String, location: Location) {
        try {
            val (lat, lng) = wgs84ToGcj02(location.latitude, location.longitude)
            val url = "https://restapi.amap.com/v3/geocode/regeo" +
                    "?key=" + URLEncoder.encode(key, "UTF-8") +
                    "&location=" + String.format(Locale.US, "%.6f,%.6f", lng, lat) +
                    "&extensions=all&output=JSON"
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            val body = try {
                if (connection.responseCode in 200..299) {
                    connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    Log.w(TAG, "Amap HTTP error: ${connection.responseCode}")
                    null
                }
            } finally {
                connection.disconnect()
            }
            if (body != null) {
                val result = parseResponse(body)
                mainHandler.post { applyResult(result) }
            }
        } catch (ex: Exception) {
            Log.w(TAG, "Amap road query failed: ${ex.javaClass.simpleName}")
        } finally {
            querying.set(false)
        }
    }

    private fun parseResponse(body: String): RoadResult? {
        val root = JSONObject(body)
        if (root.optString("status") != "1") {
            Log.w(TAG, "Amap response not ok: ${root.optString("info")}")
            return null
        }
        val regeo = root.optJSONObject("regeocode") ?: return null

        var road: String? = null
        var roadDistance = Double.MAX_VALUE
        val roads = regeo.optJSONArray("roads")
        if (roads != null) {
            for (i in 0 until roads.length()) {
                val item = roads.optJSONObject(i) ?: continue
                val name = cleanName(item.optString("name"))
                val distance = item.optString("distance").toDoubleOrNull() ?: continue
                if (name != null && distance < roadDistance) {
                    road = name
                    roadDistance = distance
                }
            }
        }
        if (road == null) {
            val comp = regeo.optJSONObject("addressComponent")
            val street = cleanName(comp?.optJSONObject("streetNumber")?.optString("street") ?: "")
            if (street != null) road = street
        }
        if (road != null && roadDistance > 120.0) return null

        var intersection: String? = null
        var intersectionDistance = Double.MAX_VALUE
        val roadinters = regeo.optJSONArray("roadinters")
        if (roadinters != null) {
            for (i in 0 until roadinters.length()) {
                val item = roadinters.optJSONObject(i) ?: continue
                val distance = item.optString("distance").toDoubleOrNull() ?: continue
                if (distance > INTERSECTION_NEAR_M || distance >= intersectionDistance) continue
                val firstName = cleanName(item.optString("first_name"))
                val secondName = cleanName(item.optString("second_name"))
                val name = when {
                    firstName != null && secondName != null -> "${firstName}与${secondName}"
                    firstName != null -> firstName
                    secondName != null -> secondName
                    else -> null
                } ?: continue
                intersection = name
                intersectionDistance = distance
            }
        }
        return RoadResult(road, intersection, intersectionDistance)
    }

    private fun applyResult(result: RoadResult?) {
        if (result == null) return
        val now = SystemClock.elapsedRealtime()

        // 先判断是否已经离开上一次接近的路口
        val prevName = nearIntersectionName
        if (prevName != null) {
            val newName = result.intersection
            val movedAway = newName != prevName ||
                    (result.intersectionDistance > nearIntersectionDistance + INTERSECTION_PASSED_DELTA_M)
            val wasNear = now - nearIntersectionSeenAt <= 90_000L
            if (movedAway && wasNear) {
                val lastAnnounced = recentlyAnnouncedIntersections[prevName] ?: 0L
                if (now - lastAnnounced > 30_000L) {
                    recentlyAnnouncedIntersections[prevName] = now
                    speakNow("已通过${prevName}路口。")
                }
            }
        }
        nearIntersectionName = result.intersection
        nearIntersectionDistance = result.intersectionDistance
        nearIntersectionSeenAt = if (result.intersection != null) now else 0L

        val road = result.road
        if (road != null && road != currentRoad) {
            val old = currentRoad
            currentRoad = road
            if (startRoad == null) startRoad = road
            if (old == null) {
                speakNow("开始${activityName}，当前在${road}。")
            } else {
                speakNow("已离开${old}，现在进入${road}，正在${activityName}。")
            }
        }
    }

    private fun announceProgress() {
        val road = currentRoad ?: return
        val start = startRoad ?: road
        val km = (totalDistanceM / 1000f).toDouble()
        val kmText = if (km < 0.1) "0.1" else String.format(Locale.CHINA, "%.1f", km)
        val routeText = if (start != road) "本次从${start}到${road}" else "当前在${road}"
        speakNow("正在${activityName}，当前在${road}，已${distanceAction}${kmText}公里，${routeText}。")
    }

    private fun speakNow(text: String) {
        if (!tts.isTtsAvailable) {
            if (pendingSpeech.size < 6) pendingSpeech.addLast(text)
            return
        }
        mainHandler.post { tts.speak(text) }
    }

    private fun cleanName(raw: String): String? {
        val name = raw.trim()
        if (name.isEmpty() || name == "[]" || name == "null") return null
        return name
    }

    private data class RoadResult(
        val road: String?,
        val intersection: String?,
        val intersectionDistance: Double,
    )

    private fun wgs84ToGcj02(latitude: Double, longitude: Double): Pair<Double, Double> {
        val a = 6378245.0
        val ee = 0.00669342162296594323
        val dlng = transformLng(longitude - 105.0, latitude - 35.0)
        val dlat = transformLat(longitude - 105.0, latitude - 35.0)
        val radlat = latitude / 180.0 * Math.PI
        var magic = sin(radlat)
        magic = 1 - ee * magic * magic
        val sqrtmagic = sqrt(magic)
        val dlon = (dlng * 180.0) / (a / sqrtmagic * cos(radlat) * Math.PI)
        val dLat = (dlat * 180.0) / ((a * (1 - ee)) / (magic * sqrtmagic) * Math.PI)
        return Pair(latitude + dLat, longitude + dlon)
    }

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * Math.PI) + 20.0 * sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * Math.PI) + 40.0 * sin(y / 3.0 * Math.PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * Math.PI) + 320 * sin(y * Math.PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLng(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * Math.PI) + 20.0 * sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * Math.PI) + 40.0 * sin(x / 3.0 * Math.PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * Math.PI) + 300.0 * sin(x / 30.0 * Math.PI)) * 2.0 / 3.0
        return ret
    }
}
