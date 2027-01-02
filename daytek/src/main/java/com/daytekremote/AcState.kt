package com.daytekremote

/** Operating modes, in the order the keys are shown, with their code in the signal. */
enum class Mode(val label: String, val bits: Int) {
    Cool("Cool", 0x20), Heat("Heat", 0x80), Dry("Dry", 0x40), Fan("Fan", 0x60), Auto("Auto", 0x00);

    val hasTemp get() = this != Dry && this != Fan
    val fans get() = if (this == Dry) listOf(FanSpeed.Low) else FanSpeed.entries
    val hasBoost get() = this == Cool || this == Heat
}

/**
 * The codes are from recordings of a Legion LE-F30RH-IN remote, which has the same closing byte.
 * The published rules give C0, 80 and 40 instead, but on the real AC bit 80 seems to mean °F.
 */
enum class FanSpeed(val label: String, val bits: Int) {
    Auto("Auto", 0x00), Low("Low", 0x60), Mid("Mid", 0x40), High("High", 0x20)
}

/**
 * What was pressed. The AC is told this along with the whole state.
 *
 * The published rules give Temp the odd code 7C. It goes out as 00 instead: with that code
 * the AC takes over the whole state and stays on.
 */
enum class Press(val code: Int) {
    Power(0x00), Mode(0x01), Temp(0x00), Fan(0x05), SwingUpDown(0x04), SwingLeftRight(0x07),
    Turbo(0x0A), Eco(0x0D), Sleep(0x09), HeatBoost(0x1A), Display(0x0B), Timer(0x7C)
}

/** Everything the remote remembers. All of it goes out with every press. */
data class AcState(
    val on: Boolean = false,
    val mode: Mode = Mode.Cool,
    val temp: Int = 24,
    val fan: FanSpeed = FanSpeed.Auto,
    val swingUpDown: Boolean = false,
    val swingLeftRight: Boolean = false,
    val turbo: Boolean = false,
    val eco: Boolean = false,
    val sleep: Boolean = false,
    /** The electric heater, in Heat mode only. */
    val heatBoost: Boolean = false,
    /** Flips with each press of Display; which value means "lit" is the AC's business. */
    val display: Boolean = false,
    /** When the AC will switch itself off (if on) or on (if off), in epoch ms. 0 for no timer. */
    val timerAt: Long = 0,
) {
    /** The speed in use. Dry has only Low; [fan] is kept for the other modes. */
    val fanNow get() = if (fan in mode.fans) fan else mode.fans.first()

    fun withMode(m: Mode) = copy(
        mode = m,
        turbo = turbo && m.hasBoost, eco = eco && m.hasBoost, heatBoost = heatBoost && m == Mode.Heat,
    )

    fun encode() = listOf(
        on, mode, temp, fan, swingUpDown, swingLeftRight, turbo, eco, sleep, heatBoost, display, timerAt,
    ).joinToString(",")

    companion object {
        const val MIN = 16
        const val MAX = 30

        fun decode(text: String?): AcState? = try {
            text?.split(",")?.let { f ->
                AcState(
                    f[0].toBooleanStrict(), Mode.valueOf(f[1]), f[2].toInt().coerceIn(MIN, MAX), FanSpeed.valueOf(f[3]),
                    f[4].toBooleanStrict(), f[5].toBooleanStrict(), f[6].toBooleanStrict(), f[7].toBooleanStrict(),
                    f[8].toBooleanStrict(), f[9].toBooleanStrict(), f[10].toBooleanStrict(), f[11].toLong(),
                )
            }
        } catch (_: RuntimeException) {
            null
        }
    }
}
