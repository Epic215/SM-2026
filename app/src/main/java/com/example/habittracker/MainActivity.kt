package com.example.habittracker

import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.habittracker.ui.navigation.AppNavigation
import com.example.habittracker.ui.theme.HabitTrackerTheme

class MainActivity : ComponentActivity() {

    private val focusBlockManager get() = (application as HabitTrackerApp).focusBlockManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HabitTrackerTheme {
                AppNavigation()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        focusBlockManager.onAppResumed()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            val screenOn = getSystemService(PowerManager::class.java)?.isInteractive == true
            if (screenOn) focusBlockManager.onAppLeft()
        }
    }
}
