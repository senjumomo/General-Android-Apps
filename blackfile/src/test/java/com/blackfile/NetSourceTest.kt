package com.blackfile

import androidx.test.core.app.ApplicationProvider
import com.blackfile.data.Block
import com.blackfile.data.Library
import com.blackfile.data.NetSource
import com.blackfile.data.Source
import com.blackfile.data.Store
import com.blackfile.data.plain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NetSourceTest {
    private var asked = 0

    private fun source(vararg codes: Int) = NetSource(
        OkHttpClient.Builder().addInterceptor { chain ->
            val code = codes[asked++]
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("").body("page $code".toResponseBody()).build()
        }.build(),
        "https://sample.test/", pause = 0,
    )

    @Test fun aBusyWikiIsAskedOnceMore() {
        assertEquals("page 200", source(503, 200).page("scp-1"))
        assertEquals(2, asked)
    }

    @Test fun butNotForEver() {
        assertThrows(IOException::class.java) { source(503, 503, 200).page("scp-1") }
        assertEquals(2, asked)
    }

    @Test fun aMissingPageIsNotAskedForAgain() {
        assertThrows(IOException::class.java) { source(404, 200).page("scp-1") }
        assertEquals(1, asked)
    }

    /** When the wiki cannot serve a page, the data API's copy of it is used and kept. */
    @Test fun articlesFallBackToTheDataApi() {
        val packs = object : Source {
            override fun <T> data(path: String, read: (InputStream) -> T): T {
                assertEquals("items/content_series-91.json", path)
                val item = { link: String, text: String -> "\"$link\":{\"link\":\"$link\",\"raw_content\":\"<div id='page-content'><p>$text</p></div>\"}" }
                return read("{${item("scp-90001", "First")},${item("scp-90002", "Second")},not read this far".byteInputStream())
            }
            override fun page(link: String): String = throw IOException("The wiki is busy right now.")
        }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val library = Library(Store(Files.createTempDirectory("pack").toFile()), packs, context.getSharedPreferences("p", 0), CoroutineScope(Dispatchers.Unconfined))
        val a = runBlocking { library.article(Samples.entries.first { it.link == "scp-90002" }) }
        assertEquals("Second", (a.blocks.single() as Block.Para).runs.plain())
    }
}
