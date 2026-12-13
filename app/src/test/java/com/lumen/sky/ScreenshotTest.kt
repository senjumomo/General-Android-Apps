package com.lumen.sky

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.lumen.sky.astro.Astro
import com.lumen.sky.model.Place
import com.lumen.sky.model.Places
import com.lumen.sky.ui.LumenApp
import com.lumen.sky.ui.LumenTheme
import com.lumen.sky.ui.Overlay
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Renders Lumen at telling moments of the day. Run: ./gradlew recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val date = LocalDate.of(2026, 12, 13)

    private fun place(name: String) = Places.all.first { it.name == name }

    private fun day(p: Place) = Astro.sunDay(date, p.zone, p.lat, p.lon)

    private fun shoot(
        name: String,
        p: Place,
        at: Long,
        overlay: Overlay = Overlay.None,
        offsetMs: Long = 0,
    ) {
        compose.setContent {
            LumenTheme {
                LumenApp(
                    place = p,
                    devicePlace = null,
                    onPlaceChosen = {},
                    onRequestLocation = {},
                    now = { at },
                    animated = false,
                    initialOverlay = overlay,
                    initialOffsetMs = offsetMs,
                )
            }
        }
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    @Test fun goldenHour() = place("Santorini").let { shoot("01_golden_hour", it, day(it).sunset!! - 22 * 60_000) }

    @Test fun dusk() = place("Santorini").let { shoot("02_dusk", it, day(it).sunset!! + 14 * 60_000) }

    @Test fun night() = place("Santorini").let { shoot("03_night", it, day(it).sunset!! + 4 * 3_600_000) }

    @Test fun blueHourMorning() = place("Kyoto").let { shoot("04_blue_hour", it, day(it).civilDawn!! + 5 * 60_000) }

    @Test fun noon() = place("Honolulu").let { shoot("05_daylight", it, day(it).solarNoon - 2 * 3_600_000) }

    @Test fun polarNight() = place("Tromsø").let { shoot("06_polar_night", it, day(it).solarNoon) }

    @Test fun timeTravel() = place("Banff").let {
        shoot("07_time_travel", it, day(it).sunrise!! - 3 * 3_600_000, offsetMs = 3 * 3_600_000 + 12 * 60_000)
    }

    @Test fun moon() = place("Santorini").let { shoot("08_moon", it, day(it).sunset!! + 3 * 3_600_000, Overlay.Moon) }

    @Test fun places() = place("Santorini").let { shoot("09_places", it, day(it).sunset!! - 22 * 60_000, Overlay.Places) }
}
