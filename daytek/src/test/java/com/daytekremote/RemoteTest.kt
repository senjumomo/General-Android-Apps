package com.daytekremote

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Uses the real screen. Run: ./gradlew :daytek:recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xxhdpi")
class RemoteTest {
    @get:Rule val compose = createComposeRule()
    private val sender = FakeSender()
    private var clock = 1_000_000_000L
    private lateinit var remote: Remote
    private lateinit var alaska: Remote

    private fun show(initial: AcState = AcState(), dark: Boolean = false, by: FakeSender = sender) {
        compose.setContent {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            if (!::remote.isInitialized) {
                remote = Remote(Ac.Daytek, by, scope, initial, { clock })
                alaska = Remote(Ac.Alaska, by, scope, now = { clock })
            }
            RemoteScreen(listOf(remote, alaska), dark = dark)
        }
        compose.waitForIdle()
    }
    private fun tap(text: String) { compose.onNode(hasText(text) and hasClickAction()).performClick(); settle() }
    private fun press(name: String) { compose.onNodeWithContentDescription(name).performClick(); settle() }
    /** Lets queued signals go out; they are spaced in time. */
    private fun settle() { compose.mainClock.advanceTimeBy(5 * Remote.GAP_MS); compose.waitForIdle() }
    private fun shoot(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")
    private fun sent() = sender.sent.last().let { p -> (0 until 12).map { b -> (0 until 8).sumOf { i -> (if (p[3 + (b * 8 + i) * 2] > 1000) 1 else 0) shl i } } }

    @Test fun ecoAndTheRest() {
        show()
        shoot("01_off")
        press("Turn on")
        assertEquals(listOf(0xFF, 0, 0xFF, 0, 0xFF, 0, 0xF5, 0x0A, 0xD7, 0x28, 0xAA, 0x55), sent())
        tap("Eco")
        assertEquals("eco bit and key", listOf(0x10, 0x0D), listOf(sent()[3], sent()[5]))
        press("Cooler"); press("Swing up-down"); tap("High")
        assertEquals("eco stays on with later keys", 0x10, sent()[3])
        assertEquals("high fan, swing, on", 0x20 or 0x04 or 0x02, sent()[7])
        assertEquals("cool 23", 0x27, sent()[9])
        shoot("02_cool_eco")
        assertTrue(remote.report(), "Eco: FF 00 EF 10 F2 0D F5 0A D7 28 AA 55\nTemp: FF 00 EF 10 FF 00 F5 0A D8 27 AA 55" in remote.report())
        tap("Eco")
        assertEquals(listOf(0, 0x0D), listOf(sent()[3], sent()[5]))
    }

    @Test fun heatInTheDark() {
        show(AcState(on = true, temp = 21, eco = true), dark = true)
        compose.onNodeWithText("Heater").assertIsNotEnabled()
        tap("Heat"); tap("Heater")
        assertEquals(0x30, sent()[3])
        shoot("03_heat_dark")
        compose.onAllNodes(hasText("Fan") and hasClickAction())[0].performClick()
        settle()
        assertFalse("eco and heater do not exist in fan mode", remote.state.eco || remote.state.heatBoost)
        compose.onNodeWithText("Eco").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Warmer").assertIsNotEnabled()
        assertEquals(0, sent()[3])
    }

    /** The round of modes after which the real AC showed °F with version 1.3. */
    @Test fun dryDoesNotLeaveTheFanOnLow() {
        show()
        press("Turn on")
        val first = sent()
        fun mode(name: String) { compose.onAllNodes(hasText(name) and hasClickAction())[0].performClick(); settle() }
        listOf("Cool", "Heat", "Dry").forEach(::mode)
        assertEquals("dry runs on low", 0x60, sent()[7] and 0xE0)
        listOf("Fan", "Auto", "Cool").forEach(::mode)
        assertEquals("as when it was turned on, but for the key", first.filterIndexed { i, _ -> i !in 4..5 }, sent().filterIndexed { i, _ -> i !in 4..5 })
    }

    @Test fun alaskaHasItsOwnStateAndSignals() {
        show(AcState(on = true, temp = 20))
        tap("Alaska")
        compose.onNodeWithContentDescription("24 degrees").assertExists()
        press("Turn on")
        fun tcl() = sender.sent.last().let { p -> (0 until 14).map { b -> (0 until 8).sumOf { i -> (if (p[3 + (b * 8 + i) * 2] > 700) 1 else 0) shl i } } }
        assertEquals(listOf(0x23, 0xCB, 0x26, 0x01, 0x00, 0x24, 0x03, 0x07, 0x40, 0, 0, 0, 0x80, 0x03), tcl())
        tap("Eco"); tap("Health"); press("Swing left-right")
        assertEquals(listOf(0xA4, 0x13, 0x88), listOf(tcl()[5], tcl()[6], tcl()[12]))
        shoot("06_alaska")
        tap("Sleep"); tap("Turbo")
        assertFalse("turbo ends sleep", alaska.state.sleep)
        tap("Dry")
        assertEquals("dry has only the automatic fan", 0, tcl()[8])
        compose.onNodeWithText("Low").assertIsNotEnabled()
        tap("Daytek")
        compose.onNodeWithContentDescription("20 degrees").assertExists()
        press("Warmer")
        assertEquals("cool 21 to the Daytek", 0x25, sent()[9])
    }

    @Test fun timerRunsDown() {
        show(AcState(on = true))
        tap("Timer"); press("One hour more"); press("One hour more")
        compose.onNode(androidx.compose.ui.test.isDialog()).captureRoboImage("screenshots/04_timer.png")
        tap("Set timer")
        assertEquals("off in 3 h", 0x5C, sent()[0])
        clock += Remote.HOUR + 1
        press("Warmer")
        assertEquals("2 h left, sent with another key", 0x7D, sent()[0])
        clock += 2 * Remote.HOUR
        compose.runOnIdle { remote.tick() }
        compose.waitForIdle()
        assertFalse("the AC has switched itself off", remote.state.on)
        val count = sender.sent.size
        tap("Heat")
        assertEquals("nothing is sent while off", count, sender.sent.size)
        press("Turn on")
        assertEquals(0x80 or 9, sent()[9])
        assertEquals(0xFF, sent()[0])
    }

    @Test fun quickTapsSendOnlyTheLastTemperature() {
        show(AcState(on = true))
        compose.runOnIdle { repeat(5) { remote.temp(-1) }; remote.eco() }
        settle()
        assertEquals(19, remote.state.temp)
        assertEquals("the first tap, the last temperature, and Eco", 3, sender.sent.size)
        assertEquals(listOf(0x10, 0x23), listOf(sent()[3], sent()[9]))
    }

    @Test fun phoneWithoutBlaster() {
        show(by = FakeSender(available = false))
        compose.onNodeWithText("This phone has no infrared light").assertExists()
    }

    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
    fun smallPhone() { show(AcState(on = true, mode = Mode.Auto)); shoot("05_small_phone") }

    @Test @Config(sdk = [34], qualifiers = "w360dp-h760dp-xxhdpi")
    fun everythingOnWithLargeText() {
        androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>().resources.configuration.fontScale = 1.3f
        show(AcState(on = true, mode = Mode.Heat, temp = 29, eco = true, turbo = true, sleep = true, heatBoost = true, swingUpDown = true, swingLeftRight = true, timerAt = clock + 12 * Remote.HOUR))
        shoot("07_everything_on")
    }

    @Test fun otherSkies() {
        show(AcState(on = true, mode = Mode.Dry))
        shoot("08_dry")
        compose.onAllNodes(hasText("Fan") and hasClickAction())[0].performClick(); settle()
        shoot("09_fan")
    }
}

class FakeSender(override val available: Boolean = true) : IrSender {
    val sent = mutableListOf<IntArray>()
    override suspend fun send(hz: Int, pattern: IntArray): String? { assertEquals(38_000, hz); sent += pattern; return null }
}
