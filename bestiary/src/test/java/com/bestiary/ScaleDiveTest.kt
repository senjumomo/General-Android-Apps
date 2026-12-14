package com.bestiary

import com.bestiary.ui.Dive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

class ScaleDiveTest {
    private val steps = 40

    @Test fun cameraNeverJumps() {
        // Sample the whole dive finely: neither the view width nor the camera's turn may leap
        // between neighbouring samples, and the view only ever widens as we go outward.
        val n = Dive.last * steps
        var prevZ = Dive.zAt(0f)
        var prevCam = Dive.camAt(0f)
        var worstTurn = 0.0
        for (k in 1..n) {
            val s = k.toFloat() / steps
            val z = Dive.zAt(s)
            val cam = Dive.camAt(s)
            assertTrue("view narrows at s=$s", z >= prevZ - 1e-9)
            worstTurn = maxOf(worstTurn, abs(cam - prevCam))
            prevZ = z
            prevCam = cam
        }
        // At most ~11 degrees per 1/40 of a stop, i.e. no visible snap.
        assertTrue("camera turned $worstTurn rad in one step", worstTurn < PI / 16)
    }

    @Test fun stopsFrameTheirObject() {
        for (i in 0..Dive.last) assertEquals(Dive.stopZ(i), Dive.zAt(i.toFloat()), 1e-9)
    }

    @Test fun everySwipeMovesOneStop() {
        assertEquals(11, Dive.swipeTarget(10, up = true))
        assertEquals(9, Dive.swipeTarget(10, up = false))
        assertEquals(Dive.last, Dive.swipeTarget(Dive.last, up = true))
        assertEquals(0, Dive.swipeTarget(0, up = false))
    }

    @Test fun rulerRoundTrips() {
        for (s in listOf(0f, 3.5f, 17.25f, Dive.last.toFloat())) {
            assertEquals(Dive.zAt(s), Dive.zAt(Dive.sAtZ(Dive.zAt(s))), 1e-4)
        }
    }
}
