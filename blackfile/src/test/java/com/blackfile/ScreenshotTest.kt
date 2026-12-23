package com.blackfile

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.test.FakeImageLoaderEngine
import coil3.test.default
import com.blackfile.data.Library
import com.blackfile.data.Look
import com.blackfile.data.ObjectClass
import com.blackfile.data.Query
import com.blackfile.data.Sort
import com.blackfile.ui.BlackfileTheme
import com.blackfile.ui.BlackfileUi
import com.blackfile.ui.Screen
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.sin

/** Renders the screens with made-up files. Run: ./gradlew :blackfile:recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    /** A misty landscape, painted here so that no outside picture is needed. */
    private fun landscape(seed: Int): Bitmap {
        val w = 900; val h = 1100
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val hue = (seed * 67 % 360).toFloat()
        fun col(s: Float, v: Float) = android.graphics.Color.HSVToColor(floatArrayOf(hue, s, v))
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), col(0.25f, 0.75f), col(0.35f, 0.35f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        p.color = col(0.08f, 0.95f); c.drawCircle(w * 0.68f, h * 0.27f, 74f, p)
        for (k in 0..4) {
            p.color = col(0.4f, 0.48f - k * 0.09f)
            val path = android.graphics.Path().apply { moveTo(0f, h.toFloat()) }
            for (x in 0..w step 12) path.lineTo(x.toFloat(), h * (0.45f + k * 0.11f) + 44 * sin(x / (95f + 23 * k) + seed + k * 2f) + 15 * sin(x / 31f + k))
            path.lineTo(w.toFloat(), h.toFloat()); path.close(); c.drawPath(path, p)
        }
        return b
    }

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun images() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val engine = FakeImageLoaderEngine.Builder()
            .intercept({ it is String && it.endsWith(".jpg") }, landscape(3).asImage())
            .default(landscape(5).asImage()).build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(context).components { add(engine) }.build())
    }

    private fun show(library: Library, vararg screens: Screen, query: Query = Query()) {
        compose.setContent { BlackfileTheme(library.look) { BlackfileUi(library, listOf(Screen.Home) + screens, query) } }
        if (library.catalog == null) compose.waitUntil(5000) { !library.loading }
        compose.waitForIdle()
    }

    private fun shoot(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")

    private fun waitFor(text: String) = compose.waitUntil(8000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test fun home() { show(Samples.library()); waitFor("File of the day"); shoot("01_home") }

    @Test fun homeClasses() {
        show(Samples.library()); waitFor("File of the day")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Series"))
        shoot("02_home_classes")
    }

    @Test fun browse() { show(Samples.library(), Screen.Browse, query = Query(sort = Sort.Rating)); waitFor("Loud Snow"); shoot("03_browse") }

    @Test fun nothingFound() { show(Samples.library(), Screen.Browse, query = Query("zeppelin", setOf(ObjectClass.Keter))); waitFor("No files match"); shoot("04_no_results") }

    @Test fun file() { show(Samples.library(), Screen.File("scp-90001")); waitFor("Description"); shoot("05_file") }

    @Test fun fileText() {
        show(Samples.library(), Screen.File("scp-90001")); waitFor("Description")
        val list = compose.onAllNodes(hasScrollAction()).onFirst()
        list.performScrollToNode(hasText("Survey log"))
        compose.onNodeWithText("Survey log").performClick()
        list.performScrollToNode(hasText("Credits and licence"))
        shoot("06_file_text")
    }

    @Test fun filePlateOnPaper() {
        show(Samples.library().also { it.choose(Look.Paper) }, Screen.File("scp-90008")); waitFor("Description"); shoot("07_file_plate_paper")
    }

    @Test fun fileOffline() { show(Samples.library(offline = true), Screen.File("scp-90003")); waitFor("offline"); shoot("08_file_offline") }

    @Test fun settings() { show(Samples.library(), Screen.Settings); waitFor("Catalogue"); shoot("09_settings") }

    @Test fun firstLaunchWithoutNetwork() { show(Samples.library(filled = false)); waitFor("Try again"); shoot("10_first_launch_failed") }

    @Test fun fileFacts() {
        show(Samples.library(), Screen.File("scp-90001")); waitFor("Description")
        val list = compose.onAllNodes(hasScrollAction()).onFirst()
        list.performScrollToNode(hasText("Full file"))
        shoot("11_quick_facts")
    }

    @Test fun fileConnections() {
        show(Samples.library(), Screen.File("scp-90001")); waitFor("Description")
        val list = compose.onAllNodes(hasScrollAction()).onFirst()
        list.performScrollToNode(hasText("Open map"))
        list.performScrollToNode(hasText("Filed under"))
        shoot("12_connections")
    }

    @Test fun connectionMap() { show(Samples.library(), Screen.Links("scp-90001")); waitFor("Mention each other"); shoot("13_connection_map") }

    @Test fun crowdedMap() { show(Samples.library(files = Samples.crowded), Screen.Links("scp-90001")); waitFor("top rated first"); shoot("14_crowded_map") }
}
