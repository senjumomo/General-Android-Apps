package com.daytekremote

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalTest {
    private val cool24 = AcState(on = true)
    private fun hex(s: AcState, press: Press, hours: Int = 0) = Signal.bytes(s, press, hours).joinToString(" ") { "%02x".format(it) }

    /** The signal that AC Finder sent when the real AC answered. */
    @Test fun turningOnIsTheSignalTheAcAnswered() {
        val line = File("../acfinder/src/main/assets/codes.json").readLines().first { "\"mbo-8120\"" in it }
        val sent = Regex("\"on\":\\[([\\d,]+)]").find(line)!!.groupValues[1].split(",").map { it.toInt() }
        assertArrayEquals(sent.toIntArray(), Signal.pattern(Signal.bytes(cool24, Press.Power)))
    }

    @Test fun eachKeySetsItsOwnBits() {
        assertEquals("ff 00 ff 00 ff 00 f5 0a d7 28 aa 55", hex(cool24, Press.Power))
        assertEquals("ff 00 ef 10 f2 0d f5 0a d7 28 aa 55", hex(cool24.copy(eco = true), Press.Eco))
        assertEquals("ff 00 ff 00 f2 0d f5 0a d7 28 aa 55", hex(cool24, Press.Eco))
        assertEquals("ff 00 f7 08 f5 0a f5 0a d7 28 aa 55", hex(cool24.copy(turbo = true), Press.Turbo))
        assertEquals("ff 00 fe 01 f4 0b f5 0a d7 28 aa 55", hex(cool24.copy(display = true), Press.Display))
        assertEquals("ff 00 ff 00 f6 09 34 cb d7 28 aa 55", hex(cool24.copy(sleep = true, fan = FanSpeed.Low), Press.Sleep))
        assertEquals("ff 00 ff 00 fb 04 f9 06 d7 28 aa 55", hex(cool24.copy(swingUpDown = true), Press.SwingUpDown))
        assertEquals("ff 00 ff 00 f8 07 e5 1a d7 28 aa 55", hex(cool24.copy(swingLeftRight = true), Press.SwingLeftRight))
        assertEquals("ff 00 df 20 e5 1a f5 0a 7b 84 aa 55", hex(AcState(on = true, mode = Mode.Heat, temp = 20, heatBoost = true), Press.HeatBoost))
        assertEquals("ff 00 ff 00 ff 00 f7 08 d7 28 aa 55", hex(cool24.copy(on = false), Press.Power))
        assertEquals("ff 00 ff 00 83 7c f5 0a d1 2e aa 55", hex(cool24.copy(temp = 30), Press.Temp))
    }

    @Test fun aFixFlipsOneBitAndItsComplement() {
        assertEquals(Fix.SEARCH.size, Fix.SEARCH.toSet().size)
        assertEquals(18, Fix.FAILED.toSet().size)
        assertEquals(null, Fix.of("5"))
        for (fix in Fix.SEARCH) {
            assertEquals(fix, Fix.of(fix.id))
            val plain = Signal.bytes(cool24, Press.Power); val fixed = Signal.bytes(cool24, Press.Power, 0, fix)
            assertEquals(listOf(fix.at - 1, fix.at), plain.indices.filter { plain[it] != fixed[it] })
            for (i in fixed.indices step 2) assertEquals(0xFF, fixed[i] xor fixed[i + 1])
        }
    }

    @Test fun timerBytes() {
        fun first(s: AcState, press: Press, hours: Int) = Signal.bytes(s, press, hours)[0]
        val off = cool24.copy(on = false)
        assertEquals(0x5E, first(cool24, Press.Timer, 1))
        assertEquals(0x47, first(cool24, Press.Timer, 24))
        assertEquals(0x7C, first(cool24, Press.Temp, 3))
        assertEquals(0x9E, first(off, Press.Timer, 1))
        assertEquals(0x87, first(off, Press.Timer, 24))
        assertEquals(0xDF, first(cool24, Press.Timer, 0))
        assertEquals(0xFF, first(cool24, Press.Temp, 0))
    }

    @Test fun everyStateIsSendable() {
        for (mode in Mode.entries) for (fan in mode.fans) for (temp in AcState.MIN..AcState.MAX) for (press in Press.entries) {
            val bytes = Signal.bytes(AcState(true, mode, temp, fan), press)
            assertEquals(12, bytes.size)
            for (i in bytes.indices step 2) assertEquals(0xFF, bytes[i] xor bytes[i + 1])
            val p = Signal.pattern(bytes)
            assertTrue(p.size % 2 == 1 && p.sum() < 2_000_000 && p.all { it > 0 })
        }
    }

    @Test fun stateSurvivesSaving() {
        val s = AcState(true, Mode.Heat, 19, FanSpeed.Mid, true, true, true, true, true, true, true, 1_234_567_890_123)
        assertEquals(s, AcState.decode(s.encode()))
        assertEquals(null, AcState.decode("nonsense"))
        assertEquals(null, AcState.decode(null))
    }
}
