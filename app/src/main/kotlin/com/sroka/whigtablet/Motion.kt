package com.sroka.whigtablet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import kotlin.math.sqrt

/** True while the tablet has been sitting still. The screen is then allowed to sleep. */
object Motion {
    val resting = mutableStateOf(false)
}

/**
 * Watches the motion sensor. Still for a minute: let the screen sleep.
 * Picked up or tilted: turn the screen back on.
 */
class MotionService : Service(), SensorEventListener {
    private var cpuLock: PowerManager.WakeLock? = null
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
    private var reference: FloatArray? = null
    private var stillSince = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("motion", "Wake when lifted", NotificationManager.IMPORTANCE_MIN),
        )
        val notification = Notification.Builder(this, "motion")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("30 Whig Tablet")
            .setContentText("Sleeps when set down, wakes when lifted")
            .build()
        startForeground(1, notification)

        // Keeps the processor awake so the sensor keeps reporting while the screen is off.
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (cpuLock == null) {
            cpuLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "whig:motion").apply { acquire() }
            // Keeps Wi-Fi from dozing so Home Assistant is always reachable.
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
            wifiLock = wifi.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "whig:wifi").apply { acquire() }
            val sensors = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
        return START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent) {
        val now = SystemClock.elapsedRealtime()
        val v = event.values.copyOf(3)
        val ref = reference
        if (ref == null) {
            reference = v
            stillSince = now
            return
        }
        val distance = sqrt((0..2).sumOf { ((v[it] - ref[it]) * (v[it] - ref[it])).toDouble() }).toFloat()
        if (!Motion.resting.value) {
            // Any real movement restarts the countdown.
            if (distance > 0.8f) {
                reference = v
                stillSince = now
            } else if (now - stillSince > 60_000) {
                Motion.resting.value = true
            }
        } else if (distance > 2.0f) {
            // Lifted or tilted: wake the screen.
            Motion.resting.value = false
            reference = v
            stillSince = now
            val power = getSystemService(Context.POWER_SERVICE) as PowerManager
            @Suppress("DEPRECATION")
            power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "whig:wake",
            ).acquire(8000)
            // Bring the remote forward over the lock screen.
            try {
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
                )
            } catch (e: Exception) { /* screen wake alone still helps */ }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        (getSystemService(Context.SENSOR_SERVICE) as SensorManager).unregisterListener(this)
        cpuLock?.release()
        wifiLock?.release()
        super.onDestroy()
    }
}
