package com.solarframe.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.solarframe.app.ui.SolarFrameApp
import com.solarframe.app.ui.theme.SolarFrameTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SolarFrameTheme {
                SolarFrameApp()
            }
        }
    }
}
