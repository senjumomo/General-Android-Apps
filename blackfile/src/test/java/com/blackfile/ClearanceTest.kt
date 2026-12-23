package com.blackfile

import com.blackfile.data.Clearance
import org.junit.Assert.assertEquals
import org.junit.Test

class ClearanceTest {
    @Test fun levelsStartAtTheirThresholds() {
        assertEquals(Clearance(1, 0, 0, 5), Clearance.of(0))
        assertEquals(1, Clearance.of(4).level)
        assertEquals(Clearance(2, 5, 5, 15), Clearance.of(5))
        assertEquals(0.5f, Clearance.of(10).progress)
    }

    @Test fun theTopLevelIsFull() {
        val top = Clearance.of(9000)
        assertEquals(7, top.level)
        assertEquals(null, top.next)
        assertEquals(1f, top.progress)
    }
}
