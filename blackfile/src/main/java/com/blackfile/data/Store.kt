package com.blackfile.data

import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** The catalogue and downloaded articles, on disk. */
class Store(private val dir: File) {
    private val catalogFile = File(dir, "catalog.tsv.gz")
    private val articles = File(dir, "articles").apply { mkdirs() }

    fun saveCatalog(entries: List<Entry>) = write(catalogFile) { w ->
        w.append(FORMAT).append('\n')
        for (e in entries) {
            listOf(e.id, e.link, e.number.toString(), e.series, e.name, e.rating.toString(), e.tags.joinToString(SEP), e.images.joinToString(SEP), e.author, e.created, e.pack, e.url, e.refs.joinToString(SEP))
                .joinTo(w, "\t") { it.replace('\t', ' ').replace('\n', ' ') }
            w.append('\n')
        }
    }

    fun loadCatalog(): List<Entry>? {
        if (!catalogFile.exists()) return null
        return runCatching {
            GZIPInputStream(catalogFile.inputStream()).bufferedReader().useLines { lines ->
                val it = lines.iterator()
                if (!it.hasNext() || it.next() !in READABLE) return null
                val out = ArrayList<Entry>(11_000)
                for (line in it) {
                    val f = line.split('\t')
                    out += Entry(f[0], f[1], f[2].toInt(), f[3], f[4], f[5].toInt(), list(f[6]), list(f[7]), f[8], f[9], f[10], f[11], list(f.getOrElse(12) { "" }))
                }
                out
            }
        }.getOrNull()
    }

    private fun list(s: String) = if (s.isEmpty()) emptyList() else s.split(SEP)

    private fun file(link: String) = File(articles, link.replace(Regex("[^a-z0-9-]"), "_") + ".html.gz")

    fun article(link: String): String? = file(link).takeIf { it.exists() }
        ?.let { f -> runCatching { GZIPInputStream(f.inputStream()).bufferedReader().use { it.readText() } }.getOrNull() }

    fun saveArticle(link: String, html: String) = write(file(link)) { it.append(html) }

    fun articleBytes(): Long = articles.listFiles()?.sumOf { it.length() } ?: 0

    fun clearArticles() { articles.listFiles()?.forEach { it.delete() } }

    /** Writes beside the target and renames, so an interrupted write never leaves half a file. */
    private fun write(target: File, body: (java.io.Writer) -> Unit) {
        val tmp = File.createTempFile("write", ".tmp", dir)
        try {
            GZIPOutputStream(tmp.outputStream().buffered()).bufferedWriter().use(body)
            if (!tmp.renameTo(target)) throw java.io.IOException("Could not save ${target.name}")
        } finally {
            tmp.delete()
        }
    }

    private companion object {
        const val FORMAT = "blackfile-catalog-2"
        /** Version 1 had no connections. It still opens, and [Library.start] then updates it. */
        val READABLE = setOf("blackfile-catalog-1", FORMAT)
        const val SEP = "\u001F"
    }
}
