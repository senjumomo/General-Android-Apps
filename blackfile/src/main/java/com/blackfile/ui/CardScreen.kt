package com.blackfile.ui

import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.CompositionLocalProvider
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blackfile.data.Article
import com.blackfile.data.Block
import com.blackfile.data.Catalog
import com.blackfile.data.Entry
import com.blackfile.data.Facts
import com.blackfile.data.Library
import com.blackfile.data.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** How many files the home screen puts out each day. */
const val TODAY = 7

/** What the cards either side of a file are. Named rather than listed, so it can be worked out again after a restart. */
enum class Deck { Number, Today, Top, Drawn, Found, Saved, Recent, Random }

fun Deck.cards(seed: Long, library: Library, catalog: Catalog, query: Query): List<Entry> {
    val mature = library.showMature
    return when (this) {
        Deck.Number -> catalog.entries.filter { mature || !it.mature }
        Deck.Today -> catalog.deck(seed, library.briefs.keys, mature).take(TODAY)
        Deck.Top -> catalog.topRated(mature)
        Deck.Drawn -> catalog.illustrated(mature)
        Deck.Found -> catalog.search(query, mature)
        Deck.Saved -> library.saved.mapNotNull(catalog::byLink)
        Deck.Recent -> library.recent.mapNotNull(catalog::byLink)
        Deck.Random -> catalog.shuffled(seed, mature)
    }
}

sealed interface Load {
    data object Busy : Load
    data class Done(val article: Article, val facts: Facts) : Load
    data class Failed(val message: String) : Load

    companion object {
        suspend fun of(article: Article) = Done(article, withContext(Dispatchers.Default) { Facts.of(article) })

        suspend fun from(library: Library, entry: Entry, fresh: Boolean): Load = try {
            of(library.article(entry, fresh))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Failed(Library.explain(e))
        }
    }
}

/** One card per file, swiped sideways through the deck it was opened from. */
@Composable
fun CardScreen(library: Library, catalog: Catalog, link: String, deck: () -> List<Entry>, back: () -> Unit, part: (String, Part) -> Unit, links: (String) -> Unit) {
    val entry = catalog.byLink(link)
    if (entry == null) { MissingFile(back); return }

    // Fixed while the screen lives, so that saving or opening files does not reshuffle the cards under the reader.
    var current by rememberSaveable { mutableStateOf(entry.link) }
    val cards = remember { deck().let { d -> if (d.any { it.link == current }) d else listOf(entry) + d } }
    val pager = remember { PagerState(cards.indexOfFirst { it.link == current }.coerceAtLeast(0)) { cards.size } }
    LaunchedEffect(pager.settledPage) { current = cards[pager.settledPage].link }

    HorizontalPager(pager, Modifier.fillMaxSize().background(palette.ground), beyondViewportPageCount = 1, key = { cards[it].link }) { i ->
        Within(cards[i]) {
            CardPage(library, catalog, cards[i], pager.settledPage == i, { pager.currentPage - i + pager.currentPageOffsetFraction }, back, { part(cards[i].link, it) }) { links(cards[i].link) }
        }
    }
}

@Composable
fun MissingFile(back: () -> Unit) = Column(Modifier.fillMaxSize().statusBarsPadding()) {
    GlyphButton(Icons.Back, "Back", palette.ink, Modifier.padding(4.dp), back)
    Message("Not in the catalogue", "This file may have been removed from the wiki.")
}

@Composable
private fun CardPage(library: Library, catalog: Catalog, entry: Entry, active: Boolean, drift: () -> Float, back: () -> Unit, part: (Part) -> Unit, links: () -> Unit) {
    val p = palette
    val locked = library.isLocked(entry)
    val written = entry.link in library.briefs
    var load by remember { mutableStateOf<Load?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(active, locked, attempt) {
        if (locked) return@LaunchedEffect
        if (load !is Load.Done) library.kept(entry)?.let { load = Load.of(it) }
        if (!active) return@LaunchedEffect
        // Hand-written cards need nothing from the wiki. The others wait a moment, so that swiping past does not download.
        if (load !is Load.Done && !written) {
            load = Load.Busy
            delay(300)
            load = Load.from(library, entry, fresh = false)
        }
        delay(700)
        library.opened(entry)
    }

    val done = load as? Load.Done
    val brief = remember(done, library.briefs) { library.brief(entry, done?.facts) }
    val connected by produceState<Int?>(null, entry, library.bodyLinks[entry.link], library.showMature) {
        value = withContext(Dispatchers.Default) { library.connections(catalog, entry).size }
    }

    Column(Modifier.fillMaxSize().background(p.ground)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val scroll = rememberScrollState()
            CardFace(
                entry, brief, maxHeight, Modifier.fillMaxWidth().verticalScroll(scroll), least = 280.dp, above = 64.dp, hidden = locked, drift = drift, onPicture = { viewing = entry.cover },
                words = when {
                    locked -> {
                        {
                            Text("Marked as adult by the wiki", color = p.ink, style = Type.section)
                            Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
                                ActionButton("Open it") { library.unlocked += entry.link }
                                ActionButton("Go back", quiet = true, onClick = back)
                            }
                        }
                    }
                    brief.hook.isNotEmpty() -> null
                    load is Load.Failed -> {
                        {
                            Text("The summary could not be fetched. ${(load as? Load.Failed)?.message.orEmpty()}", color = p.dim, style = Type.label)
                            ActionButton("Try again", Modifier.padding(vertical = 12.dp), quiet = true) { attempt++ }
                        }
                    }
                    done != null -> { { Text("This file has no plain description. The full article is the best way in.", color = p.dim, style = Type.label) } }
                    else -> {
                        {
                            Row(Modifier.heightIn(min = 108.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(20.dp), color = p.dim, strokeWidth = 2.dp)
                                Text("Reading the file", Modifier.padding(start = 14.dp), color = p.dim, style = Type.label)
                            }
                        }
                    }
                },
            )
            val scrolled by remember { derivedStateOf { scroll.value > 420 } }
            val tint = if (scrolled) p.ink else OnPhoto
            if (active) PastPicture(scrolled)
            Row(Modifier.fillMaxWidth().background(if (scrolled) p.ground else Color.Transparent).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphButton(Icons.Back, "Back", tint, onClick = back)
                Text(if (scrolled) entry.id else "", Modifier.weight(1f).padding(start = 4.dp), color = tint, style = Type.section, maxLines = 1, overflow = TextOverflow.Ellipsis)
                ShareAndSave(library, entry, tint)
            }
        }
        if (!locked) Column(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            val logs = done?.facts?.incidents?.size
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                PartButton(Icons.Lock, "Containment", Modifier.weight(1f)) { part(Part.Contained) }
                PartButton(Icons.Alert, if (logs == 0) "No incidents" else "Incidents", Modifier.weight(1f), logs?.takeIf { it > 0 }, logs != 0) { part(Part.Incidents) }
                PartButton(Icons.Links, if (connected == 0) "Similar files" else "Connections", Modifier.weight(1f), connected?.takeIf { it > 0 }, onClick = links)
            }
            Box(
                Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(CardShape).background(p.of(entry.objectClass)).clickable(role = Role.Button) { part(Part.Article) }.padding(12.dp),
                Alignment.Center,
            ) { Text("Read the full article", color = OnClass, style = Type.label.copy(fontWeight = FontWeight.SemiBold)) }
        }
    }
    viewing?.let { url ->
        val pictures = done?.article?.images?.takeIf { it.isNotEmpty() } ?: entry.images.map { Block.Image(it, "") }
        PictureViewer(pictures, url) { viewing = null }
    }
}

@Composable
fun ShareAndSave(library: Library, entry: Entry, tint: Color) {
    val context = LocalContext.current
    GlyphButton(Icons.Share, "Share", tint) {
        val text = listOf(entry.id, entry.name).filter { it.isNotEmpty() }.joinToString(": ") + "\n" + entry.url
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    val saved = library.isSaved(entry)
    val haptics = LocalHapticFeedback.current
    val pop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    GlyphButton(if (saved) Icons.Saved else Icons.Save, if (saved) "Remove from saved" else "Save", tint, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
        library.toggleSaved(entry)
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!saved) scope.launch { pop.snapTo(0.6f); pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 500f)) }
    }
}

@Composable
private fun PartButton(icon: ImageVector, label: String, modifier: Modifier, count: Int? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val p = palette
    Column(
        modifier.fillMaxHeight().heightIn(min = 64.dp).clip(CardShape).background(p.raised).clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Glyph(icon, if (enabled) p.ink else p.dim, size = 20.dp)
            if (count != null) Text(count.grouped(), color = p.ink, style = Type.small)
        }
        Text(label, Modifier.padding(top = 5.dp), color = if (enabled) p.ink else p.dim, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Steeps everything inside in the file's class colour. */
@Composable
fun Within(entry: Entry, content: @Composable () -> Unit) = palette.let { p ->
    CompositionLocalProvider(LocalPalette provides remember(p, entry.objectClass) { p.within(entry.objectClass) }, content = content)
}
