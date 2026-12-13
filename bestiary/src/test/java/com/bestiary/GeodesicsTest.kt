package com.bestiary

import com.bestiary.render.Geodesics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeodesicsTest {
    @Test
    fun raysInsideTheCriticalImpactParameterFallIn() {
        assertTrue(Geodesics.trace(Geodesics.B_CRIT - 0.05).captured)
        assertFalse(Geodesics.trace(Geodesics.B_CRIT + 0.05).captured)
    }

    @Test
    fun weakFieldDeflectionMatchesEinstein() {
        // Far from the hole, light bends by 4M/b (plus a small second-order term).
        for (b in listOf(30.0, 40.0)) {
            val ray = Geodesics.trace(b)
            val expected = 4 / b + 15 * Math.PI / (4 * b * b)
            assertEquals("b=$b", expected, Geodesics.deflection(ray, b), expected * 0.03)
        }
    }

    @Test
    fun closestApproachForGrazingRayIsNearThePhotonSphere() {
        val ray = Geodesics.trace(Geodesics.B_CRIT + 0.001)
        assertEquals(3.0, ray.r.min().toDouble(), 0.1)
    }
}
