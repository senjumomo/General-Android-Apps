package com.blackfile.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.blackfile.data.Clearance
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blackfile.data.Catalog
import com.blackfile.data.Entry
import com.blackfile.data.Library
import com.blackfile.data.ObjectClass
import com.blackfile.data.Query
import com.blackfile.data.SeriesInfo
import com.blackfile.data.Sort
import com.blackfile.data.Sync

@Composable
fun HomeScreen(library: Library, catalog: Catalog, open: (String, Deck, Long) -> Unit, browse: (Query, Boolean) -> Unit, random: () -> Unit, settings: () -> Unit) {
    val p = palette
    val mature = library.showMature
    val day = rememberSaveable { library.today() }
    val deck = remember(catalog, library.briefs, mature) { catalog.deck(day, library.briefs.keys, mature).take(TODAY) }
    val top = remember(catalog, mature) { catalog.topRated(mature).take(20) }
    val drawn = remember(catalog, mature) { catalog.illustrated(mature).take(20) }
    val recent = remember(catalog, library.recent) { library.recent.mapNotNull(catalog::byLink) }

    val pager = rememberPagerState { deck.size + 1 }
    val list = rememberLazyListState()
    val density = LocalDensity.current
    val past by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { 380.dp.toPx() } } }
    PastPicture(past)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The top of the next section shows below the hero, so it is plain that the page goes on.
        val hero = (maxHeight - 76.dp).coerceIn(480.dp, 760.dp)
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Box {
                    if (deck.isNotEmpty()) TodaysDeck(library, pager, deck, hero, random, { browse(Query(), false) }) { open(it.link, Deck.Today, day) }
                    val tint = if (deck.isEmpty()) p.ink else OnPhoto
                    Column(Modifier.statusBarsPadding()) {
                        if (deck.isNotEmpty()) DeckProgress(pager, deck.size)
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Blackfile", Modifier.weight(1f), color = tint, style = Type.section)
                            GlyphButton(Icons.Search, "Search ${files(catalog.entries.size)}", tint) { browse(Query(), true) }
                            GlyphButton(Icons.Settings, "Settings", tint, onClick = settings)
                        }
                    }
                }
            }
            if (library.read.isNotEmpty()) item { ClearanceCard(Clearance.of(library.read.size)) }
            if (recent.isNotEmpty()) {
                item { Section("Recently opened") }
                item { Cards(recent, 136, 176) { open(it, Deck.Recent, 0) } }
            }
            item { Section("Top rated", action = "See all") { browse(Query(sort = Sort.Rating), false) } }
            item { Cards(top, 176, 248, library.read) { open(it, Deck.Top, 0) } }
            item { Section("By class") }
            item { Classes(catalog) { browse(Query(classes = setOf(it), sort = Sort.Rating), false) } }
            if (drawn.isNotEmpty()) {
                item { Section("Illustrated", action = "See all") { browse(Query(tag = "illustrated", sort = Sort.Rating), false) } }
                item { Cards(drawn, 248, 248, library.read) { open(it, Deck.Drawn, 0) } }
            }
            item { Section("Series") }
            items(catalog.series.chunked(2)) { pair ->
                Pair(pair) { s, m -> SeriesTile(s, m) { browse(Query(series = s.key), false) } }
            }
        }
        if (past) Box(Modifier.fillMaxWidth().background(p.ground).statusBarsPadding())
    }
}

/** The day's files, one filling the screen at a time. */
@Composable
private fun TodaysDeck(library: Library, pager: PagerState, deck: List<Entry>, height: Dp, random: () -> Unit, browse: () -> Unit, open: (Entry) -> Unit) {
    HorizontalPager(pager, beyondViewportPageCount = 1, key = { deck.getOrNull(it)?.link ?: "end" }) { i ->
        val e = deck.getOrNull(i) ?: return@HorizontalPager EndOfToday(deck.size, height, random, browse)
        val brief = library.brief(e, null)
        CoverWithTitle(
            e, brief.kind, Modifier.fillMaxWidth().height(height).clickable(onClickLabel = "Open the file", role = Role.Button) { open(e) },
            above = 72.dp, below = 300.dp, floor = LocalDark.ground.takeIf { palette.dark } ?: floorOf(e),
            most = (height * 0.2f).coerceIn(88.dp, 128.dp), drift = { pager.currentPage - i + pager.currentPageOffsetFraction },
        ) {
            if (brief.hook.isNotEmpty()) Text(brief.hook, Modifier.padding(top = 8.dp), color = OnPhoto.copy(alpha = 0.86f), style = Type.label.copy(fontSize = 17.sp, lineHeight = 24.sp), maxLines = 4, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 18.dp, bottom = if (palette.dark) 6.dp else 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Open the file", color = LocalDark.of(e.objectClass), style = Type.label.copy(fontWeight = FontWeight.SemiBold))
                Glyph(Icons.Next, LocalDark.of(e.objectClass), Modifier.padding(start = 6.dp), 18.dp)
            }
        }
    }
}

/** One stroke for each of the day's files, filled as far as the reader has swiped. */
@Composable
private fun DeckProgress(pager: PagerState, count: Int) {
    val tint = OnPhoto
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp).semantics(mergeDescendants = true) {
            contentDescription = if (pager.currentPage < count) "File ${pager.currentPage + 1} of $count" else "All $count seen"
        },
        Arrangement.spacedBy(4.dp),
    ) {
        repeat(count) { i ->
            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).drawBehind { drawRect(tint.copy(alpha = if (i <= pager.currentPage) 0.95f else 0.28f)) })
        }
    }
}

/** Where the day's files stop. Always dark, like the pictures it follows. */
@Composable
private fun EndOfToday(count: Int, height: Dp, random: () -> Unit, browse: () -> Unit) =
    CompositionLocalProvider(LocalPalette provides DarkPalette) {
        val p = palette
        Column(Modifier.fillMaxWidth().height(height).background(p.ground).padding(horizontal = 32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Emblem(Icons.Check, p.of(ObjectClass.Safe), p.ground)
            Text("That's today's $count", Modifier.padding(top = 24.dp), color = p.ink, style = Type.screen, textAlign = TextAlign.Center)
            Text("A new set arrives tomorrow.", Modifier.padding(top = 8.dp, bottom = 32.dp), color = p.dim, style = Type.label)
            ActionButton("Open a random file", Modifier.fillMaxWidth(), onClick = random)
            ActionButton("Browse everything", Modifier.fillMaxWidth().padding(top = 8.dp), quiet = true, onClick = browse)
        }
    }

/** How much the reader has opened, and what it takes to move up. */
@Composable
private fun ClearanceCard(c: Clearance) {
    val p = palette
    val filled by animateFloatAsState(c.progress, tween(600), label = "clearance")
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp).clip(CardShape).background(p.raised).padding(16.dp).semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
            Text("Clearance level ${c.level}", color = p.ink, style = Type.rowNumber)
            Text("${files(c.read)} read", color = p.dim, style = Type.small)
        }
        Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(p.line)) {
            Box(Modifier.fillMaxWidth(filled.coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(p.of(ObjectClass.Safe)))
        }
        Text(c.next?.let { "${(it - c.read).grouped()} more for level ${c.level + 1}" } ?: "Top clearance. There's nothing they can't tell you.", color = p.dim, style = Type.small)
    }
}

@Composable
private fun Cards(list: List<Entry>, w: Int, h: Int, read: Set<String> = emptySet(), open: (String) -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(list, key = { it.link }) { e -> FileCard(e, width = w.dp, height = h.dp, read = e.link in read) { open(e.link) } }
    }

/** A solid block of each class colour, cut with the same rings as the plates. */
@Composable
private fun Classes(catalog: Catalog, pick: (ObjectClass) -> Unit) {
    val shown = ObjectClass.browsable.mapNotNull { c -> catalog.classCounts[c]?.let { c to it } }
    Column {
        for (pair in shown.chunked(2)) Pair(pair) { (c, n), m ->
            val color = palette.of(c)
            val outline = remember(c) { Outline(c.name) }
            Column(
                m.height(96.dp).clip(CardShape).background(color).drawWithCache {
                    val at = Offset(size.width * 0.96f, size.height * 0.92f)
                    val rings = (3 downTo 1).map { i -> outline.ring(at, size.height * 0.3f * i, i) to lerp(color, Color.Black, 0.30f - 0.065f * i) }
                    onDrawBehind { for ((path, shade) in rings) drawPath(path, shade) }
                }.clickable(role = Role.Button) { pick(c) }.padding(horizontal = 16.dp, vertical = 12.dp),
                Arrangement.SpaceBetween,
            ) {
                Text(c.label, color = OnClass, style = Type.section, maxLines = 1)
                Text(files(n), color = OnClass, style = Type.small)
            }
        }
    }
}

/** Two things side by side, or one keeping to its half. */
@Composable
private fun <T> Pair(pair: List<T>, tile: @Composable (T, Modifier) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
        pair.forEach { tile(it, Modifier.weight(1f)) }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    }

@Composable
private fun SeriesTile(s: SeriesInfo, modifier: Modifier, onClick: () -> Unit) {
    val p = palette
    Column(modifier.clip(CardShape).background(p.raised).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(s.label, color = p.ink, style = Type.rowNumber, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(s.range ?: files(s.count), Modifier.padding(top = 3.dp), color = p.dim, style = Type.small, maxLines = 1)
    }
}

/** First launch: the catalogue has to arrive before there is anything to show. */
@Composable
fun SetupScreen(library: Library) {
    val p = palette
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(28.dp), Arrangement.Center) {
        Text("Blackfile", color = p.ink, style = Type.screen.copy(fontSize = 84.sp, lineHeight = 84.sp))
        Spacer(Modifier.height(14.dp))
        when (val s = library.sync) {
            is Sync.Failed -> {
                Text("The catalogue could not be downloaded. ${s.message}", color = p.dim, style = Type.label)
                Spacer(Modifier.height(20.dp))
                ActionButton("Try again") { library.refresh() }
            }
            else -> {
                val n = (s as? Sync.Running)?.count ?: 0
                Text("Downloading the catalogue, about 8 MB. This happens once.", color = p.dim, style = Type.label)
                Spacer(Modifier.height(24.dp))
                val bar = Modifier.fillMaxWidth().height(5.dp)
                if (n == 0) LinearProgressIndicator(bar, color = p.ink, trackColor = p.line)
                else LinearProgressIndicator({ (n / 10_000f).coerceAtMost(1f) }, bar, color = p.ink, trackColor = p.line, drawStopIndicator = {})
                Text(if (n == 0) "Fetching names" else files(n), Modifier.padding(top = 12.dp), color = p.dim, style = Type.small)
            }
        }
    }
}
