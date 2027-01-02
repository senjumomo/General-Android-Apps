package com.daytekremote

/**
 * The TCL format, 14 bytes, low bit first, the last one the sum of the others.
 *
 * Worked out from IRremoteESP8266's ir_Tcl, entries 4971, 5124 and 8139 of
 * https://github.com/ysard/mi_remote_database, and recordings in SmartIR and Flipper-IRDB.
 * The library puts Turbo on bit 20; two recorded remotes and the database use 40, as here.
 */
object TclSignal {
    fun bytes(s: AcState, press: Press, hours: Int = 0): IntArray {
        val timer = hours > 0
        // An on-timer goes out with the power bit set too, as real remotes do.
        val switches = 0x20 or bit(s.on || timer, 0x04) or bit(timer && s.on, 0x08) or bit(timer && !s.on, 0x10) or
            bit(s.display, 0x40) or bit(s.eco, 0x80)
        val mode = when (s.mode) { Mode.Heat -> 1; Mode.Dry -> 2; Mode.Cool -> 3; Mode.Fan -> 7; Mode.Auto -> 8 }
        val temp = if (s.mode.hasTemp) s.temp else 24
        val fan = when {
            s.turbo -> 5
            s.sleep -> 1
            else -> when (Ac.Alaska.fanNow(s)) { FanSpeed.Auto -> 0; FanSpeed.Low -> 2; FanSpeed.Mid -> 3; FanSpeed.High -> 5 }
        }
        val air = fan or bit(s.swingUpDown, 0x38) or bit(timer || press == Press.Power, 0x40)
        val tenMinutes = hours * 6
        val body = intArrayOf(
            0x23, 0xCB, 0x26, 0x01, 0x00, switches, mode or bit(s.health, 0x10) or bit(s.turbo, 0x40), 31 - temp, air,
            if (s.on) tenMinutes else 0, if (s.on) 0 else tenMinutes, 0,
            // 80 keeps an electric heater off.
            0x80 or bit(s.swingLeftRight, 0x08),
        )
        return body + (body.sum() and 0xFF)
    }

    fun pattern(bytes: IntArray): IntArray {
        val out = ArrayList<Int>()
        out += listOf(3000, 1650)
        for (b in bytes) for (i in 0 until 8) {
            out += 500
            out += if (b shr i and 1 == 1) 1050 else 325
        }
        out += 500
        return out.toIntArray()
    }

    private fun bit(set: Boolean, mask: Int) = if (set) mask else 0
}
