package com.sroka.whigtablet

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startForegroundService(Intent(this, MotionService::class.java))
        val ha = Ha(getSharedPreferences("whig", MODE_PRIVATE))
        setContent {
            // Lit while in use; once set down for a minute the screen may time out.
            val resting = Motion.resting.value
            LaunchedEffect(resting) {
                if (resting) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF5AA9FF),
                    background = Color(0xFF0E1116),
                    surface = Color(0xFF161B22),
                ),
            ) {
                App(ha, getSharedPreferences("whig", MODE_PRIVATE))
            }
        }
    }
}
