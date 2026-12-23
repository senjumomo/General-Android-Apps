package com.blackfile

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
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
import com.blackfile.ui.Deck
import com.blackfile.ui.Part
import com.blackfile.ui.Screen
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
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

    @Test fun home() { show(Samples.library()); waitFor("wheat field"); shoot("01_home") }

    @Test fun homeClasses() {
        show(Samples.library()); waitFor("wheat field")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Series"))
        shoot("02_home_classes")
    }

    @Test fun homeOnPaper() {
        show(Samples.library().also { it.choose(Look.Paper) }); waitFor("wheat field"); shoot("20_home_paper")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Series"))
        shoot("21_home_paper_classes")
    }

    @Test fun endOfToday() {
        show(Samples.library()); waitFor("wheat field")
        repeat(7) {
            compose.onAllNodes(hasScrollAction())[1].performTouchInput { swipeLeft() }
            compose.waitForIdle()
        }
        waitFor("A new set arrives"); shoot("22_end_of_today")
    }

    @Test fun homeAfterReading() {
        val library = Samples.library()
        Samples.entries.take(3).forEach(library::opened)
        show(library); waitFor("Clearance level 1")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Clearance level 1", substring = true))
        shoot("23_home_after_reading")
    }

    @Test fun nothingSaved() { show(Samples.library(), Screen.Saved); waitFor("Nothing saved yet"); shoot("24_saved_empty") }

    @Test fun browse() { show(Samples.library(), Screen.Browse, query = Query(sort = Sort.Rating)); waitFor("Loud Snow"); shoot("03_browse") }

    @Test fun nothingFound() { show(Samples.library(), Screen.Browse, query = Query("zeppelin", setOf(ObjectClass.Keter))); waitFor("No files match"); shoot("04_no_results") }

    @Test fun card() { show(Samples.library(), Screen.File("scp-90001")); waitFor("two hundred"); shoot("05_card") }

    @Test fun cardWithoutAPicture() { show(Samples.library(), Screen.File("scp-90008")); waitFor("sound of a crowd"); shoot("06_card_symbol") }

    @Test fun cardOnPaper() { show(Samples.library().also { it.choose(Look.Paper) }, Screen.File("scp-90002")); waitFor("Seventeen umbrellas"); shoot("07_card_paper") }

    /** Not one of the written ones: the words come from the article, and the lines from its tags. */
    @Test fun cardFromTheArticle() { show(Samples.library(), Screen.File("scp-90004")); waitFor("Opening words"); shoot("08_card_automatic") }

    @Test fun contained() { show(Samples.library(), Screen.Detail("scp-90001", Part.Contained)); waitFor("never met"); shoot("11_contained") }

    @Test fun incidents() {
        show(Samples.library(), Screen.Detail("scp-90001", Part.Incidents)); waitFor("Survey log")
        compose.onNodeWithText("Survey log").performClick()
        waitFor("wet boots"); shoot("12_incidents")
    }

    @Test fun article() { show(Samples.library(), Screen.Detail("scp-90001", Part.Article)); waitFor("min read"); shoot("15_article") }

    @Test fun articleText() {
        show(Samples.library(), Screen.Detail("scp-90001", Part.Article)); waitFor("min read")
        val list = compose.onAllNodes(hasScrollAction()).onFirst()
        list.performScrollToNode(hasText("Survey log"))
        compose.onNodeWithText("Survey log").performClick()
        list.performScrollToNode(hasText("Credits and licence"))
        shoot("16_article_text")
    }

    @Test fun cardOffline() { show(Samples.library(offline = true), Screen.File("scp-90004")); waitFor("offline"); shoot("17_card_offline") }

    @Test fun adultCardIsClosed() {
        val library = Samples.library()
        show(library, Screen.File("scp-90009")); waitFor("Marked as adult")
        compose.onAllNodesWithText("Read the full article").filter(isDisplayedOnScreen()).assertCountEquals(0)
        compose.onNodeWithText("Open it").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Read the full article").filter(isDisplayedOnScreen()).assertCountEquals(1)
    }

    /** Swipe on, open a part, come back: still on the card that was swiped to. */
    @Test fun swipingAndComingBackKeepsTheCard() {
        val library = Samples.library()
        show(library, Screen.File("scp-90001", Deck.Number)); waitFor("two hundred")
        compose.onRoot().performTouchInput { swipeLeft() }
        waitFor("Seventeen umbrellas"); compose.waitForIdle()
        compose.onAllNodesWithText("Containment").filterToOne(isDisplayedOnScreen()).performClick()
        waitFor("SCP-90002, Seventeen")
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Seventeen umbrellas"); compose.waitForIdle()
        assertEquals("scp-90002", library.recent.first())
        compose.onAllNodesWithText("never borrowed them", substring = true).filterToOne(isDisplayedOnScreen()).assertExists()
    }

    private fun isDisplayedOnScreen() = SemanticsMatcher("on screen") { n ->
        val r = n.boundsInRoot
        val screen = 411 * 3f
        r.width > 0 && r.left >= 0 && r.right <= screen + 1
    }

    @Test @Config(qualifiers = "w360dp-h640dp-xxhdpi") fun smallPhone() { show(Samples.library(), Screen.File("scp-90001")); waitFor("two hundred"); shoot("18_small_phone") }

    @Test @Config(qualifiers = "w360dp-h640dp-xxhdpi") fun smallPhoneHome() { show(Samples.library()); waitFor("wheat field"); shoot("19_small_phone_home") }

    @Test fun settings() { show(Samples.library(), Screen.Settings); waitFor("Catalogue"); shoot("09_settings") }

    @Test fun firstLaunchWithoutNetwork() { show(Samples.library(filled = false)); waitFor("Try again"); shoot("10_first_launch_failed") }

    @Test fun connectionMap() { show(Samples.library(), Screen.Links("scp-90001")); waitFor("Mention each other"); shoot("13_connection_map") }

    @Test fun crowdedMap() { show(Samples.library(files = Samples.crowded), Screen.Links("scp-90001")); waitFor("top rated first"); shoot("14_crowded_map") }
}
