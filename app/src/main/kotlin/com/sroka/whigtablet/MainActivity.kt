package com.sroka.whigtablet

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The remote stays lit while it is open, so it never has to wake up.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val ha = Ha(getSharedPreferences("whig", MODE_PRIVATE))
        setContent {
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
