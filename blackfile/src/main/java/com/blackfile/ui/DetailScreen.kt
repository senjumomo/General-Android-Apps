package com.blackfile.ui

import androidx.compose.foundation.layout.Spacer
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blackfile.data.Block
import com.blackfile.data.Briefs
import com.blackfile.data.Catalog
import com.blackfile.data.Entry
import com.blackfile.data.Facts
import com.blackfile.data.Library
import com.blackfile.data.flatten
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The rest of a file, one part to a screen. */
enum class Part(val title: String) { Contained("How it's contained"), Incidents("Incidents and logs"), Article("Full article") }

@Composable
fun DetailScreen(
    library: Library, catalog: Catalog, link: String, part: Part, back: () -> Unit, open: (String) -> Unit, full: () -> Unit, browseTag: (String) -> Unit,
) {
    val entry = catalog.byLink(link)
    if (entry == null) MissingFile(back) else Within(entry) { Details(library, catalog, entry, part, back, open, full, browseTag) }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun Details(
    library: Library, catalog: Catalog, entry: Entry, part: Part, back: () -> Unit, open: (String) -> Unit, full: () -> Unit, browseTag: (String) -> Unit,
) {
    val p = palette
    val context = LocalContext.current

    var attempt by remember { mutableIntStateOf(0) }
    var load by remember { mutableStateOf<Load>(Load.Busy) }
    var opened by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var tabs by rememberSaveable { mutableStateOf(emptyMap<String, Int>()) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var textSheet by remember { mutableStateOf(false) }

    LaunchedEffect(entry.link, attempt) {
        load = Load.Busy
        load = Load.from(library, entry, fresh = attempt > 0)
        library.opened(entry)
    }

    fun web(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    fun follow(url: String) {
        val u = Uri.parse(url)
        val onWiki = u.host.orEmpty().let { it.endsWith("wikidot.com") || it.endsWith("scpwiki.com") || it.endsWith("scp-wiki.net") }
        val target = if (onWiki) catalog.byLink(u.path.orEmpty().trim('/')) else null
        if (target != null && target != entry) open(target.link) else if (target == null) web(url)
    }

    val done = load as? Load.Done
    val article = done?.article
    val facts = done?.facts
    // A lone log has nothing to choose between, so it starts open.
    val unfolded = opened ?: if (part == Part.Incidents && facts?.incidents?.size == 1) listOf("0") else emptyList()
    val rows = remember(done, unfolded, tabs) {
        when (part) {
            Part.Article -> article?.blocks
            Part.Incidents -> facts?.incidents
            Part.Contained -> null
        }?.let { flatten(it, unfolded.toSet(), tabs) }.orEmpty()
    }
    val creditRows = remember(article, unfolded) {
        val credits = article?.credits.orEmpty()
        if (credits.isEmpty() || part != Part.Article) emptyList()
        else flatten(listOf(Block.Collapsible("Credits and licence", credits)), unfolded.filter { it.startsWith("c") }.map { it.removePrefix("c") }.toSet(), emptyMap())
    }
    val pictures = remember(article, entry) {
        article?.images?.takeIf { it.isNotEmpty() } ?: entry.images.map { Block.Image(it, "") }
    }
    val list = rememberLazyListState()
    val pastHero by remember { derivedStateOf { part != Part.Article || list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 500 } }
    fun toggle(key: String) { opened = if (key in unfolded) unfolded - key else unfolded + key }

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
            if (part == Part.Article) {
                item(key = "hero") { CoverWithTitle(entry, library.kind(entry), Modifier.fillMaxWidth().height(400.dp), above = 64.dp, onPicture = { entry.cover?.let { viewing = it } }) { Spacer(Modifier.height(if (p.dark) 0.dp else 16.dp)) } }
                item(key = "facts") { About(entry, facts) }
                if (pictures.size > 1 && article != null) item(key = "strip") { PictureStrip(pictures) { viewing = it } }
            } else item(key = "title") {
                Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 64.dp, bottom = 14.dp)) {
                    Text(part.title, color = p.ink, style = Type.screen)
                    Text(listOf(entry.id, entry.name).filter { it.isNotEmpty() }.joinToString(", "), Modifier.padding(top = 2.dp), color = p.dim, style = Type.label)
                }
            }
            when (val l = load) {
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
                is Load.Done -> when (part) {
                    Part.Contained -> {
                        item(key = "holding") { Holding(entry, l.facts) }
                        if (l.facts.containment.isNotEmpty()) item(key = "containment") {
                            SelectionContainer { RichText(l.facts.containment, reader, Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) }
                        } else item(key = "none") {
                            Message("No containment section", "This file does not set its procedures apart. They may be told in the article itself.") { ActionButton("Full article", onClick = full) }
                        }
                    }
                    Part.Incidents -> {
                        if (rows.isEmpty()) item(key = "none") {
                            Message("No incidents set apart", "This file has no separate logs or addenda.") { ActionButton("Full article", onClick = full) }
                        }
                        items(rows, key = { it.key }, contentType = { it.block::class }) { SelectionContainer { BlockRow(it, reader) } }
                    }
                    Part.Article -> {
                        items(rows, key = { it.key }, contentType = { it.block::class }) { SelectionContainer { BlockRow(it, reader) } }
                        if (creditRows.isNotEmpty()) {
                            item(key = "gap") { Box(Modifier.height(28.dp)) }
                            items(creditRows, key = { "c" + it.key }, contentType = { it.block::class }) { r ->
                                BlockRow(r, reader.copy(onToggle = { toggle("c$it") }))
                            }
                        }
                    }
                }
            }
            if (part == Part.Article && entry.topics.isNotEmpty()) item(key = "topics") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 28.dp)) {
                    Text("Filed under", Modifier.padding(bottom = 12.dp), color = p.ink, style = Type.section)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        entry.topics.forEach { t -> Chip(tagLabel(t), false) { browseTag(t) } }
                    }
                }
            }
            if (load is Load.Done || part == Part.Article) item(key = "source") { Box(Modifier.padding(top = 24.dp)) { Source(entry, { attempt++ }) { web(it) } } }
        }

        PastPicture(pastHero)
        val barColor by animateColorAsState(if (pastHero) p.ground else Color.Transparent, label = "bar")
        val tint = if (pastHero) p.ink else OnPhoto
        val scrolled by remember { derivedStateOf { if (part == Part.Article) pastHero else list.firstVisibleItemIndex > 0 } }
        Row(Modifier.fillMaxWidth().background(barColor).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Icons.Back, "Back", tint, onClick = back)
            Text(if (scrolled) entry.id else "", Modifier.weight(1f).padding(start = 4.dp), color = tint, style = Type.section, maxLines = 1, overflow = TextOverflow.Ellipsis)
            GlyphButton(Icons.Text, "Text size", tint) { textSheet = true }
            ShareAndSave(library, entry, tint)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun About(e: Entry, facts: Facts?) {
    val written = remember(e.created) { runCatching { LocalDate.parse(e.created).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }.getOrDefault("Unknown") }
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), Arrangement.spacedBy(26.dp), Arrangement.spacedBy(12.dp)) {
        Fact("Rating", signed(e.rating))
        Fact("Written", written)
        Fact("Length", if (facts == null) "" else "${facts.minutes} min read")
        Fact("Posted by", e.author.ifEmpty { "Unknown" })
    }
}

/** The class in plain words, then whatever short values the file gives at its top. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Holding(e: Entry, facts: Facts) {
    val p = palette
    val fields = facts.fields.filterNot { (k, v) -> k.endsWith("class", true) && v.equals(e.objectClass.label, true) }
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).fillMaxWidth().clip(CardShape).background(p.raised).padding(18.dp), Arrangement.spacedBy(14.dp)) {
        Column {
            Text(e.objectClass.label, color = p.of(e.objectClass), style = Type.section)
            Briefs.holding[e.objectClass]?.let { Text(it, Modifier.padding(top = 2.dp), color = p.ink, style = Type.label) }
        }
        if (fields.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(26.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            fields.forEach { (k, v) -> Fact(k, v) }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) = Column {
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
