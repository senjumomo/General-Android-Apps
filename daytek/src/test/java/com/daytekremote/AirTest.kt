package com.daytekremote

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.InfiniteAnimationPolicy
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Lets the endless animation run, which Compose otherwise stops in tests. The frames end up in build/film. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h720dp-hdpi")
class AirTest {
    private object KeepGoing : InfiniteAnimationPolicy {
        override suspend fun <R> onInfiniteOperation(block: suspend () -> R): R = block()
    }
    @get:Rule val compose = createComposeRule(KeepGoing)
    private var shot = 0

    private fun frame(ms: Long): android.graphics.Bitmap {
        compose.mainClock.advanceTimeBy(ms)
        val b = compose.onRoot().fetchSemanticsNode().root.let { (it as ViewRootForTest).view }.let { v ->
            android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
        }
        File("build/film").mkdirs()
        File("build/film/%03d.png".format(shot++)).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return b
    }

    @Test fun airMovesOnlyWhileTheAcIsOn() {
        compose.mainClock.autoAdvance = false
        lateinit var remote: Remote
        compose.setContent {
            val scope = rememberCoroutineScope()
            remote = androidx.compose.runtime.remember { Remote(Ac.Daytek, FakeSender(), scope, AcState(fan = FanSpeed.High)) }
            RemoteScreen(listOf(remote, Remote(Ac.Alaska, FakeSender(), scope)), dark = false)
        }
        frame(500)
        assertTrue("still while off", frame(500).sameAs(frame(500)))
        fun press(change: Remote.() -> Unit, frames: Int) { compose.runOnUiThread { remote.change() }; repeat(frames) { frame(80) } }
        press({ power() }, 24)
        assertFalse("moves while on", frame(80).sameAs(frame(80)))
        repeat(3) { press({ temp(-1) }, 5) }
        press({ swingUpDown() }, 14)
        press({ mode(Mode.Heat) }, 14)
        repeat(3) { press({ temp(1) }, 5) }
        press({ mode(Mode.Dry) }, 16)
        press({ mode(Mode.Fan) }, 14)
        press({ power() }, 10)
        frame(2000)
        assertTrue("still again once off", frame(500).sameAs(frame(500)))
    }
}
