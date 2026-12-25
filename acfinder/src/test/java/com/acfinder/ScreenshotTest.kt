package com.acfinder

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Taps through the real screens. Run: ./gradlew :acfinder:recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val codes = parseCodes(File("src/main/assets/codes.json").readText())

    private fun show(finder: Finder, reading: Reading = Reading(FakeReader(), FakeSender()), onRead: Boolean = false) =
        compose.setContent { AcFinderTheme { AcFinderApp(finder, reading, onRead) } }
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

    @Test fun readReplayAndShare() {
        val signal = codes[0].on
        val sender = FakeSender()
        val reading = Reading(FakeReader(ReadResult.Got(Recording(0, signal))), sender)
        show(Finder(codes, FakeSender(), startAt = codes.first { it.round == 2 }.id), reading)
        shoot("06_new_codes")
        compose.onNodeWithText("Read remote").performClick()
        shoot("07_read_remote")
        compose.onAllNodes(androidx.compose.ui.test.hasText("Read"))[0].performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Send to AC").performClick()
        compose.waitForIdle()
        assertEquals("unknown frequency falls back to 38 kHz", 38_000, sender.last?.first)
        assertArrayEquals(signal, sender.last?.second)
        assertTrue(reading.shareText().contains("COOL_24 0:3000,1650,"))
        shoot("08_recorded")
    }

    @Test fun phoneWithoutReader() {
        // Robolectric is plain Android, so the real reader must report "not found" and not crash.
        val reader = PhoneIrReader(RuntimeEnvironment.getApplication())
        assertFalse(reader.available)
        assertTrue(reader.report, reader.report.contains("android.irself.IrSelfLearningManager: not on this phone"))
        show(Finder(codes, FakeSender()), Reading(reader, FakeSender()), onRead = true)
        shoot("09_no_reader")
    }

    @Test fun noBlaster() {
        show(Finder(codes, FakeSender(available = false)))
        shoot("05_no_blaster")
    }
}

class FakeReader(private val result: ReadResult = ReadResult.Nothing) : IrReader {
    override val available = true
    override val report = "Phone: test"
    override suspend fun read(timeoutMs: Long) = result
}
