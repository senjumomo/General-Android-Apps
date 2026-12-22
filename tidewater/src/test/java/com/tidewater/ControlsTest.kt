package com.tidewater

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h866dp-xhdpi")
class ControlsTest {
    @get:Rule
    val compose = createComposeRule()

    private var look by mutableStateOf(Look())
    private var stage by mutableStateOf<Stage>(Stage.Running)
    private var tilt by mutableStateOf(false)
    private var turn = Offset.Zero
    private var zoom = 1f
    private var homes = 0
    private var cover = Offset.Zero

    private fun show(stats: Stats = Stats(60, 12.4f, 590, 1277)) = compose.setContent {
        Box(Modifier.background(Color(0xFF4E8A93))) {
            Controls(look, stage, stats, tilt, { look = it }, { tilt = it }, { x, y -> turn += Offset(x, y) }, { zoom *= it }, { homes++ }, { x, y -> cover = Offset(x, y) })
        }
    }

    private fun picture() = compose.onNodeWithContentDescription("rock arch", substring = true)

    @Test
    fun fingersMoveTheCamera() {
        show()
        picture().performTouchInput { swipe(Offset(200f, 500f), Offset(500f, 560f)) }
        compose.waitForIdle()
        assertTrue("turn $turn", turn.x in 100f..150f && turn.y in 15f..30f) // in dp, less the touch slop if any
        assertEquals(1f, zoom)
        picture().performTouchInput { pinch(Offset(300f, 500f), Offset(200f, 500f), Offset(500f, 500f), Offset(600f, 500f)) }
        compose.waitForIdle()
        assertTrue("zoom $zoom", zoom in .4f..0.6f)
        picture().performTouchInput { doubleClick(Offset(300f, 500f)) }
        compose.waitForIdle()
        assertEquals(1, homes)
    }

    @Test
    fun sheetChangesTheScene() {
        show()
        compose.onRoot().captureRoboImage("screenshots/01_closed.png")
        compose.onNodeWithText("Controls").performClick()
        compose.waitForIdle()
        assertEquals(.42f, cover.y)
        compose.onRoot().captureRoboImage("screenshots/02_open.png")
        compose.onNodeWithText("Ultra").performClick().assertIsSelected()
        assertEquals(Tier.ULTRA, look.tier); assertEquals(.8f, look.scale)
        compose.onNode(hasContentDescription("Time of day")).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        assertEquals(1f, look.sun)
        compose.onNodeWithText("12:00").assertIsDisplayed()
        compose.onNode(hasContentDescription("Focus")).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        assertEquals(false, look.focusLock)
        compose.onNodeWithText("60.0 m").assertIsDisplayed()
        compose.onNodeWithText("Look around", substring = true).performScrollTo().performClick()
        assertTrue(tilt)
        compose.onRoot().captureRoboImage("screenshots/03_scrolled.png")
        assertEquals("the sheet must not turn the camera", Offset.Zero, turn)
        compose.onNodeWithText("Hide controls").performClick()
        compose.waitForIdle()
        assertEquals(0f, cover.y)
    }

    @Test
    fun stillHidesEverythingUntilTapped() {
        show()
        compose.onNodeWithText("Take a still").performClick()
        compose.waitForIdle()
        assertTrue(look.still)
        compose.onNodeWithText("Controls").assertDoesNotExist()
        picture().performTouchInput { swipe(Offset(200f, 500f), Offset(500f, 560f)) }
        assertEquals(Offset.Zero, turn)
        picture().performClick()
        compose.mainClock.advanceTimeBy(1000)
        assertTrue(!look.still)
    }

    @Test
    fun saysWhatItIsDoing() {
        stage = Stage.Loading
        show()
        compose.onNodeWithText("Setting the scene").assertIsDisplayed()
        stage = Stage.Failed
        compose.waitForIdle()
        compose.onNodeWithText("could not start", substring = true).assertIsDisplayed()
        compose.onRoot().captureRoboImage("screenshots/04_failed.png")
    }

    @Test
    @Config(qualifiers = "w866dp-h400dp-land-xhdpi")
    fun fitsSideways() {
        show(Stats(30, null, 1277, 590, hot = true))
        compose.onNodeWithText("Controls").performClick()
        compose.waitForIdle()
        assertEquals(-.36f, cover.x)
        compose.onRoot().captureRoboImage("screenshots/05_landscape.png")
    }
}
