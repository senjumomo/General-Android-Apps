package com.daytekremote

/**
 * The infrared format of the Daytek DY-12H3A-1C, made by Guangdong MBO. Found with
 * AC Finder ("mbo-8120"); worked out from entry 8120 of
 * https://github.com/ysard/mi_remote_database.
 *
 * Six bytes, each sent next to its complement, low bit first:
 * timer, options, key pressed, fan/swing/power/sleep, mode and temperature, 0x55.
 */
object Signal {
    const val HZ = 38_000

    private const val NO_TIMER = 0xFF
    private const val CANCEL_TIMER = 0xDF

    /** [hours] is what is left on the timer, 0 for none. */
    fun bytes(s: AcState, press: Press, hours: Int = 0, fix: Fix? = null): IntArray {
        // The timer byte leads its pair, unlike the rest.
        val timer = when {
            hours == 0 -> if (press == Press.Timer) CANCEL_TIMER else NO_TIMER
            !s.on -> 0x9F - hours
            press == Press.Timer -> 0x5F - hours
            else -> 0x7F - hours
        }
        val options = bit(s.turbo, 0x08) or bit(s.eco, 0x10) or bit(s.heatBoost, 0x20) or bit(s.display, 0x01)
        val air = s.fan.bits or bit(s.swingLeftRight, 0x10) or (if (s.swingUpDown) 0x04 else 0x08) or
            bit(s.on, 0x02) or bit(s.sleep, 0x01)
        val climate = s.mode.bits or (s.temp - AcState.MIN)
        val out = intArrayOf(timer, timer xor 0xFF) +
            listOf(options, press.code, air, climate, 0x55).flatMap { listOf(it xor 0xFF, it) }
        if (fix != null) for (i in listOf(fix.at - 1, fix.at)) out[i] = out[i] xor fix.mask
        return out
    }

    /** Pulse and gap lengths in microseconds, starting and ending on a pulse. */
    fun pattern(bytes: IntArray): IntArray {
        val out = ArrayList<Int>()
        out += listOf(6000, 7400)
        for (b in bytes) for (i in 0 until 8) {
            out += 520
            out += if (b shr i and 1 == 1) 1620 else 580
        }
        out += listOf(520, 7400, 520)
        return out.toIntArray()
    }

    private fun bit(set: Boolean, mask: Int) = if (set) mask else 0
}
