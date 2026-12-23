package com.blackfile.ui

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
fun HomeScreen(library: Library, catalog: Catalog, open: (String, Deck, Long) -> Unit, browse: (Query, Boolean) -> Unit, settings: () -> Unit) {
    val p = palette
    val mature = library.showMature
    val day = rememberSaveable { library.today() }
    val deck = remember(catalog, library.briefs, mature) { catalog.deck(day, library.briefs.keys, mature) }
    val top = remember(catalog, mature) { catalog.topRated(mature).take(20) }
    val drawn = remember(catalog, mature) { catalog.illustrated(mature).take(20) }
    val recent = remember(catalog, library.recent) { library.recent.mapNotNull(catalog::byLink) }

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
                    if (deck.isNotEmpty()) TodaysDeck(library, deck, hero) { open(it.link, Deck.Today, day) }
                    val tint = if (deck.isEmpty()) p.ink else OnPhoto
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Blackfile", Modifier.weight(1f), color = tint, style = Type.section)
                        GlyphButton(Icons.Search, "Search ${files(catalog.entries.size)}", tint) { browse(Query(), true) }
                        GlyphButton(Icons.Settings, "Settings", tint, onClick = settings)
                    }
                }
            }
            if (recent.isNotEmpty()) {
                item { Section("Recently opened") }
                item { Cards(recent, 136, 176) { open(it, Deck.Recent, 0) } }
            }
            item { Section("Top rated", action = "See all") { browse(Query(sort = Sort.Rating), false) } }
            item { Cards(top, 176, 248) { open(it, Deck.Top, 0) } }
            item { Section("By class") }
            item { Classes(catalog) { browse(Query(classes = setOf(it), sort = Sort.Rating), false) } }
            if (drawn.isNotEmpty()) {
                item { Section("Illustrated", action = "See all") { browse(Query(tag = "illustrated", sort = Sort.Rating), false) } }
                item { Cards(drawn, 248, 248) { open(it, Deck.Drawn, 0) } }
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
private fun TodaysDeck(library: Library, deck: List<Entry>, height: Dp, open: (Entry) -> Unit) {
    val pager = rememberPagerState { deck.size }
    HorizontalPager(pager, beyondViewportPageCount = 1, key = { deck[it].link }) { i ->
        val e = deck[i]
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

@Composable
private fun Cards(list: List<Entry>, w: Int, h: Int, open: (String) -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(list, key = { it.link }) { e -> FileCard(e, width = w.dp, height = h.dp) { open(e.link) } }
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
                m.height(92.dp).clip(CardShape).background(color).drawWithCache {
                    val at = Offset(size.width * 0.96f, size.height * 0.92f)
                    val rings = (3 downTo 1).map { i -> outline.ring(at, size.height * 0.3f * i, i) to lerp(color, Color.Black, 0.30f - 0.065f * i) }
                    onDrawBehind { for ((path, shade) in rings) drawPath(path, shade) }
                }.clickable(role = Role.Button) { pick(c) }.padding(horizontal = 14.dp, vertical = 11.dp),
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
        pair.forEach { tile(it, Modifier.weight(1f)) }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    }

@Composable
private fun SeriesTile(s: SeriesInfo, modifier: Modifier, onClick: () -> Unit) {
    val p = palette
    Column(modifier.clip(CardShape).background(p.raised).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) {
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
