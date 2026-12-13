package com.lumen.sky.model

import com.lumen.sky.astro.Astro
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

enum class DayPhase(val title: String, val line: String) {
    Night("Night", "The stars are out."),
    AstroTwilight("First light", "The darkest blue begins to lift."),
    AstroTwilightEvening("Last light", "Night is settling in."),
    NauticalDawn("Twilight", "The horizon starts to glow."),
    NauticalDusk("Twilight", "The horizon holds a little light."),
    BlueHourMorning("Blue hour", "The world turns quietly indigo."),
    BlueHourEvening("Blue hour", "Everything goes soft and indigo."),
    Dawn("Dawn", "Colour gathers along the horizon."),
    Dusk("Dusk", "The sky is still blushing."),
    GoldenMorning("Golden hour", "Low, honeyed light. Long shadows."),
    GoldenEvening("Golden hour", "Warm light, long shadows."),
    Day("Daylight", "Clear light from a high sun."),
}

data class SkyEvent(val label: String, val epochMs: Long)

/** A snapshot of the sky above [place] at [epochMs]. */
class SkyState(val place: Place, val epochMs: Long) {
    val zone = place.zone
    val date: LocalDate = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()

    val sun = Astro.sunPosition(epochMs, place.lat, place.lon)
    val moon = Astro.moonPosition(epochMs, place.lat, place.lon)
    val moonLight = Astro.moonIllumination(epochMs)
    val sunDay: Astro.SunDay = Astro.sunDay(date, zone, place.lat, place.lon)

    val rising: Boolean = Astro.sunPosition(epochMs + 60_000, place.lat, place.lon).altitude > sun.altitude

    val phase: DayPhase = run {
        val a = sun.altitudeDeg
        when {
            a > Astro.GOLDEN_ALT -> DayPhase.Day
            a > Astro.SUNRISE_ALT -> if (rising) DayPhase.GoldenMorning else DayPhase.GoldenEvening
            a > Astro.BLUE_HIGH_ALT -> if (rising) DayPhase.Dawn else DayPhase.Dusk
            a > Astro.BLUE_LOW_ALT -> if (rising) DayPhase.BlueHourMorning else DayPhase.BlueHourEvening
            a > Astro.NAUTICAL_ALT -> if (rising) DayPhase.NauticalDawn else DayPhase.NauticalDusk
            a > Astro.ASTRO_ALT -> if (rising) DayPhase.AstroTwilight else DayPhase.AstroTwilightEvening
            else -> DayPhase.Night
        }
    }

    /** The next noteworthy moment, looking up to two days ahead. */
    val nextEvent: SkyEvent? by lazy {
        val days = listOf(sunDay, Astro.sunDay(date.plusDays(1), zone, place.lat, place.lon))
        days.flatMap { d ->
            listOfNotNull(
                d.civilDawn?.let { SkyEvent("First light", it) },
                d.sunrise?.let { SkyEvent("Sunrise", it) },
                d.goldenMorningEnd?.let { SkyEvent("Golden hour ends", it) },
                d.goldenEveningStart?.let { SkyEvent("Golden hour", it) },
                d.sunset?.let { SkyEvent("Sunset", it) },
                d.blueEveningStart?.let { SkyEvent("Blue hour", it) },
                d.civilDusk?.let { SkyEvent("Nightfall", it) },
            )
        }.filter { it.epochMs > epochMs }.minByOrNull { it.epochMs }
    }

    companion object {
        private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

        fun formatTime(epochMs: Long?, place: Place): String =
            epochMs?.let { Instant.ofEpochMilli(it).atZone(place.zone).format(timeFmt) } ?: "—"

        fun formatDuration(ms: Long): String {
            val totalMin = abs(ms) / 60_000
            val h = totalMin / 60
            val m = totalMin % 60
            return when {
                h == 0L -> "$m min"
                m == 0L -> "${h} h"
                else -> "${h} h ${m} min"
            }
        }

        fun formatShortDuration(ms: Long): String {
            val totalMin = abs(ms) / 60_000
            return "%dh %02dm".format(totalMin / 60, totalMin % 60)
        }
    }
}
