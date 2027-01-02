package com.daytekremote

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps the remote's state and sends it after each press. Main thread only. */
class Remote(
    private val sender: IrSender,
    private val scope: CoroutineScope,
    initial: AcState = AcState(),
    private val now: () -> Long = System::currentTimeMillis,
    initialFix: Fix? = null,
    private val saveFix: (Fix?) -> Unit = {},
    private val save: (AcState) -> Unit = {},
) {
    val hasBlaster get() = sender.available

    var state by mutableStateOf(initial)
        private set
    /** What makes the AC show °C, once found. */
    var fix by mutableStateOf(initialFix)
        private set
    var sending by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private val queue = ArrayDeque<Pair<Press, IntArray>>()

    init {
        tick()
    }

    /** Hours left on the timer, rounded up. */
    val hoursLeft get() = if (state.timerAt == 0L) 0 else ((state.timerAt - now() + HOUR - 1) / HOUR).toInt().coerceIn(0, MAX_HOURS)

    fun power() = press(Press.Power) { it.copy(on = !it.on, sleep = false, timerAt = 0) }
    fun mode(m: Mode) = press(Press.Mode) { it.withMode(m) }
    fun temp(by: Int) {
        val t = (state.temp + by).coerceIn(AcState.MIN, AcState.MAX)
        if (state.mode.hasTemp) press(Press.Temp) { it.copy(temp = t) }
    }
    fun fan(f: FanSpeed) { if (f in state.mode.fans) press(Press.Fan) { it.copy(fan = f) } }
    fun swingUpDown() = press(Press.SwingUpDown) { it.copy(swingUpDown = !it.swingUpDown) }
    fun swingLeftRight() = press(Press.SwingLeftRight) { it.copy(swingLeftRight = !it.swingLeftRight) }
    fun turbo() { if (state.mode.hasBoost) press(Press.Turbo) { it.copy(turbo = !it.turbo) } }
    fun eco() { if (state.mode.hasBoost) press(Press.Eco) { it.copy(eco = !it.eco) } }
    fun heatBoost() { if (state.mode == Mode.Heat) press(Press.HeatBoost) { it.copy(heatBoost = !it.heatBoost) } }
    fun display() = press(Press.Display) { it.copy(display = !it.display) }
    fun sleep() = press(Press.Sleep) { it.copy(sleep = !it.sleep, fan = if (it.sleep) it.fan else FanSpeed.Low) }

    /** Off in [hours] if the AC is on, on in [hours] if it is off; 0 cancels. */
    fun timer(hours: Int) = press(Press.Timer, evenWhenOff = true) {
        it.copy(timerAt = if (hours == 0) 0 else now() + hours.coerceIn(1, MAX_HOURS) * HOUR)
    }

    /** How far the search for the °C setting has come; it can stop and go on. */
    var searchAt by mutableIntStateOf(0)
        private set
    var searching by mutableStateOf(false)
        private set
    private var trials: Job? = null

    /** Sends the whole search, from where it stopped, until [stopSearch]. */
    fun search() {
        if (searchAt >= Fix.SEARCH.size) searchAt = 0
        searching = true
        runTrials {
            while (searchAt < Fix.SEARCH.size) {
                transmitOn(Fix.SEARCH[searchAt])
                delay(SEARCH_GAP_MS)
                searchAt++
            }
            // Some trials set a timer or a fan speed; this puts the AC back.
            transmitOn(null)
            searching = false
        }
    }

    fun stopSearch() {
        trials?.cancel()
        searching = false
    }

    /** Brings back °F with a plain signal, then sends [trial] alone. */
    fun check(trial: Fix) = runTrials {
        transmitOn(null)
        delay(CHECK_GAP_MS)
        transmitOn(trial)
    }

    private fun runTrials(block: suspend () -> Unit) {
        tick()
        trials?.cancel()
        queue.clear()
        keep(state.copy(on = true, sleep = false, timerAt = 0))
        trials = scope.launch { block() }
    }

    private suspend fun transmitOn(trial: Fix?) {
        error = sender.send(Signal.HZ, Signal.pattern(Signal.bytes(state, Press.Power, 0, trial)))
    }

    fun keepFix(found: Fix?) {
        fix = found
        saveFix(found)
    }

    /** Follows the AC when its timer runs out. */
    fun tick() {
        if (state.timerAt != 0L && now() >= state.timerAt) keep(state.copy(on = !state.on, timerAt = 0))
    }

    // While the AC is off, settings are only remembered: any signal might wake it.
    private fun press(press: Press, evenWhenOff: Boolean = press == Press.Power, change: (AcState) -> AcState) {
        tick()
        keep(change(state))
        if (state.on || evenWhenOff) send(press, fix)
    }

    private fun send(press: Press, fix: Fix?) {
        // Quick taps on one key need only the last result.
        if (queue.lastOrNull()?.first == press) queue.removeLast()
        queue += press to Signal.pattern(Signal.bytes(state, press, hoursLeft, fix))
        if (!sending) {
            sending = true
            scope.launch { drain() }
        }
    }

    private suspend fun drain() {
        try {
            while (true) {
                val (_, pattern) = queue.removeFirstOrNull() ?: break
                error = sender.send(Signal.HZ, pattern)
                delay(GAP_MS)
            }
        } finally {
            sending = false
        }
    }

    private fun keep(new: AcState) {
        state = new
        save(new)
    }

    companion object {
        const val HOUR = 3_600_000L
        const val MAX_HOURS = 24
        const val GAP_MS = 120L
        const val SEARCH_GAP_MS = 300L
        const val CHECK_GAP_MS = 1_500L
    }
}
