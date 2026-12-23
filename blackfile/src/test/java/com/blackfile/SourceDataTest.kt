package com.blackfile

import com.blackfile.data.ApiFormat
import com.blackfile.data.ArticleParser
import com.blackfile.data.Catalog
import com.blackfile.data.NetSource
import com.blackfile.data.flatten
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

/** Runs the readers over real API files. Skipped unless BLACKFILE_DATA names a folder holding them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SourceDataTest {
    @Test fun realFilesParse() {
        val dir = System.getProperty("blackfile.data")?.let(::File)
        assumeTrue("set BLACKFILE_DATA to run", dir != null && dir.isDirectory)
        val names = File(dir, "hubs.json").inputStream().use(ApiFormat::readNames)
        val t0 = System.nanoTime()
        val all = File(dir, "index.json").inputStream().use { ApiFormat.readIndex(it, names) }
        println("DATA ${all.size} files in ${(System.nanoTime() - t0) / 1_000_000} ms, ${all.count { it.name.isNotEmpty() }} named, ${all.count { it.cover != null }} with a cover")
        assertTrue(all.size > 9000)
        assertTrue(all.count { it.name.isNotEmpty() } > all.size * 0.95)
        val c = Catalog(all)
        println("DATA classes ${c.classCounts}")
        println("DATA packs ${c.packs}")
        println("DATA unnamed ${all.filter { it.name.isEmpty() }.groupingBy { it.series }.eachCount()}")
        dir!!.listFiles { f -> f.name.startsWith("content_") }!!.forEach { f ->
            var n = 0; var thin = 0; var pictures = 0; var worst = 0
            f.inputStream().use { s ->
                ApiFormat.readPack(s) { link, html ->
                    val a = ArticleParser.parse(html)
                    val rows = flatten(a.blocks, emptySet(), emptyMap())
                    assertTrue("$link has repeated keys", rows.map { it.key }.toSet().size == rows.size)
                    n++; if (a.blocks.size < 3) { thin++; println("DATA thin $link ${a.blocks.size} blocks from ${html.length} chars") }
                    pictures += a.images.size; worst = maxOf(worst, rows.size)
                }
            }
            println("DATA ${f.name}: $n articles, $thin thin, $pictures pictures, longest $worst rows")
            assertTrue(thin < n * 0.05)
        }
    }

    /** The app's own network path, end to end: catalogue, one page, one adult-tagged page. Needs BLACKFILE_LIVE. */
    @Test fun liveSourcesAnswer() {
        assumeTrue("set BLACKFILE_LIVE to run", System.getenv("BLACKFILE_LIVE") != null)
        val net = NetSource(OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build())
        val names = net.data("hubs/index.json") { ApiFormat.readNames(it) }
        val all = net.data("items/index.json") { ApiFormat.readIndex(it, names) }
        println("DATA live catalogue ${all.size}, ${names.size} names")
        assertTrue(all.size > 9000)
        for (link in listOf("scp-173", "scp-9502", all.first { it.mature }.link)) {
            val a = ArticleParser.parse(net.page(link))
            println("DATA live $link: ${flatten(a.blocks, emptySet(), emptyMap()).size} rows, ${a.images.size} pictures, ${a.credits.size} credit blocks, ${a.footnotes.size} footnotes")
            assertTrue(a.blocks.isNotEmpty() && a.credits.isNotEmpty())
        }
    }
}
