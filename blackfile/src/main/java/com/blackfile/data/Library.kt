package com.blackfile.data

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

sealed interface Sync {
    data object Idle : Sync
    data class Running(val step: String, val count: Int) : Sync
    data class Failed(val message: String) : Sync
}

sealed interface Pack {
    data class Loading(val done: Int) : Pack
    data object Ready : Pack
    data class Failed(val message: String) : Pack
}

enum class Look { Dark, Paper }

/** Everything the screens read and change. Lives as long as the app does. */
class Library(
    private val store: Store,
    private val source: Source,
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope,
    private val readBriefs: () -> String = { "" },
    /** Decides the order of the home deck. */
    val today: () -> Long = { java.time.LocalDate.now().toEpochDay() },
) {
    var loading by mutableStateOf(true); private set
    var catalog by mutableStateOf<Catalog?>(null); private set
    var sync by mutableStateOf<Sync>(Sync.Idle); private set
    var updatedAt by mutableStateOf(prefs.getLong("updated", 0)); private set
    val packs = mutableStateMapOf<String, Pack>().apply { prefs.getStringSet("packs", null)?.forEach { put(it, Pack.Ready) } }

    /** Hand-written briefs, by page name. */
    var briefs by mutableStateOf<Map<String, Brief>>(emptyMap()); private set

    /** Adult files the reader chose to open this session. */
    val unlocked = mutableStateListOf<String>()

    private val parsed = object : LinkedHashMap<String, Article>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Article>) = size > 12
    }

    /** Links found in articles opened this session, by page name. */
    val bodyLinks = mutableStateMapOf<String, List<String>>()

    var saved by mutableStateOf(readList("saved")); private set
    var recent by mutableStateOf(readList("recent")); private set
    /** Every file ever opened. Starts from the recent list, for readers who were here before it was kept. */
    var read by mutableStateOf((readList("read") + recent).toSet()); private set
    var look by mutableStateOf(if (prefs.getString("look", "") == "Paper") Look.Paper else Look.Dark); private set
    var textScale by mutableFloatStateOf(prefs.getFloat("text", 1f)); private set
    var showMature by mutableStateOf(prefs.getBoolean("mature", false)); private set

    fun start() {
        scope.launch {
            val (entries, written) = withContext(Dispatchers.IO) { store.loadCatalog() to Briefs.parse(readBriefs()) }
            briefs = written
            if (entries != null) catalog = Catalog(entries)
            loading = false
            val outdated = entries != null && entries.none { it.refs.isNotEmpty() }
            if (entries == null || outdated || System.currentTimeMillis() - updatedAt > WEEK) refresh()
        }
    }

    fun refresh() {
        if (sync is Sync.Running) return
        sync = Sync.Running("Fetching names", 0)
        scope.launch {
            sync = try {
                val entries = withContext(Dispatchers.IO) {
                    val names = source.data("hubs/index.json") { ApiFormat.readNames(it) }
                    val list = source.data("items/index.json") { input ->
                        ApiFormat.readIndex(input, names) { n -> scope.launch { if (sync is Sync.Running) sync = Sync.Running("Filing", n) } }
                    }
                    if (list.isEmpty()) throw java.io.IOException("The catalogue came back empty")
                    store.saveCatalog(list)
                    list
                }
                catalog = Catalog(entries)
                updatedAt = System.currentTimeMillis()
                prefs.edit().putLong("updated", updatedAt).apply()
                Sync.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Sync.Failed(explain(e))
            }
        }
    }

    /** From memory or disk if it is there, otherwise from the wiki. */
    suspend fun article(e: Entry, fresh: Boolean = false): Article {
        if (!fresh) kept(e)?.let { return it }
        val article = withContext(Dispatchers.IO) {
            val html = try {
                fetch(e).also { store.saveArticle(e.link, it) }
            } catch (x: java.io.IOException) {
                store.article(e.link) ?: fromPack(e)?.also { store.saveArticle(e.link, it) } ?: throw x
            }
            ArticleParser.parse(html)
        }
        return keep(e, article)
    }

    /** The article if it has been read or downloaded before. Never touches the network. */
    suspend fun kept(e: Entry): Article? {
        parsed[e.link]?.let { return it }
        return withContext(Dispatchers.IO) { store.article(e.link)?.let(ArticleParser::parse) }?.let { keep(e, it) }
    }

    private fun keep(e: Entry, a: Article): Article {
        parsed[e.link] = a
        bodyLinks[e.link] = Connections.linksIn(a)
        return a
    }

    fun kind(e: Entry): Kind = briefs[e.link]?.kind ?: Kind.of(e.tags)
    fun brief(e: Entry, facts: Facts?): Brief = briefs[e.link] ?: Briefs.auto(e, facts)

    /** Adult files stay closed until they are allowed in settings or one by one. */
    fun isLocked(e: Entry) = e.mature && !showMature && e.link !in unlocked

    private fun fetch(e: Entry): String {
        val content = Jsoup.parse(source.page(e.link), ArticleParser.BASE).selectFirst("#page-content")
            ?: throw java.io.IOException("The wiki's page had no article in it")
        return content.outerHtml()
    }

    /**
     * The data API's copy, for when the wiki cannot serve a page. It comes inside a file with several hundred
     * others, so reading stops as soon as the right one goes by.
     */
    private fun fromPack(e: Entry): String? {
        class Found(val html: String) : RuntimeException()
        if (e.pack.isEmpty()) return null
        return try {
            source.data("items/${e.pack}") { input -> ApiFormat.readPack(input) { link, html -> if (link == e.link) throw Found(html) } }
            null
        } catch (f: Found) {
            f.html
        } catch (x: java.io.IOException) {
            null
        }
    }

    fun downloadPack(file: String) {
        if (packs[file] is Pack.Loading) return
        packs[file] = Pack.Loading(0)
        scope.launch {
            packs[file] = try {
                withContext(Dispatchers.IO) {
                    source.data("items/$file") { input ->
                        var n = 0
                        ApiFormat.readPack(input) { link, html ->
                            store.saveArticle(link, html)
                            if (++n % 20 == 0) { val at = n; scope.launch { if (packs[file] is Pack.Loading) packs[file] = Pack.Loading(at) } }
                        }
                    }
                }
                prefs.edit().putStringSet("packs", prefs.getStringSet("packs", emptySet()).orEmpty() + file).apply()
                Pack.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Pack.Failed(explain(e))
            }
        }
    }

    suspend fun offlineBytes() = withContext(Dispatchers.IO) { store.articleBytes() }

    suspend fun clearOffline() {
        parsed.clear()
        withContext(Dispatchers.IO) { store.clearArticles() }
        packs.keys.filter { packs[it] !is Pack.Loading }.forEach { packs.remove(it) }
        prefs.edit().remove("packs").apply()
    }

    fun connections(c: Catalog, e: Entry) = c.connections.of(e, bodyLinks[e.link].orEmpty(), showMature)

    fun isSaved(e: Entry) = e.link in saved
    fun toggleSaved(e: Entry) { saved = if (isSaved(e)) saved - e.link else listOf(e.link) + saved; writeList("saved", saved) }
    fun opened(e: Entry) {
        recent = (listOf(e.link) + (recent - e.link)).take(20); writeList("recent", recent)
        if (e.link !in read) { read = read + e.link; writeList("read", read.toList()) }
    }
    fun choose(l: Look) { look = l; prefs.edit().putString("look", l.name).apply() }
    fun chooseTextScale(s: Float) { textScale = s; prefs.edit().putFloat("text", s).apply() }
    fun chooseMature(on: Boolean) { showMature = on; prefs.edit().putBoolean("mature", on).apply() }

    private fun readList(key: String) = prefs.getString(key, "").orEmpty().split('\n').filter { it.isNotEmpty() }
    private fun writeList(key: String, v: List<String>) = prefs.edit().putString(key, v.joinToString("\n")).apply()

    companion object {
        private const val WEEK = 7L * 24 * 3600 * 1000

        fun explain(e: Exception): String = when (e) {
            is java.net.UnknownHostException, is java.net.ConnectException -> "You seem to be offline."
            is java.net.SocketTimeoutException -> "The server took too long to answer."
            else -> e.message ?: "Something went wrong."
        }
    }
}
