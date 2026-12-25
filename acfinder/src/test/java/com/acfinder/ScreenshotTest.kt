package com.acfinder

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Taps through the real screens. Run: ./gradlew :acfinder:recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val codes = parseCodes(File("src/main/assets/codes.json").readText())

    private fun show(finder: Finder) = compose.setContent { AcFinderTheme { FinderScreen(finder) } }
    private fun shoot(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")

    @Test fun searchRunBeepConfirm() {
        val sender = FakeSender()
        val finder = Finder(codes, sender)
        show(finder)
        shoot("01_search")
        compose.onNodeWithText("Cool 24°C").performClick()
        compose.onNodeWithText("Off").performClick()
        compose.waitForIdle()
        assertEquals(listOf(codes[0].on[0], codes[0].off[0]), sender.sent)

        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Try every code").performClick()
        compose.mainClock.advanceTimeBy(Finder.LISTEN_MS * 4 + 600)
        shoot("02_running")
        compose.onNodeWithText("It beeped").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        shoot("03_which_one")
        compose.onAllNodes(androidx.compose.ui.test.hasText("This one works"))[1].performClick()
        compose.waitForIdle()
        assertEquals(codes[3].id, finder.found?.id)
        shoot("04_found")
    }

    @Test fun noBlaster() {
        show(Finder(codes, FakeSender(available = false)))
        shoot("05_no_blaster")
    }
}
