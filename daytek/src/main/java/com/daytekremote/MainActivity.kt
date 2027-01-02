package com.daytekremote

import android.content.Context
import android.content.Intent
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
            initial = AcState.decode(prefs.getString("state2", null)) ?: AcState(),
            save = { prefs.edit().putString("state2", it.encode()).apply() },
        )
        setContent { RemoteScreen(remote, onReport = { share(remote.report()) }) }
    }

    private fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
    }
}
