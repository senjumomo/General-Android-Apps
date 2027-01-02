package com.daytekremote

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("remote", Context.MODE_PRIVATE)
        val remote = Remote(
            sender = PhoneIrSender(this),
            scope = lifecycleScope,
            initial = AcState.decode(prefs.getString("state", null)) ?: AcState(),
            initialFix = Fix.of(prefs.getString("fix", null)),
            saveFix = { prefs.edit().putString("fix", it?.id).apply() },
            save = { prefs.edit().putString("state", it.encode()).apply() },
        )
        setContent { RemoteScreen(remote) }
    }
}
