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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every specimen on one sheet, for reviewing the renderers side by side. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h800dp-mdpi")
class ContactSheetTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun allSpecimens() {
        compose.setContent {
            CompositionLocalProvider(LocalSyncRender provides true) {
                Column(Modifier.background(Color.Black)) {
                    Bestiary.all.chunked(5).forEach { row ->
                        Row { row.forEach { e -> Specimen(e, { 12f }, Modifier.size(160.dp), resolution = 160) } }
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/00_contact_sheet.png")
    }
}
