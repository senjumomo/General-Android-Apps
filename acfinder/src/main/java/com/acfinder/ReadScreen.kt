package com.acfinder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ReadScreen(reading: Reading) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var job by remember { mutableStateOf<Job?>(null) }
    fun start(block: suspend () -> Unit) {
        if (job?.isActive != true) job = scope.launch { block() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { job?.cancel() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (reading.reader.available) {
            Text("Copy your remote", style = Title)
            Text("This phone seems to have an IR reader. Hold the remote's tip 3 to 5 cm from the phone's top edge.", style = Body)
            reading.reader.doubt?.let { Text(it, style = Body, color = Warn) }
            Press.entries.forEach { press -> PressCard(reading, press, ::start) { job?.cancel() } }
        } else {
            Text("No IR reader found", style = Title)
            Text("This phone can send IR, but the app found no way to receive it. Share the details below so this can be double-checked. A USB-C IR dongle that can learn would do the same job.", style = Body)
        }
        reading.message?.let { Text(it, style = Body, color = Warn) }
        PlainKey(if (reading.recordings.isEmpty()) "Share phone details" else "Share recordings", Modifier.fillMaxWidth()) {
            context.shareText(reading.shareText())
        }
        if (!reading.reader.available || reading.reader.doubt != null) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).padding(16.dp)) {
                Text("Can the phone's own remote app copy a remote?", style = Label)
                Text("Then its permissions and code may show how. This lists them, along with the names of apps here that can send IR.", style = Body)
                Spacer(Modifier.height(10.dp))
                PlainKey("Inspect the phone's remote app", Modifier.fillMaxWidth(), enabled = reading.listeningFor == null) {
                    start {
                        val found = withContext(Dispatchers.IO) { describeRemoteApps(context) }
                        context.shareText("${reading.reader.report}\n$found")
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).padding(16.dp)) {
            Text("Is the phone sending at all?", style = Label)
            Text("Look at the phone's top edge through another phone's front camera, in a dark room. It should blink five times.", style = Body)
            Spacer(Modifier.height(10.dp))
            PlainKey("Blink the IR light", Modifier.fillMaxWidth(), enabled = reading.listeningFor == null) { start { reading.blink() } }
        }
    }
}

@Composable
private fun PressCard(reading: Reading, press: Press, start: (suspend () -> Unit) -> Unit, cancel: () -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).padding(16.dp)) {
        val recording = reading.recordings[press]
        val listening = reading.listeningFor == press
        Text(press.label, style = Label)
        Text(
            when {
                listening -> "Listening. Press the key on the remote now."
                recording != null -> "Recorded, ${recording.pattern.size} pulses and gaps."
                else -> press.how
            },
            style = Body, color = if (listening || recording != null) Cold else Dim,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val free = reading.listeningFor == null
            when {
                listening -> PlainKey("Cancel", Modifier.weight(1f), onClick = cancel)
                recording != null -> {
                    PlainKey("Read again", Modifier.weight(1f), enabled = free) { start { reading.read(press) } }
                    PlainKey("Send to AC", Modifier.weight(1f), enabled = free) { start { reading.replay(press) } }
                }
                else -> PlainKey("Read", Modifier.weight(1f), enabled = free) { start { reading.read(press) } }
            }
        }
    }
