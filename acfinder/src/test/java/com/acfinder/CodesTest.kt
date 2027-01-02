package com.acfinder

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CodesTest {
    private val codes = parseCodes(File("src/main/assets/codes.json").readText())

    @Test fun everySignalFitsAndroidsLimits() = codes.forEach { c ->
        listOf(c.on, c.off).forEach { p ->
            assertTrue("${c.id} must end on a pulse", p.size % 2 == 1)
            assertTrue("${c.id} has an empty pulse", p.all { it > 0 })
            // ConsumerIrService rejects anything longer than 2 seconds.
            assertTrue("${c.id} is too long", p.sum() < 2_000_000)
        }
        assertTrue(c.id, c.hz in 30_000..60_000)
    }

    @Test fun idsAreUniqueAndLikelyOnesComeFirst() {
        assertEquals(codes.size, codes.map { it.id }.toSet().size)
        assertEquals("TCL112AC", codes.first().id)
        val inOrder = codes.sortedWith(compareBy({ it.round }, { !it.likely }))
        assertEquals(inOrder.map { it.id }, codes.map { it.id })
        assertTrue("round 2 adds codes", codes.count { it.round == 2 } > 50)
    }

    @Test fun theMakersOwnVariantsComeLast() {
        assertEquals(3, codes.last().round)
        assertEquals(7, codes.count { it.round == 3 })
        val tcl = codes.first { it.id == "mbo-11842" }
        assertEquals(listOf(0x23, 0xCB, 0x26, 1, 0, 0x24, 3, 7, 0x40, 0, 0, 0, 0, 0x83), tclBytes(tcl.on).toList())
    }

    /** Decodes the TCL signal by hand, independently of the generator. */
    @Test fun tclSignalSaysCool24() {
        val on = tclBytes(codes.first().on)
        val off = tclBytes(codes.first().off)
        assertArrayEquals(intArrayOf(0x23, 0xCB, 0x26), on.copyOfRange(0, 3))
        for (b in listOf(on, off)) assertEquals("checksum", b.dropLast(1).sum() and 0xFF, b.last())
        assertEquals("power on", 1, on[5] shr 2 and 1)
        assertEquals("power off", 0, off[5] shr 2 and 1)
        assertEquals("cool", 3, on[6] and 0xF)
        assertEquals("temperature", 24, 31 - (on[7] and 0xF))
    }

    /** Header pulse and gap, then a short gap for 0 and a long one for 1, low bit first. */
    private fun tclBytes(p: IntArray) = IntArray(14) { byte ->
        (0 until 8).sumOf { bit -> (if (p[2 + (byte * 8 + bit) * 2 + 1] > 700) 1 else 0) shl bit }
    }
}
