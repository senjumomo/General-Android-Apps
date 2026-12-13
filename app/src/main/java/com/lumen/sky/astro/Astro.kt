package com.lumen.sky.astro

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Self-contained solar and lunar ephemeris. It is accurate to within a minute or so,
 * which is plenty for painting a sky. Formulas follow the well-known low-precision
 * algorithms from "Astronomical Algorithms" (Meeus) as popularised by SunCalc.
 *
 * Azimuths are compass bearings in radians (0 = north, clockwise).
 * Altitudes are in radians above the horizon.
 */
object Astro {
    private const val RAD = PI / 180.0
    private const val DAY_MS = 86_400_000.0
    private const val J1970 = 2_440_588.0
    private const val J2000 = 2_451_545.0
    private const val OBLIQUITY = RAD * 23.4397

    /** Altitude used for sunrise/sunset: refraction plus the sun's semi-diameter. */
    const val SUNRISE_ALT = -0.833
    const val CIVIL_ALT = -6.0
    const val NAUTICAL_ALT = -12.0
    const val ASTRO_ALT = -18.0
    const val GOLDEN_ALT = 6.0
    const val BLUE_LOW_ALT = -6.0
    const val BLUE_HIGH_ALT = -4.0

    data class Position(val azimuth: Double, val altitude: Double) {
        val altitudeDeg get() = altitude / RAD
        val azimuthDeg get() = azimuth / RAD
    }

    data class MoonIllumination(
        /** 0 = new, 0.25 = first quarter, 0.5 = full, 0.75 = last quarter. */
        val phase: Double,
        /** Illuminated fraction of the disc, 0..1. */
        val fraction: Double,
    )

    private fun toDays(epochMs: Long) = epochMs / DAY_MS - 0.5 + J1970 - J2000

    private fun rightAscension(l: Double, b: Double) =
        atan2(sin(l) * cos(OBLIQUITY) - tan(b) * sin(OBLIQUITY), cos(l))

    private fun declination(l: Double, b: Double) =
        asin(sin(b) * cos(OBLIQUITY) + cos(b) * sin(OBLIQUITY) * sin(l))

    /** Azimuth measured from south, positive westward (classic formulation). */
    private fun azimuthFromSouth(h: Double, phi: Double, dec: Double) =
        atan2(sin(h), cos(h) * sin(phi) - tan(dec) * cos(phi))

    private fun altitude(h: Double, phi: Double, dec: Double) =
        asin(sin(phi) * sin(dec) + cos(phi) * cos(dec) * cos(h))

    private fun siderealTime(d: Double, lw: Double) = RAD * (280.16 + 360.9856235 * d) - lw

    private fun solarMeanAnomaly(d: Double) = RAD * (357.5291 + 0.98560028 * d)

    private fun eclipticLongitude(m: Double): Double {
        val c = RAD * (1.9148 * sin(m) + 0.02 * sin(2 * m) + 0.0003 * sin(3 * m))
        val perihelion = RAD * 102.9372
        return m + c + perihelion + PI
    }

    private class Equatorial(val ra: Double, val dec: Double, val distKm: Double)

    private fun sunCoords(d: Double): Equatorial {
        val l = eclipticLongitude(solarMeanAnomaly(d))
        return Equatorial(rightAscension(l, 0.0), declination(l, 0.0), 149_598_000.0)
    }

    private fun moonCoords(d: Double): Equatorial {
        val l0 = RAD * (218.316 + 13.176396 * d)
        val m = RAD * (134.963 + 13.064993 * d)
        val f = RAD * (93.272 + 13.229350 * d)
        val dd = RAD * (297.8502 + 12.19074912 * d) // mean elongation
        val ms = solarMeanAnomaly(d)
        // Principal periodic terms: equation of centre, evection, variation, annual equation…
        val l = l0 + RAD * (
            6.289 * sin(m) + 1.274 * sin(2 * dd - m) + 0.658 * sin(2 * dd) - 0.186 * sin(ms) -
                0.059 * sin(2 * m - 2 * dd) - 0.057 * sin(2 * dd - ms - m) + 0.053 * sin(2 * dd + m) +
                0.046 * sin(2 * dd - ms) + 0.041 * sin(m - ms) - 0.035 * sin(dd) - 0.031 * sin(m + ms) -
                0.015 * sin(2 * f - 2 * dd) + 0.011 * sin(m - 4 * dd)
            )
        val b = RAD * (
            5.128 * sin(f) + 0.2806 * sin(m + f) + 0.2777 * sin(m - f) + 0.1732 * sin(2 * dd - f)
            )
        val dist = 385_001.0 - 20_905.0 * cos(m) - 3_699.0 * cos(2 * dd - m) - 2_956.0 * cos(2 * dd) -
            570.0 * cos(2 * m)
        return Equatorial(rightAscension(l, b), declination(l, b), dist)
    }

    private fun refraction(h: Double): Double {
        val hh = if (h < 0) 0.0 else h
        return 0.0002967 / tan(hh + 0.00312536 / (hh + 0.08901179))
    }

    private fun bearing(azFromSouth: Double): Double {
        var b = azFromSouth + PI
        while (b < 0) b += 2 * PI
        while (b >= 2 * PI) b -= 2 * PI
        return b
    }

    fun sunPosition(epochMs: Long, lat: Double, lon: Double): Position {
        val lw = RAD * -lon
        val phi = RAD * lat
        val d = toDays(epochMs)
        val c = sunCoords(d)
        val h = siderealTime(d, lw) - c.ra
        return Position(bearing(azimuthFromSouth(h, phi, c.dec)), altitude(h, phi, c.dec))
    }

    fun moonPosition(epochMs: Long, lat: Double, lon: Double): Position {
        val lw = RAD * -lon
        val phi = RAD * lat
        val d = toDays(epochMs)
        val c = moonCoords(d)
        val h = siderealTime(d, lw) - c.ra
        val alt = altitude(h, phi, c.dec)
        return Position(bearing(azimuthFromSouth(h, phi, c.dec)), alt + refraction(alt))
    }

    fun moonIllumination(epochMs: Long): MoonIllumination {
        val d = toDays(epochMs)
        val s = sunCoords(d)
        val m = moonCoords(d)
        val phi = acos(
            (sin(s.dec) * sin(m.dec) + cos(s.dec) * cos(m.dec) * cos(s.ra - m.ra)).coerceIn(-1.0, 1.0)
        )
        val inc = atan2(s.distKm * sin(phi), m.distKm - s.distKm * cos(phi))
        val angle = atan2(
            cos(s.dec) * sin(s.ra - m.ra),
            sin(s.dec) * cos(m.dec) - cos(s.dec) * sin(m.dec) * cos(s.ra - m.ra),
        )
        val sign = if (angle < 0) -1.0 else 1.0
        return MoonIllumination(
            phase = 0.5 + 0.5 * inc * sign / PI,
            fraction = (1 + cos(inc)) / 2,
        )
    }

    /**
     * Finds the moments in [startMs, endMs] where [altitudeDeg] crosses [targetDeg].
     * Sampled every ten minutes and refined by bisection, so it copes with polar days,
     * polar nights and the moon's irregular schedule alike.
     */
    fun crossings(
        startMs: Long,
        endMs: Long,
        targetDeg: Double,
        altitudeDeg: (Long) -> Double,
    ): List<Crossing> {
        val step = 10 * 60_000L
        val result = mutableListOf<Crossing>()
        var t0 = startMs
        var a0 = altitudeDeg(t0) - targetDeg
        while (t0 < endMs) {
            val t1 = minOf(t0 + step, endMs)
            val a1 = altitudeDeg(t1) - targetDeg
            if ((a0 < 0) != (a1 < 0)) {
                var lo = t0
                var hi = t1
                var alo = a0
                repeat(14) {
                    val mid = (lo + hi) / 2
                    val am = altitudeDeg(mid) - targetDeg
                    if ((am < 0) == (alo < 0)) { lo = mid; alo = am } else hi = mid
                }
                result += Crossing((lo + hi) / 2, rising = a1 > a0)
            }
            t0 = t1
            a0 = a1
        }
        return result
    }

    data class Crossing(val epochMs: Long, val rising: Boolean)

    /** Every interesting solar moment for a local calendar day. */
    data class SunDay(
        val date: LocalDate,
        val dayStartMs: Long,
        val dayEndMs: Long,
        val sunrise: Long?,
        val sunset: Long?,
        val civilDawn: Long?,
        val civilDusk: Long?,
        val nauticalDawn: Long?,
        val nauticalDusk: Long?,
        val goldenMorningEnd: Long?,
        val goldenEveningStart: Long?,
        val blueEveningStart: Long?,
        val solarNoon: Long,
        val noonAltitudeDeg: Double,
        val alwaysUp: Boolean,
        val alwaysDown: Boolean,
    ) {
        val dayLengthMs: Long
            get() = when {
                sunrise != null && sunset != null && sunset > sunrise -> sunset - sunrise
                sunrise != null -> dayEndMs - sunrise
                sunset != null -> sunset - dayStartMs
                alwaysUp -> dayEndMs - dayStartMs
                else -> 0
            }
    }

    fun sunDay(date: LocalDate, zone: ZoneId, lat: Double, lon: Double): SunDay {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val alt = { t: Long -> sunPosition(t, lat, lon).altitudeDeg }
        fun first(target: Double, rising: Boolean) =
            crossings(start, end, target, alt).firstOrNull { it.rising == rising }?.epochMs

        var noon = start
        var noonAlt = -90.0
        var t = start
        while (t <= end) {
            val a = alt(t)
            if (a > noonAlt) { noonAlt = a; noon = t }
            t += 5 * 60_000L
        }
        // refine the peak with a small ternary search
        var lo = noon - 5 * 60_000L
        var hi = noon + 5 * 60_000L
        repeat(20) {
            val m1 = lo + (hi - lo) / 3
            val m2 = hi - (hi - lo) / 3
            if (alt(m1) < alt(m2)) lo = m1 else hi = m2
        }
        noon = (lo + hi) / 2
        noonAlt = alt(noon)

        val sunrise = first(SUNRISE_ALT, true)
        val sunset = first(SUNRISE_ALT, false)
        val minAlt = run {
            var m = 90.0
            var tt = start
            while (tt <= end) { m = minOf(m, alt(tt)); tt += 20 * 60_000L }
            m
        }
        return SunDay(
            date = date,
            dayStartMs = start,
            dayEndMs = end,
            sunrise = sunrise,
            sunset = sunset,
            civilDawn = first(CIVIL_ALT, true),
            civilDusk = first(CIVIL_ALT, false),
            nauticalDawn = first(NAUTICAL_ALT, true),
            nauticalDusk = first(NAUTICAL_ALT, false),
            goldenMorningEnd = first(GOLDEN_ALT, true),
            goldenEveningStart = first(GOLDEN_ALT, false),
            blueEveningStart = first(BLUE_HIGH_ALT, false),
            solarNoon = noon,
            noonAltitudeDeg = noonAlt,
            alwaysUp = sunrise == null && sunset == null && minAlt > SUNRISE_ALT,
            alwaysDown = sunrise == null && sunset == null && noonAlt < SUNRISE_ALT,
        )
    }

    fun moonRiseSet(date: LocalDate, zone: ZoneId, lat: Double, lon: Double): Pair<Long?, Long?> {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val c = crossings(start, end, 0.133) { moonPosition(it, lat, lon).altitudeDeg }
        return c.firstOrNull { it.rising }?.epochMs to c.firstOrNull { !it.rising }?.epochMs
    }

    /** Next moment after [fromMs] where the lunar phase reaches [targetPhase] (0..1). */
    fun nextPhase(fromMs: Long, targetPhase: Double): Long {
        fun dist(t: Long): Double {
            var d = targetPhase - moonIllumination(t).phase
            while (d < 0) d += 1.0
            while (d >= 1) d -= 1.0
            return d
        }
        // Step forward by hours until we wrap past the target, then bisect.
        val hour = 3_600_000L
        var t = fromMs + hour
        var prev = dist(fromMs)
        while (t < fromMs + 31L * 24 * hour) {
            val cur = dist(t)
            if (cur > prev && abs(cur - prev) > 0.5) {
                var lo = t - hour
                var hi = t
                repeat(20) {
                    val mid = (lo + hi) / 2
                    if (dist(mid) > 0.5) hi = mid else lo = mid
                }
                return (lo + hi) / 2
            }
            prev = cur
            t += hour
        }
        return t
    }

    fun phaseName(phase: Double): String {
        val p = ((phase % 1.0) + 1.0) % 1.0
        return when {
            p < 0.0175 || p >= 0.9825 -> "New Moon"
            p < 0.2325 -> "Waxing Crescent"
            p < 0.2675 -> "First Quarter"
            p < 0.4825 -> "Waxing Gibbous"
            p < 0.5175 -> "Full Moon"
            p < 0.7325 -> "Waning Gibbous"
            p < 0.7675 -> "Last Quarter"
            else -> "Waning Crescent"
        }
    }

    /** Local sidereal angle in degrees; it drives the slow wheel of the stars. */
    fun localSiderealDeg(epochMs: Long, lon: Double): Double =
        (280.16 + 360.9856235 * toDays(epochMs) + lon).mod(360.0)
}
