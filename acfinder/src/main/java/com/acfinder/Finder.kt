package com.acfinder

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/** Where the search is: which code is next, what was just sent, and what worked. */
class Finder(
    val codes: List<IrCode>,
    private val sender: IrSender,
    startAt: String? = null,
    foundId: String? = null,
    private val save: (current: String, found: String?) -> Unit = { _, _ -> },
) {
    val hasBlaster get() = sender.available

    var index by mutableIntStateOf(codes.indexOfFirst { it.id == startAt }.coerceAtLeast(0))
        private set
    var found by mutableStateOf(codes.firstOrNull { it.id == foundId })
        private set
    var running by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** Codes the AC may have just answered, newest first. Non-empty means we are asking which. */
    var suspects by mutableStateOf<List<IrCode>>(emptyList())
        private set

    /** True once an automatic run has gone through the whole list without being stopped. */
    var reachedEnd by mutableStateOf(false)
        private set

    private var sent = emptyList<IrCode>()

    val current get() = codes[index]

    fun select(i: Int) {
        index = i.coerceIn(codes.indices)
        reachedEnd = false
        error = null
        persist()
    }

    suspend fun sendOn(code: IrCode) = send(code, code.on)
    suspend fun sendOff(code: IrCode) = send(code, code.off)

    private suspend fun send(code: IrCode, pattern: IntArray) {
        error = sender.send(code.hz, pattern)
    }

    /** Sends "on" for each code from the current one, leaving time to hear a beep. */
    suspend fun run() {
        if (reachedEnd) select(0)
        running = true
        sent = emptyList()
        try {
            while (true) {
                sent = (listOf(current) + sent).take(SUSPECTS)
                sendOn(current)
                if (error != null) return
                delay(LISTEN_MS)
                if (index == codes.lastIndex) {
                    reachedEnd = true
                    return
                }
                index++
                persist()
            }
        } finally {
            running = false
        }
    }

    /** The AC beeped during a run. Reactions lag, so the last few codes are all suspects. */
    fun heardBeep() {
        suspects = sent
    }

    fun noneOfThese() {
        suspects = emptyList()
    }

    fun confirm(code: IrCode) {
        found = code
        suspects = emptyList()
        index = codes.indexOf(code)
        reachedEnd = false
        persist()
    }

    fun forget() {
        found = null
        persist()
    }

    private fun persist() = save(current.id, found?.id)

    companion object {
        const val LISTEN_MS = 2000L
        const val SUSPECTS = 3
    }
}
