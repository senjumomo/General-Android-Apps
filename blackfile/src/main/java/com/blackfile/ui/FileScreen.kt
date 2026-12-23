package com.blackfile.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blackfile.data.Article
import com.blackfile.data.Block
import com.blackfile.data.Catalog
import com.blackfile.data.Connections
import com.blackfile.data.Entry
import com.blackfile.data.Facts
import com.blackfile.data.Library
import com.blackfile.data.flatten
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private sealed interface Load {
    data object Busy : Load
    data class Done(val article: Article) : Load
    data class Failed(val message: String) : Load
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FileScreen(library: Library, catalog: Catalog, link: String, back: () -> Unit, open: (String) -> Unit, map: () -> Unit, browseTag: (String) -> Unit) {
    val p = palette
    val context = LocalContext.current
    val entry = catalog.byLink(link)
    if (entry == null) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            GlyphButton(Icons.Back, "Back", p.ink, Modifier.padding(4.dp), back)
            Message("Not in the catalogue", "This file may have been removed from the wiki.")
        }
        return
    }

    var allowed by rememberSaveable { mutableStateOf(!entry.mature || library.showMature) }
    var attempt by remember { mutableIntStateOf(0) }
    var load by remember { mutableStateOf<Load>(Load.Busy) }
    var opened by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var tabs by rememberSaveable { mutableStateOf(emptyMap<String, Int>()) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var textSheet by remember { mutableStateOf(false) }

    LaunchedEffect(entry.link, attempt, allowed) {
        if (!allowed) return@LaunchedEffect
        load = Load.Busy
        load = try {
            Load.Done(library.article(entry, fresh = attempt > 0)).also { library.opened(entry); library.bodyLinks[entry.link] = Connections.linksIn(it.article) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Load.Failed(Library.explain(e))
        }
    }

    fun web(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    fun follow(url: String) {
        val u = Uri.parse(url)
        val onWiki = u.host.orEmpty().let { it.endsWith("wikidot.com") || it.endsWith("scpwiki.com") || it.endsWith("scp-wiki.net") }
        val target = if (onWiki) catalog.byLink(u.path.orEmpty().trim('/')) else null
        if (target != null && target != entry) open(target.link) else if (target == null) web(url)
    }

    val article = (load as? Load.Done)?.article
    val rows = remember(article, opened, tabs) { article?.let { flatten(it.blocks, opened.toSet(), tabs) }.orEmpty() }
    val facts = remember(article) { article?.let(Facts::of) }
    val creditRows = remember(article, opened) {
        val credits = article?.credits.orEmpty()
        if (credits.isEmpty()) emptyList()
        else flatten(listOf(Block.Collapsible("Credits and licence", credits)), opened.map { it.removePrefix("c") }.filterIndexed { i, _ -> opened[i].startsWith("c") }.toSet(), emptyMap())
    }
    val pictures = remember(article, entry) {
        article?.images?.takeIf { it.isNotEmpty() } ?: entry.images.map { Block.Image(it, "") }
    }
    val list = rememberLazyListState()
    val pastHero by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 700 } }
    fun toggle(key: String) { opened = if (key in opened) opened - key else opened + key }

    val reader = Reader(
        scale = library.textScale,
        onLink = ::follow,
        onNote = { note = it },
        onImage = { viewing = it },
        onToggle = ::toggle,
        onTab = { key, i -> tabs = tabs + (key to i) },
    )

    Box(Modifier.fillMaxSize().background(p.ground)) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 40.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item(key = "hero") { Hero(entry) { entry.cover?.let { viewing = it } } }
            item(key = "facts") { Facts(entry) }
            if (pictures.size > 1 && article != null) item(key = "strip") { PictureStrip(pictures) { viewing = it } }
            if (!allowed) item(key = "gate") {
                Message("Marked as adult by the wiki", "This file is tagged for mature content.") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionButton("Open it") { allowed = true }
                        ActionButton("Go back", quiet = true, onClick = back)
                    }
                }
            } else when (val l = load) {
                Load.Busy -> item(key = "busy") {
                    Box(Modifier.fillMaxWidth().padding(56.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = p.dim, strokeWidth = 2.dp) }
                }
                is Load.Failed -> item(key = "failed") {
                    Message("This file did not load", l.message) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ActionButton("Try again") { attempt++ }
                            ActionButton("Open on the wiki", quiet = true) { web(entry.url) }
                        }
                    }
                }
                is Load.Done -> {
                    if (facts != null && !facts.isEmpty) {
                        item(key = "brief") { FactsCard(entry, facts, opened.toSet(), reader, ::toggle) }
                        item(key = "full") { Text("Full file", Modifier.padding(start = 20.dp, top = 12.dp, bottom = 6.dp), color = p.ink, style = Type.section) }
                    }
                    items(rows, key = { it.key }, contentType = { it.block::class }) { SelectionContainer { BlockRow(it, reader) } }
                    if (creditRows.isNotEmpty()) {
                        item(key = "gap") { Box(Modifier.height(28.dp)) }
                        items(creditRows, key = { "c" + it.key }, contentType = { it.block::class }) { r ->
                            BlockRow(r, reader.copy(onToggle = { toggle("c$it") }))
                        }
                    }
                }
            }
            if (allowed) item(key = "links") { ConnectionsRow(library, catalog, entry, open, map) }
            if (entry.topics.isNotEmpty()) item(key = "topics") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 28.dp)) {
                    Text("Filed under", Modifier.padding(bottom = 12.dp), color = p.ink, style = Type.section)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        entry.topics.forEach { t -> Chip(tagLabel(t), false) { browseTag(t) } }
                    }
                }
            }
            item(key = "source") { Source(entry, { attempt++ }) { web(it) } }
        }

        val barColor by animateColorAsState(if (pastHero) p.ground else Color.Transparent, label = "bar")
        val tint = if (pastHero) p.ink else OnPhoto
        Row(Modifier.fillMaxWidth().background(barColor).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Icons.Back, "Back", tint, onClick = back)
            Text(if (pastHero) entry.id else "", Modifier.weight(1f).padding(start = 4.dp), color = tint, style = Type.section, maxLines = 1, overflow = TextOverflow.Ellipsis)
            GlyphButton(Icons.Text, "Text size", tint) { textSheet = true }
            GlyphButton(Icons.Share, "Share", tint) {
                val text = listOf(entry.id, entry.name).filter { it.isNotEmpty() }.joinToString(": ") + "\n" + entry.url
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            val saved = library.isSaved(entry)
            GlyphButton(if (saved) Icons.Saved else Icons.Save, if (saved) "Remove from saved" else "Save", tint) { library.toggleSaved(entry) }
        }
    }

    viewing?.let { url -> PictureViewer(pictures, url) { viewing = null } }
    note?.let { n ->
        ModalBottomSheet({ note = null }, containerColor = p.raised) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp).navigationBarsPadding()) {
                Text("Footnote $n", Modifier.padding(bottom = 10.dp), color = p.ink, style = Type.section)
                RichText(article?.footnotes?.get(n).orEmpty(), reader)
            }
        }
    }
    if (textSheet) ModalBottomSheet({ textSheet = false }, containerColor = p.raised) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp).navigationBarsPadding()) {
            Text("Reading", color = p.ink, style = Type.section)
            LookPicker(library)
            TextScalePicker(library)
        }
    }
}

@Composable
private fun Hero(e: Entry, onPicture: () -> Unit) {
    val ground = palette.ground
    val hasPicture = e.cover != null
    Box(
        Modifier.fillMaxWidth().height(if (hasPicture) 460.dp else 330.dp)
            .let { if (hasPicture) it.clickable(onClickLabel = "View picture", role = Role.Image, onClick = onPicture) else it },
    ) {
        Cover(e, Modifier.fillMaxSize())
        Box(Modifier.fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(Color(0xB3080A09), Color.Transparent))))
        Box(Modifier.fillMaxSize().background(photoScrim))
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            ClassMark(e.objectClass, color = LocalDark.of(e.objectClass))
            Text(e.id, Modifier.padding(top = 6.dp), color = OnPhoto, style = Type.number, maxLines = 1)
            if (e.name.isNotEmpty()) Text(e.name, Modifier.padding(top = 2.dp), color = OnPhoto, style = Type.title)
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(ground).background(palette.of(e.objectClass)))
    }
}

@Composable
private fun Facts(e: Entry) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), Arrangement.spacedBy(18.dp)) {
        Fact("Rating", signed(e.rating), Modifier.weight(0.8f))
        Fact("Written", remember(e.created) { runCatching { LocalDate.parse(e.created).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }.getOrDefault("Unknown") }, Modifier.weight(1.1f))
        Fact("Posted by", e.author.ifEmpty { "Unknown" }, Modifier.weight(1.2f))
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) = Column(modifier) {
    Text(label, color = palette.dim, style = Type.small)
    Text(value, color = palette.ink, style = Type.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Source(e: Entry, reload: () -> Unit, web: (String) -> Unit) {
    val p = palette
    Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(CardShape).background(p.raised).padding(18.dp), Arrangement.spacedBy(12.dp)) {
        Text(
            "From the SCP Wiki, posted by ${e.author.ifEmpty { "an unknown author" }}. Text is shared under CC BY-SA 3.0; pictures may carry their own licences.",
            color = p.dim, style = Type.small,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton("Original page", quiet = true) { web(e.url) }
            ActionButton("Licence", quiet = true) { web(LICENCE) }
            ActionButton("Reload", quiet = true, onClick = reload)
        }
    }
}

const val LICENCE = "https://creativecommons.org/licenses/by-sa/3.0/"
