package com.acfinder

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The three key presses that are enough to work out an air conditioner's format. */
enum class Press(val label: String, val how: String) {
    COOL_24("Cool 24°C", "Set the remote to 25°C, start reading, then press TEMP down once."),
    COOL_25("Cool 25°C", "Leave the remote on 24°C, start reading, then press TEMP up once."),
    OFF("Off", "Start reading, then press the power key so the remote turns off."),
}

class Reading(
    val reader: IrReader,
    private val sender: IrSender,
    saved: Map<Press, String> = emptyMap(),
    private val save: (Press, String) -> Unit = { _, _ -> },
) {
    val recordings = mutableStateMapOf<Press, Recording>().apply {
        saved.forEach { (press, text) -> Recording.decode(text)?.let { put(press, it) } }
    }
    var listeningFor by mutableStateOf<Press?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    suspend fun read(press: Press) {
        listeningFor = press
        message = null
        try {
            when (val result = reader.read(TIMEOUT_MS)) {
                is ReadResult.Got -> {
                    recordings[press] = result.recording
                    save(press, result.recording.encode())
                }
                ReadResult.Nothing -> message = "No signal arrived. Hold the remote's tip a few centimetres from the phone's top edge and try again."
                is ReadResult.Failed -> message = result.why
            }
        } finally {
            listeningFor = null
        }
    }

    suspend fun replay(press: Press) {
        val r = recordings[press] ?: return
        // Readers may report no frequency; nearly every AC remote uses 38 kHz.
        message = sender.send(r.hz.takeIf { it in 30_000..60_000 } ?: 38_000, r.pattern)
    }

    /** Slow on/off light, easy to see through a camera, unlike a 0.2 s code. */
    suspend fun blink() {
        message = sender.send(38_000, IntArray(9) { 200_000 })
    }

    fun shareText() = buildString {
        appendLine("AC Finder")
        appendLine(reader.report)
        recordings.toSortedMap().forEach { (press, r) -> appendLine("${press.name} ${r.encode()}") }
    }.trim()

    private companion object {
        const val TIMEOUT_MS = 20_000L
    }
}
