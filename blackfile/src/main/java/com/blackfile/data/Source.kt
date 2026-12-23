package com.blackfile.data

import android.util.JsonReader
import android.util.JsonToken
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException
import java.io.InputStream

/** Reads the SCP Data API's files. They are tens of megabytes, so everything is streamed. */
object ApiFormat {
    fun readIndex(input: InputStream, names: Map<String, String>, onCount: (Int) -> Unit = {}): List<Entry> {
        val out = ArrayList<Entry>(11_000)
        JsonReader(input.bufferedReader()).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                val key = r.nextName()
                readEntry(r, key, names)?.let { out += it }
                if (out.size % 100 == 0) onCount(out.size)
            }
            r.endObject()
        }
        return out
    }

    private fun readEntry(r: JsonReader, key: String, names: Map<String, String>): Entry? {
        var link = ""; var number = 0; var series = ""; var rating = 0; var author = ""; var created = ""; var pack = ""; var url = ""
        var tags = emptyList<String>(); var images = emptyList<String>(); var refs = emptyList<String>()
        r.beginObject()
        while (r.hasNext()) when (r.nextName()) {
            "link" -> link = r.string()
            "scp_number" -> number = r.string().toDoubleOrNull()?.toInt() ?: 0
            "series" -> series = r.string()
            "rating" -> rating = r.string().toDoubleOrNull()?.toInt() ?: 0
            "creator" -> author = r.string()
            "created_at" -> created = r.string().take(10)
            "content_file" -> pack = r.string()
            "url" -> url = r.string()
            "tags" -> tags = r.strings()
            "images" -> images = r.strings()
            "references" -> refs = r.strings()
            else -> r.skipValue()
        }
        r.endObject()
        if (link.isEmpty()) return null
        return Entry(key, link, number, series, names[link].orEmpty(), rating, tags, ImageUrls.clean(images), author, created, pack,
            url.ifEmpty { ArticleParser.BASE + link }, Connections.meaningful(link, number, refs))
    }

    /** The files themselves are titled only by number; their names live in the wiki's series lists. */
    fun readNames(input: InputStream): Map<String, String> {
        val names = HashMap<String, String>(11_000)
        JsonReader(input.bufferedReader()).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                val hub = r.nextName()
                if (!isNameList(hub)) { r.skipValue(); continue }
                r.beginObject()
                while (r.hasNext()) if (r.nextName() == "raw_content") namesFrom(r.string(), names) else r.skipValue()
                r.endObject()
            }
            r.endObject()
        }
        return names
    }

    private fun isNameList(hub: String) =
        Regex("""scp-series(-\d+)?""").matches(hub) || hub in setOf("joke-scps", "scp-ex", "archived-scps", "decommissioned-scps", "scp-international")

    fun namesFrom(html: String, into: MutableMap<String, String>) {
        for (li in Jsoup.parse(html).select("li")) {
            val a = li.selectFirst("a[href^=/scp-]") ?: continue
            val whole = li.text()
            val label = a.text()
            val name = whole.substringAfter(label, "").trim().trimStart('-', '–', '—', ':', ' ').trim()
            if (name.isNotEmpty()) into.putIfAbsent(a.attr("href").removePrefix("/").lowercase(), name)
        }
    }

    /** Walks a content pack, handing over each article's HTML. */
    fun readPack(input: InputStream, onArticle: (link: String, html: String) -> Unit) {
        JsonReader(input.bufferedReader()).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                r.nextName()
                var link = ""; var html = ""
                r.beginObject()
                while (r.hasNext()) when (r.nextName()) {
                    "link" -> link = r.string()
                    "raw_content" -> html = r.string()
                    else -> r.skipValue()
                }
                r.endObject()
                if (link.isNotEmpty() && html.isNotEmpty()) onArticle(link, html)
            }
            r.endObject()
        }
    }

    private fun JsonReader.string(): String = when (peek()) {
        JsonToken.STRING, JsonToken.NUMBER -> nextString()
        else -> { skipValue(); "" }
    }

    private fun JsonReader.strings(): List<String> {
        if (peek() != JsonToken.BEGIN_ARRAY) { skipValue(); return emptyList() }
        val out = ArrayList<String>()
        beginArray()
        while (hasNext()) string().let { if (it.isNotEmpty()) out += it }
        endArray()
        return out
    }
}

/** Where the data comes from. Tests swap this for local files. */
interface Source {
    fun <T> data(path: String, read: (InputStream) -> T): T
    fun page(link: String): String
}

class NetSource(private val http: OkHttpClient, private val base: String = ArticleParser.BASE, private val pause: Long = 1500) : Source {
    // The API's site first, then the public repository that site is published from.
    private val roots = listOf(
        "https://scp-data.tedivm.com/data/scp/",
        "https://raw.githubusercontent.com/scp-data/scp-api/main/docs/data/scp/",
    )

    override fun <T> data(path: String, read: (InputStream) -> T): T {
        var failure: IOException? = null
        for (root in roots) {
            try {
                http.newCall(Request.Builder().url(root + path).build()).execute().use { res ->
                    if (res.isSuccessful) return read(res.body!!.byteStream())
                    failure = IOException("The data server answered ${res.code}")
                }
            } catch (e: IOException) {
                failure = e
            }
        }
        throw failure!!
    }

    override fun page(link: String): String {
        repeat(2) { attempt ->
            http.newCall(Request.Builder().url(base + link).build()).execute().use { res ->
                if (res.isSuccessful) return res.body!!.string()
                // The wiki is now and then too busy for a moment; one more try usually does it.
                if (res.code < 500 || attempt == 1) {
                    throw IOException(if (res.code >= 500) "The wiki is busy right now." else "The wiki answered ${res.code}.")
                }
            }
            Thread.sleep(pause)
        }
        throw IOException("The wiki is busy right now.")
    }
}
