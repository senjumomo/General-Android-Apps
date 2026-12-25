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
        val codes = loadCodes(this)
        val sender = PhoneIrSender(this)
        // Someone who already went through round 1 starts at the first new code.
        val newRound = prefs.contains("current") && prefs.getInt("round", 1) < 2
        if (newRound) prefs.edit().putString("current", codes.first { it.round == 2 }.id).apply()
        prefs.edit().putInt("round", 2).apply()
        val finder = Finder(
            codes = codes,
            sender = sender,
            startAt = prefs.getString("current", null),
            foundId = prefs.getString("found", null),
            save = { current, found ->
                prefs.edit().putString("current", current).putString("found", found).apply()
            },
        )
        val reading = Reading(
            reader = PhoneIrReader(this),
            sender = sender,
            saved = Press.entries.mapNotNull { p -> prefs.getString("read_$p", null)?.let { p to it } }.toMap(),
            save = { press, text -> prefs.edit().putString("read_$press", text).apply() },
        )
        setContent { AcFinderTheme { AcFinderApp(finder, reading) } }
    }
}
