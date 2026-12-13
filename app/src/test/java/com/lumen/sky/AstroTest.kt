package com.lumen.sky

import com.lumen.sky.astro.Astro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

class AstroTest {
    private val london = ZoneId.of("Europe/London")

    private fun assertNear(expected: ZonedDateTime, actualMs: Long?, toleranceMin: Long = 3) {
        val diff = abs(expected.toInstant().toEpochMilli() - actualMs!!) / 60_000
        assertTrue("off by $diff min: expected $expected, got ${Instant.ofEpochMilli(actualMs).atZone(expected.zone)}", diff <= toleranceMin)
    }

    @Test
    fun londonMidsummer() {
        val d = Astro.sunDay(LocalDate.of(2024, 6, 21), london, 51.5072, -0.1276)
        assertNear(ZonedDateTime.of(2024, 6, 21, 4, 43, 0, 0, london), d.sunrise)
        assertNear(ZonedDateTime.of(2024, 6, 21, 21, 21, 0, 0, london), d.sunset)
        assertNear(ZonedDateTime.of(2024, 6, 21, 13, 2, 0, 0, london), d.solarNoon)
        assertEquals(62.0, d.noonAltitudeDeg, 0.5)
    }

    @Test
    fun sydneyWinter() {
        val z = ZoneId.of("Australia/Sydney")
        val d = Astro.sunDay(LocalDate.of(2024, 6, 21), z, -33.8688, 151.2093)
        assertNear(ZonedDateTime.of(2024, 6, 21, 7, 0, 0, 0, z), d.sunrise)
        assertNear(ZonedDateTime.of(2024, 6, 21, 16, 54, 0, 0, z), d.sunset)
    }

    @Test
    fun polarNightAndMidnightSun() {
        val z = ZoneId.of("Europe/Oslo")
        val winter = Astro.sunDay(LocalDate.of(2024, 12, 21), z, 69.6492, 18.9553)
        assertTrue(winter.alwaysDown)
        assertNull(winter.sunrise)
        val summer = Astro.sunDay(LocalDate.of(2024, 6, 21), z, 69.6492, 18.9553)
        assertTrue(summer.alwaysUp)
    }

    @Test
    fun moonPhases() {
        // Full moon: 15 Dec 2024 09:02 UTC. New moon: 30 Dec 2024 22:27 UTC.
        val full = ZonedDateTime.of(2024, 12, 15, 9, 2, 0, 0, ZoneId.of("UTC"))
        val illum = Astro.moonIllumination(full.toInstant().toEpochMilli())
        assertTrue(illum.fraction > 0.99)
        assertEquals("Full Moon", Astro.phaseName(illum.phase))
        val from = ZonedDateTime.of(2024, 12, 1, 0, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()
        assertNear(full, Astro.nextPhase(from, 0.5), toleranceMin = 90)
        val newMoon = ZonedDateTime.of(2024, 12, 30, 22, 27, 0, 0, ZoneId.of("UTC"))
        assertNear(newMoon, Astro.nextPhase(full.toInstant().toEpochMilli(), 0.0), toleranceMin = 90)
    }
}
