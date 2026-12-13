package com.bestiary

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.bestiary.model.Bestiary
import com.bestiary.render.LocalSyncRender
import com.bestiary.render.Specimen
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Development aid: renders the specimens listed (as "id[@seconds] ...") in the file named by
 * the bestiary.preview system property, three to a row. Skipped when no such file exists.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w720dp-h900dp-mdpi")
class PreviewTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun preview() {
        val file = File(System.getProperty("bestiary.preview") ?: "/nonexistent")
        assumeTrue(file.exists())
        val specs = file.readText().split(Regex("\\s+")).filter { it.isNotBlank() }.map {
            val parts = it.split("@")
            Bestiary.byId(parts[0])!! to (parts.getOrNull(1)?.toFloat() ?: 12f)
        }
        val px = (file.parentFile?.let { File(it, "preview_size.txt") }?.takeIf { it.exists() }?.readText()?.trim()?.toInt() ?: 240)
        compose.setContent {
            CompositionLocalProvider(LocalSyncRender provides true) {
                Column(Modifier.background(Color.Black)) {
                    specs.chunked(3).forEach { row ->
                        Row { row.forEach { (e, t) -> Specimen(e, { t }, Modifier.size(px.dp)) } }
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage(file.parentFile!!.resolve("preview.png").path)
    }
}
