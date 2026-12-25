package com.acfinder

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("finder", Context.MODE_PRIVATE)
        val finder = Finder(
            codes = loadCodes(this),
            sender = PhoneIrSender(this),
            startAt = prefs.getString("current", null),
            foundId = prefs.getString("found", null),
            save = { current, found ->
                prefs.edit().putString("current", current).putString("found", found).apply()
            },
        )
        setContent { AcFinderTheme { FinderScreen(finder) } }
    }
}
