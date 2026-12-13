package com.bestiary

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.bestiary.model.Bestiary
import com.bestiary.render.LensedImage
import com.bestiary.render.Specimen
import com.bestiary.render.blackHoleStyle
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AsyncRenderTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun timing() {
        val s = blackHoleStyle(Bestiary.byId("sgra")!!)!!
        repeat(3) {
            val t0 = System.nanoTime()
            val img = LensedImage(360, s)
            val t1 = System.nanoTime()
            img.render(5f)
            val t2 = System.nanoTime()
            println("TIMING build=${(t1 - t0) / 1e6} ms render=${(t2 - t1) / 1e6} ms")
        }
    }

    @Test
    fun asyncPath() {
        compose.setContent { Specimen(Bestiary.byId("sgra")!!, { 5f }, Modifier.size(300.dp)) }
        Thread.sleep(4000)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/async_sgra.png")
    }
}
