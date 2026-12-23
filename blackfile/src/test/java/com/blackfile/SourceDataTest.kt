package com.blackfile

import com.blackfile.data.ApiFormat
import com.blackfile.data.ArticleParser
import com.blackfile.data.Briefs
import com.blackfile.data.Catalog
import com.blackfile.data.Facts
import com.blackfile.data.Kind
import com.blackfile.data.Library
import com.blackfile.data.NetSource
import com.blackfile.data.Store
import com.blackfile.data.flatten
import com.blackfile.data.plain
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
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
        val linked = all.count { c.connections.of(it).isNotEmpty() }
        val t1 = System.nanoTime(); val most = all.maxBy { c.connections.of(it).size }; c.connections.similar(most); val t2 = System.nanoTime()
        println("DATA connected $linked files, most ${most.id} with ${c.connections.of(most).size}, ${(t2 - t1) / 1_000_000} ms for all plus one similar search")
        assertTrue(linked > 4000)
        println("DATA packs ${c.packs}")
        val written = Briefs.parse(File("src/main/assets/briefs.txt").readText())
        assertTrue("briefs for unknown files: ${written.keys.filter { c.byLink(it) == null }}", written.keys.all { c.byLink(it) != null })
        println("DATA top 1000 without a brief: ${c.topRated(false).take(1000).filter { it.link !in written }.map { it.link }}")
        println("DATA kinds ${all.groupingBy { Kind.of(it.tags) }.eachCount()}")
        println("DATA lines on automatic briefs ${all.groupingBy { Briefs.auto(it, null).lines.size }.eachCount()}")
        println("DATA unnamed ${all.filter { it.name.isEmpty() }.groupingBy { it.series }.eachCount()}")
        dir!!.listFiles { f -> f.name.startsWith("content_") }!!.forEach { f ->
            var n = 0; var thin = 0; var pictures = 0; var worst = 0; var described = 0; var contained = 0; var long = 0; var logged = 0; var logs = 0; val missed = ArrayList<String>()
            f.inputStream().use { s ->
                ApiFormat.readPack(s) { link, html ->
                    val a = ArticleParser.parse(html)
                    val rows = flatten(a.blocks, emptySet(), emptyMap())
                    assertTrue("$link has repeated keys", rows.map { it.key }.toSet().size == rows.size)
                    val facts = Facts.of(a)
                    if (facts.description.isNotEmpty()) described++ else missed += link
                    if (facts.containment.isNotEmpty()) contained++
                    if (facts.containment.plain().length > 6000) long++
                    if (facts.incidents.isNotEmpty()) logged++
                    logs += facts.incidents.size
                    if (n % 60 == 7) c.byLink(link)?.let { e -> println("BRIEF ${e.id} ${e.name} ${Briefs.auto(e, facts)}\n   LOGS ${facts.incidents.map { it.title }.take(8)}") }
                    n++; if (a.blocks.size < 3) { thin++; println("DATA thin $link ${a.blocks.size} blocks from ${html.length} chars") }
                    pictures += a.images.size; worst = maxOf(worst, rows.size)
                }
            }
            println("DATA ${f.name}: $n articles, $thin thin, $pictures pictures, longest $worst rows")
            println("DATA ${f.name}: $described described, $contained contained, $long very long containment; no description: ${missed.take(14)}")
            println("DATA ${f.name}: $logged with incidents, $logs in all")
            assertTrue(described > n * 0.85 && contained > n * 0.85)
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
        val library = Library(
            Store(Files.createTempDirectory("live").toFile()), net,
            ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("live", 0), CoroutineScope(Dispatchers.Unconfined),
        )
        for (link in listOf("scp-173", "scp-9502", all.first { it.mature }.link)) {
            val t0 = System.nanoTime()
            // Through the library, so that a page the wiki is too busy to serve comes from the data API instead.
            val a = runBlocking { library.article(all.first { it.link == link }) }
            println("DATA live $link: ${flatten(a.blocks, emptySet(), emptyMap()).size} rows, ${a.images.size} pictures, ${a.credits.size} credit blocks, ${a.footnotes.size} footnotes, ${(System.nanoTime() - t0) / 1_000_000} ms")
            assertTrue(a.blocks.isNotEmpty() && a.credits.isNotEmpty())
        }
    }
}
