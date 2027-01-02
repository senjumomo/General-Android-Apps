package com.daytekremote

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TclSignalTest {
    private val cool24 = AcState(on = true)
    private fun hex(s: AcState, press: Press = Press.Mode, hours: Int = 0) =
        TclSignal.bytes(s, press, hours).joinToString(" ") { "%02x".format(it) }

    /** The signals AC Finder sent when the real Alaska answered. */
    @Test fun powerIsTheSignalTheAcAnswered() {
        val line = File("../acfinder/src/main/assets/codes.json").readLines().first { "\"TCL112AC\"" in it }
        fun sent(key: String) = Regex("\"$key\":\\[([\\d,]+)]").find(line)!!.groupValues[1].split(",").map { it.toInt() }.toIntArray()
        assertArrayEquals(sent("on"), TclSignal.pattern(TclSignal.bytes(cool24, Press.Power)))
        assertArrayEquals(sent("off"), TclSignal.pattern(TclSignal.bytes(cool24.copy(on = false), Press.Power)))
    }

    /** From recordings of real TCL remotes (SmartIR 1661 and 1900). */
    @Test fun matchesRecordedRemotes() {
        assertEquals("23 cb 26 01 00 24 03 0f 00 00 00 00 80 cb", hex(cool24.copy(temp = 16)))
        assertEquals("23 cb 26 01 00 24 03 00 00 00 00 00 80 bc", hex(cool24.copy(temp = 31)))
        assertEquals("23 cb 26 01 00 24 01 0f 02 00 00 00 80 cb", hex(AcState(true, Mode.Heat, 16, FanSpeed.Low)))
        assertEquals("23 cb 26 01 00 24 08 00 03 00 00 00 80 c4", hex(AcState(true, Mode.Auto, 31, FanSpeed.Mid)))
        assertEquals("23 cb 26 01 00 24 08 0f 05 00 00 00 80 d5", hex(AcState(true, Mode.Auto, 16, FanSpeed.High)))
    }

    @Test fun eachKeySetsItsOwnBits() {
        fun byte(i: Int, s: AcState, hours: Int = 0) = TclSignal.bytes(s, Press.Mode, hours)[i]
        assertEquals("eco", 0xA4, byte(5, cool24.copy(eco = true)))
        assertEquals("display off", 0x64, byte(5, cool24.copy(display = true)))
        assertEquals("turbo", listOf(0x43, 5), cool24.copy(turbo = true).let { listOf(byte(6, it), byte(8, it)) })
        assertEquals("health", 0x13, byte(6, cool24.copy(health = true)))
        assertEquals("sleep", 1, byte(8, cool24.copy(sleep = true)))
        assertEquals("up-down", 0x38, byte(8, cool24.copy(swingUpDown = true)))
        assertEquals("left-right", 0x88, byte(12, cool24.copy(swingLeftRight = true)))
        // As recorded: 2c .. 78 0c 00 for off in 2 hours, 34 .. 78 00 18 for on in 4.
        val swing = cool24.copy(swingUpDown = true)
        assertEquals(listOf(0x2C, 0x78, 0x0C, 0), listOf(5, 8, 9, 10).map { byte(it, swing, 2) })
        assertEquals(listOf(0x34, 0x78, 0, 0x18), listOf(5, 8, 9, 10).map { byte(it, swing.copy(on = false), 4) })
    }

    @Test fun everyStateAddsUp() {
        for (mode in Mode.entries) for (fan in FanSpeed.entries) for (temp in Ac.Alaska.temps) for (press in Press.entries) {
            val b = TclSignal.bytes(AcState(true, mode, temp, fan, true, true, mode.hasBoost, mode.hasBoost), press, 24)
            assertEquals(14, b.size)
            assertTrue(b.all { it in 0..255 })
            assertEquals(b.take(13).sum() and 0xFF, b[13])
            assertEquals(227, TclSignal.pattern(b).size)
        }
    }
}
