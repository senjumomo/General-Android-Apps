package com.daytekremote

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The sky behind the status bar is always dark enough for white icons.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("remote", Context.MODE_PRIVATE)
        val remotes = Ac.entries.map { ac ->
            val key = if (ac == Ac.Daytek) "state2" else "state${ac.name}"
            Remote(
                ac = ac,
                sender = PhoneIrSender(this),
                scope = lifecycleScope,
                initial = AcState.decode(prefs.getString(key, null), ac.temps) ?: AcState(),
                save = { prefs.edit().putString(key, it.encode()).apply() },
            )
        }
        val last = remotes.indexOfFirst { it.ac.name == prefs.getString("ac", null) }.coerceAtLeast(0)
        setContent {
            RemoteScreen(remotes, last, onPick = { prefs.edit().putString("ac", it.ac.name).apply() }, onReport = { share(it.report()) })
        }
    }

    private fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
    }
}
