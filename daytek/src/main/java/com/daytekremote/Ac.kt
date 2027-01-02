package com.daytekremote

/** The air conditioners this remote knows, and what each can do. */
enum class Ac(val label: String, val temps: IntRange) {
    /** Daytek DY-12H3A-1C. */
    Daytek("Daytek", 16..30) {
        override fun fans(mode: Mode) = if (mode == Mode.Dry) listOf(FanSpeed.Low) else FanSpeed.entries
        override fun bytes(state: AcState, press: Press, hours: Int) = Signal.bytes(state, press, hours)
        override fun pattern(bytes: IntArray) = Signal.pattern(bytes)
    },

    /** An Alaska that answered AC Finder's TCL112AC. */
    Alaska("Alaska", 16..31) {
        override fun fans(mode: Mode) = when (mode) {
            Mode.Dry -> listOf(FanSpeed.Auto)
            Mode.Fan -> FanSpeed.entries - FanSpeed.Auto
            else -> FanSpeed.entries
        }
        override fun bytes(state: AcState, press: Press, hours: Int) = TclSignal.bytes(state, press, hours)
        override fun pattern(bytes: IntArray) = TclSignal.pattern(bytes)
    };

    abstract fun fans(mode: Mode): List<FanSpeed>

    /** [hours] is what is left on the timer, 0 for none. */
    abstract fun bytes(state: AcState, press: Press, hours: Int = 0): IntArray

    /** Pulse and gap lengths in microseconds, starting and ending on a pulse. */
    abstract fun pattern(bytes: IntArray): IntArray

    /** The speed in use. Some modes allow only some speeds; the chosen one is kept for the others. */
    fun fanNow(s: AcState) = if (s.fan in fans(s.mode)) s.fan else fans(s.mode).first()
}
