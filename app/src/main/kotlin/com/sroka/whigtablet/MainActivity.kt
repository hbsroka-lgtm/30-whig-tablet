package com.sroka.whigtablet

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The tablet is a remote: picking it up should show the app, not a lock screen.
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        dismissKeyguard()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        startForegroundService(Intent(this, MotionService::class.java))
        val prefs = getSharedPreferences("whig", MODE_PRIVATE)
        val ha = Ha(prefs, applicationContext)
        setContent {
            // Lit while in use; once set down for a minute the screen may time out.
            val resting = Motion.resting.value
            var charging by androidx.compose.runtime.remember { mutableStateOf(isCharging()) }
            androidx.compose.runtime.DisposableEffect(Unit) {
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        charging = isCharging()
                    }
                }
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_POWER_CONNECTED)
                    addAction(Intent.ACTION_POWER_DISCONNECTED)
                }
                registerReceiver(receiver, filter)
                onDispose { unregisterReceiver(receiver) }
            }
            LaunchedEffect(resting, charging) {
                // Plugged in: stay lit (night dim still applies). On battery,
                // let it sleep once it has been set down for a minute.
                if (resting && !charging) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF5CB0FF),
                    background = Color(0xFF1B3366),
                    surface = Color(0xFF27478C),
                ),
            ) {
                App(ha, prefs)
            }
        }
    }

    private fun hideBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onResume() {
        super.onResume()
        hideBars()
        dismissKeyguard()
    }

    private fun dismissKeyguard() {
        try {
            val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (keyguard?.isKeyguardLocked == true) {
                keyguard.requestDismissKeyguard(this, null)
            }
        } catch (e: Exception) { /* lock set to None needs no dismissal */ }
    }

    private fun isCharging(): Boolean = try {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    } catch (e: Exception) {
        false
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }
}
