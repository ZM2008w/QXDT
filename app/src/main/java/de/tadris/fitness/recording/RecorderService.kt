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
package de.tadris.fitness.recording

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.PowerManager.WakeLock
import de.tadris.fitness.BuildConfig
import de.tadris.fitness.Instance
import de.tadris.fitness.data.WorkoutCapability
import de.tadris.fitness.data.WorkoutTypeManager
import de.tadris.fitness.recording.autostart.AutoStartComponent
import de.tadris.fitness.recording.autostart.AutoStartStateEvent
import de.tadris.fitness.recording.component.AmapRoadAnnouncementComponent
import de.tadris.fitness.recording.component.AnnouncementComponent
import de.tadris.fitness.recording.component.AutoPauseComponent
import de.tadris.fitness.recording.component.AutoStopBackgroundRecordingsComponent
import de.tadris.fitness.recording.component.AutoStopComponent
import de.tadris.fitness.recording.component.ExerciseRecognitionComponent
import de.tadris.fitness.recording.component.GnssComponent
import de.tadris.fitness.recording.component.GpsComponent
import de.tadris.fitness.recording.component.GpsSampleComponent
import de.tadris.fitness.recording.component.GpsStateComponent
import de.tadris.fitness.recording.component.HeartRateComponent
import de.tadris.fitness.recording.component.HeartRateSampleComponent
import de.tadris.fitness.recording.component.PebbleIntegrationComponent
import de.tadris.fitness.recording.component.PressureComponent
import de.tadris.fitness.recording.component.RecorderServiceComponent
import de.tadris.fitness.recording.component.RepetitionSampleComponent
import de.tadris.fitness.recording.component.ServiceNotificationComponent
import de.tadris.fitness.recording.component.TemporaryAggregationComponent
import de.tadris.fitness.recording.event.AggregatedRecordingValuesEvent
import de.tadris.fitness.recording.event.RecordingStateChangeEvent
import de.tadris.fitness.util.WorkoutLogger.Companion.log
import org.greenrobot.eventbus.EventBus
import java.util.concurrent.TimeUnit

/**
 * The RecorderService is responsible for collecting data and publishing it to other app parts like
 * the WorkoutRecorder or RecorderActivity. Also it handles the notification and a watchdog.
 *
 *
 * It starts RecorderServiceComponents depending on the workout type.
 */
class RecorderService : Service() {

    companion object {
        const val EXTRA_WORKOUT_TYPE = "workoutType"
        const val EXTRA_AUTO_STARTED = "autoStarted"

        const val TAG: String = "RecorderService"

        const val MIN_DURATION_DIFF: Int = 500 // minimum time between samples
        private const val COMPONENT_INTERVAL_FAST = 1000
        private const val COMPONENT_INTERVAL_SLOW_MULTIPLIER = 5
    }

    private var wakeLock: WakeLock? = null
    var autoStarted = false

    private val components = mutableListOf<RecorderServiceComponent>()
    private var notificationComponent: ServiceNotificationComponent? = null
    var actions: RecorderServiceActions = RecorderServiceActions(this)

    lateinit var instance: Instance
    lateinit var stateHolder: RecordingStateHolder

    private var mWatchdogRunner: WatchDogRunner? = null
    private var mWatchdogThread: Thread? = null

    private inner class WatchDogRunner : Runnable {
        private var count = 0
        private var running = true

        override fun run() {
            running = true
            try {
                while (running) {
                    count++
                    checkAllComponents(count % COMPONENT_INTERVAL_SLOW_MULTIPLIER == 0)
                    Thread.sleep(COMPONENT_INTERVAL_FAST.toLong())
                }
            } catch (e: InterruptedException) {
                e.printStackTrace()
            }
        }

        fun stop() {
            running = false
        }
    }

    override fun onBind(arg0: Intent?): IBinder? {
        return null
    }

    override fun onCreate() {
        this.instance = Instance.getInstance(baseContext)

        log(TAG, "Service created")
        log(TAG, "App Version Code: " + BuildConfig.VERSION_CODE)
        log(TAG, "Android: " + Build.VERSION.RELEASE + " Sdk: " + Build.VERSION.SDK_INT)
        log(TAG, "Device: " + Build.PRODUCT + " / " + Build.DEVICE + " / " + Build.MODEL)
    }

    private var initialized = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        log(TAG, "onStartCommand")
        super.onStartCommand(intent, flags, startId)

        if (initialized) {
            log(TAG, "onStartCommand called again on existing instance, ignoring setup")
            return START_STICKY
        }
        initialized = true

        stateHolder = RecordingStateHolder()

        val useExisting = Instance.getInstance(this).db.workoutDao().findRunningWorkout() != null
        if (useExisting) {
            stateHolder.initExisting(this)
        } else {
            val workoutType = WorkoutTypeManager.getInstance().getWorkoutTypeById(
                this,
                intent?.getStringExtra(EXTRA_WORKOUT_TYPE)
                    ?: WorkoutTypeManager.WORKOUT_TYPE_ID_OTHER
            )
            stateHolder.initFresh(this, workoutType)
        }

        autoStarted = intent?.getBooleanExtra(EXTRA_AUTO_STARTED, false) ?: false

        acquireWakelock()

        startRelevantComponents()
        actions.register()

        if (autoStarted) {
            actions.start(StartReason.AUTO_START)
        }

        initializeWatchdog()
        val notification = notificationComponent!!.getNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val hasBackgroundLocation = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                    checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
            val useLocationFgsType = stateHolder.workoutType.hasCapability(WorkoutCapability.GPS) &&
                    (!autoStarted || hasBackgroundLocation)
            val serviceType = if (useLocationFgsType) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            }
            startForeground(ServiceNotificationComponent.NOTIFICATION_ID, notification, serviceType)
        } else {
            startForeground(ServiceNotificationComponent.NOTIFICATION_ID, notification)
        }

        return START_STICKY
    }

    override fun onDestroy() {
        log(TAG, "onDestroy")

        actions.unregister()
        stopAllComponents()

        // Shutdown Watchdog
        mWatchdogRunner!!.stop()

        if (wakeLock != null && wakeLock!!.isHeld) {
            wakeLock!!.release()
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun startRelevantComponents() {
        val workoutType = stateHolder.workoutType

        notificationComponent = ServiceNotificationComponent(this)
        startComponent(notificationComponent!!)

        startComponent(AutoPauseComponent())
        startComponent(AutoStopComponent())
        startComponent(TemporaryAggregationComponent())
        startComponent(PebbleIntegrationComponent())
        if (workoutType.hasCapability(WorkoutCapability.GPS)) {
            startComponent(AutoStartComponent())
            startComponent(GpsComponent())
            startComponent(GpsSampleComponent())
            startComponent(GpsStateComponent())
            startComponent(PressureComponent())
            startComponent(GnssComponent())
            if (autoStarted) {
                startComponent(AutoStopBackgroundRecordingsComponent())
            }
        }
        if (workoutType.hasRepetitionCounting()) {
            startComponent(ExerciseRecognitionComponent())
            startComponent(RepetitionSampleComponent())
        }
        startComponent(AnnouncementComponent())
        if (workoutType.hasCapability(WorkoutCapability.GPS)) {
            startComponent(AmapRoadAnnouncementComponent())
        }
        startComponent(HeartRateComponent())
        startComponent(HeartRateSampleComponent())
    }

    private fun startComponent(component: RecorderServiceComponent) {
        synchronized(components) {
            component.register(this)
            components.add(component)
            log(TAG, "Started component " + component.javaClass.simpleName)
        }
    }

    private fun checkAllComponents(alsoSlow: Boolean) {
        synchronized(components) {
            for (component in components) {
                component.checkFast()
                if (alsoSlow) component.checkSlow()
            }
        }
    }

    private fun stopAllComponents() {
        synchronized(components) {
            for (component in components) {
                component.unregister()
                log(TAG, "Stopped component " + component.javaClass.simpleName)
            }
            components.clear()
        }
    }

    private fun initializeWatchdog() {
        if (mWatchdogThread == null || !mWatchdogThread!!.isAlive) {
            mWatchdogRunner = WatchDogRunner()
            mWatchdogThread = Thread(mWatchdogRunner, "WorkoutWatchdog")
        }
        if (!mWatchdogThread!!.isAlive) {
            mWatchdogThread!!.start()
        }
    }

    private fun acquireWakelock() {
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "de.tadris.fitotrack:workout_recorder"
        )
        wakeLock!!.acquire(TimeUnit.HOURS.toMillis(4))
    }

}
