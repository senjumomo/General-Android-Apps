package com.blackfile

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import com.blackfile.data.Look
import com.blackfile.ui.BlackfileTheme
import com.blackfile.ui.BlackfileUi

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val library = (application as BlackfileApp).library
        setContent {
            LaunchedEffect(library.look) {
                val bars = if (library.look == Look.Dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
            }
            BlackfileTheme(library.look) { BlackfileUi(library) }
        }
    }
}
