package com.blackfile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
    val recent = library.recent.mapNotNull(catalog::byLink)

    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
    // What is left under the title and the search box, with a sliver of the next section showing.
    val room = (maxHeight - 188.dp).coerceIn(500.dp, 720.dp)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Blackfile", color = p.ink, style = Type.screen)
                GlyphButton(Icons.Settings, "Settings", p.ink, onClick = settings)
            }
        }
        item {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 10.dp).fillMaxWidth().clip(CardShape).background(p.raised)
                    .clickable(role = Role.Button) { browse(Query(), true) }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(Icons.Search, p.dim, size = 20.dp)
                Text("Search ${files(catalog.entries.size)}", Modifier.padding(start = 12.dp), color = p.dim, style = Type.label)
            }
        }
        if (deck.isNotEmpty()) item { TodaysDeck(library, deck, room) { open(it.link, Deck.Today, day) } }
        if (recent.isNotEmpty()) {
            item { Section("Recently opened") }
            item { Cards(recent, 132, 172) { open(it, Deck.Recent, 0) } }
        }
        item { Section("Top rated", action = "See all") { browse(Query(sort = Sort.Rating), false) } }
        item { Cards(top, 168, 224) { open(it, Deck.Top, 0) } }
        item { Section("By class") }
        item { Classes(catalog) { browse(Query(classes = setOf(it), sort = Sort.Rating), false) } }
        if (drawn.isNotEmpty()) {
            item { Section("Illustrated", action = "See all") { browse(Query(tag = "illustrated", sort = Sort.Rating), false) } }
            item { Cards(drawn, 220, 220) { open(it, Deck.Drawn, 0) } }
        }
        item { Section("Series") }
        items(catalog.series, key = { it.key }) { s -> SeriesRow(s) { browse(Query(series = s.key), false) } }
    }
    }
}

/** The day's cards, one at a time, with the edges of the ones either side showing. */
@Composable
private fun TodaysDeck(library: Library, deck: List<Entry>, height: Dp, open: (Entry) -> Unit) {
    val pager = rememberPagerState { deck.size }
    HorizontalPager(
        pager, contentPadding = PaddingValues(horizontal = 20.dp), pageSpacing = 10.dp, beyondViewportPageCount = 1,
        verticalAlignment = Alignment.Top, key = { deck[it].link },
    ) { i ->
        val e = deck[i]
        CardFace(
            e, library.brief(e, null), height,
            Modifier.height(height).clip(CardShape).background(palette.raised).clickable(onClickLabel = "Open the file", role = Role.Button) { open(e) },
            least = 150.dp,
        )
    }
}

@Composable
private fun Cards(list: List<Entry>, w: Int, h: Int, open: (String) -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.link }) { e -> FileCard(e, width = w.dp, height = h.dp) { open(e.link) } }
    }

/** One bar per class, sized by how many files carry it. */
@Composable
private fun Classes(catalog: Catalog, pick: (ObjectClass) -> Unit) {
    val p = palette
    val shown = ObjectClass.browsable.mapNotNull { c -> catalog.classCounts[c]?.let { c to it } }
    val most = shown.maxOfOrNull { it.second } ?: 1
    Column(Modifier.padding(horizontal = 12.dp)) {
        for ((c, n) in shown) {
            Column(Modifier.fillMaxWidth().clip(CardShape).clickable(role = Role.Button) { pick(c) }.padding(horizontal = 8.dp, vertical = 9.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text(c.label, color = p.ink, style = Type.label)
                    Text(n.grouped(), color = p.dim, style = Type.label)
                }
                Box(Modifier.padding(top = 7.dp).fillMaxWidth((n.toFloat() / most).coerceAtLeast(0.012f)).height(5.dp).background(p.of(c)))
            }
        }
    }
}

@Composable
private fun SeriesRow(s: SeriesInfo, onClick: () -> Unit) {
    val p = palette
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 13.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        Text(s.label, color = p.ink, style = Type.label)
        Text(s.range ?: s.count.grouped(), color = p.dim, style = Type.label)
    }
}

/** First launch: the catalogue has to arrive before there is anything to show. */
@Composable
fun SetupScreen(library: Library) {
    val p = palette
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(28.dp), Arrangement.Center) {
        Text("Blackfile", color = p.ink, style = Type.number)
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
