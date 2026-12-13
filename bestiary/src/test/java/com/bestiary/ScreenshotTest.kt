package com.bestiary

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.bestiary.render.LocalSyncRender
import com.bestiary.ui.BestiaryApp
import com.bestiary.ui.BestiaryTheme
import com.bestiary.ui.Screen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders Bestiary's screens. Run: ./gradlew :bestiary:recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String, vararg screens: Screen) {
        compose.setContent {
            CompositionLocalProvider(LocalSyncRender provides true) {
                BestiaryTheme { BestiaryApp(start = listOf(Screen.Home) + screens, animated = false) }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    @Test fun home() = shoot("01_home")
    @Test fun sagittarius() = shoot("02_sgra", Screen.Specimen("sgra"))
    @Test fun m87() = shoot("03_m87", Screen.Specimen("m87"))
    @Test fun wormhole() = shoot("04_wormhole", Screen.Specimen("wormhole"))
    @Test fun pulsar() = shoot("05_crab", Screen.Specimen("crab"))
    @Test fun betelgeuse() = shoot("06_betelgeuse", Screen.Specimen("betelgeuse"))
    @Test fun dyson() = shoot("07_dyson", Screen.Specimen("dyson"))
    @Test fun omegaCen() = shoot("08_omegacen", Screen.Specimen("omegacen"))
    @Test fun scaleHuman() = shoot("09_scale_you", Screen.Scale(null))
    @Test fun scaleNeutronStar() = shoot("10_scale_crab", Screen.Scale("crab"))
    @Test fun scaleGalaxy() = shoot("11_scale_halo", Screen.Scale("halo"))
    @Test fun scaleSgrA() = shoot("12_scale_sgra", Screen.Scale("sgra"))
    @Test fun scaleBetelgeuse() = shoot("13_scale_betelgeuse", Screen.Scale("betelgeuse"))
    @Test fun scaleRogue() = shoot("14_scale_rogue", Screen.Scale("rogue"))
    @Test fun scaleTon618() = shoot("15_scale_ton618", Screen.Scale("ton618"))
}
