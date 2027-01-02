package com.daytekremote

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps the remote's state and sends it after each press. Main thread only. */
class Remote(
    val ac: Ac,
    private val sender: IrSender,
    private val scope: CoroutineScope,
    initial: AcState = AcState(),
    private val now: () -> Long = System::currentTimeMillis,
    private val save: (AcState) -> Unit = {},
) {
    val hasBlaster get() = sender.available

    var state by mutableStateOf(initial)
        private set
    var sending by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** The latest signals, newest last, to compare with what the AC did. */
    private val log = ArrayDeque<String>()

    fun report() = "AC Remote ${BuildConfig.VERSION_NAME}, ${ac.label}\nNow: $state\n" +
        log.joinToString("\n").ifEmpty { "Nothing sent since the app was opened" }

    private val queue = ArrayDeque<Pair<Press, IntArray>>()

    init {
        tick()
    }

    /** Hours left on the timer, rounded up. */
    val hoursLeft get() = if (state.timerAt == 0L) 0 else ((state.timerAt - now() + HOUR - 1) / HOUR).toInt().coerceIn(0, MAX_HOURS)

    fun power() = press(Press.Power) { it.copy(on = !it.on, sleep = false, timerAt = 0) }
    fun mode(m: Mode) = press(Press.Mode) { it.withMode(m) }
    fun temp(by: Int) {
        val t = (state.temp + by).coerceIn(ac.temps)
        if (state.mode.hasTemp) press(Press.Temp) { it.copy(temp = t) }
    }
    fun fan(f: FanSpeed) { if (f in ac.fans(state.mode)) press(Press.Fan) { it.copy(fan = f) } }
    fun swingUpDown() = press(Press.SwingUpDown) { it.copy(swingUpDown = !it.swingUpDown) }
    fun swingLeftRight() = press(Press.SwingLeftRight) { it.copy(swingLeftRight = !it.swingLeftRight) }
    fun turbo() { if (state.mode.hasBoost) press(Press.Turbo) { it.copy(turbo = !it.turbo, sleep = it.sleep && (it.turbo || ac == Ac.Daytek)) } }
    fun eco() { if (state.mode.hasBoost) press(Press.Eco) { it.copy(eco = !it.eco) } }
    fun heatBoost() { if (state.mode == Mode.Heat) press(Press.HeatBoost) { it.copy(heatBoost = !it.heatBoost) } }
    fun health() = press(Press.Health) { it.copy(health = !it.health) }
    fun display() = press(Press.Display) { it.copy(display = !it.display) }
    fun sleep() = press(Press.Sleep) {
        when {
            it.sleep -> it.copy(sleep = false)
            ac == Ac.Daytek -> it.copy(sleep = true, fan = FanSpeed.Low)
            // Sleep is a fan speed of its own here, so Turbo and Sleep exclude each other.
            else -> it.copy(sleep = true, turbo = false)
        }
    }

    /** Off in [hours] if the AC is on, on in [hours] if it is off; 0 cancels. */
    fun timer(hours: Int) = press(Press.Timer, evenWhenOff = true) {
        it.copy(timerAt = if (hours == 0) 0 else now() + hours.coerceIn(1, MAX_HOURS) * HOUR)
    }

    /** Follows the AC when its timer runs out. */
    fun tick() {
        if (state.timerAt != 0L && now() >= state.timerAt) keep(state.copy(on = !state.on, timerAt = 0))
    }

    // While the AC is off, settings are only remembered: any signal might wake it.
    private fun press(press: Press, evenWhenOff: Boolean = press == Press.Power, change: (AcState) -> AcState) {
        tick()
        keep(change(state))
        if (!state.on && !evenWhenOff) return
        // Quick taps on one key need only the last result.
        if (queue.lastOrNull()?.first == press) queue.removeLast()
        val bytes = ac.bytes(state, press, hoursLeft)
        queue += press to ac.pattern(bytes)
        log += "$press: " + bytes.joinToString(" ") { "%02X".format(it) }
        if (log.size > 40) log.removeFirst()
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
    }
}
