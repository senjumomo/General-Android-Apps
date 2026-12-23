package com.blackfile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blackfile.data.Catalog
import com.blackfile.data.Connection
import com.blackfile.data.Direction
import com.blackfile.data.Entry
import com.blackfile.data.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val INNER = 6
private const val OUTER = 10

/** The row at the foot of a file: what it is tied to, or failing that, what it resembles. */
@Composable
fun ConnectionsRow(library: Library, catalog: Catalog, entry: Entry, open: (String) -> Unit, map: () -> Unit) {
    val links = remember(catalog, entry, library.bodyLinks[entry.link], library.showMature) { library.connections(catalog, entry) }
    if (links.isNotEmpty()) {
        Section("Connections", action = "Open map", onAction = map)
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(links.take(20), key = { it.entry.link }) { c ->
                Column(Modifier.width(150.dp)) {
                    FileCard(c.entry, width = 150.dp, height = 190.dp) { open(c.entry.link) }
                    Text(c.direction.label, Modifier.padding(top = 7.dp), color = palette.dim, style = Type.small, maxLines = 1)
                }
            }
        }
    } else {
        val similar by produceState(emptyList<Entry>(), catalog, entry, library.showMature) {
            value = withContext(Dispatchers.Default) { catalog.connections.similar(entry, library.showMature) }
        }
        if (similar.isNotEmpty()) {
            Section("Similar tags")
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(similar, key = { it.link }) { e -> FileCard(e, width = 150.dp, height = 190.dp) { open(e.link) } }
            }
        }
    }
}

@Composable
fun ConnectionsScreen(library: Library, catalog: Catalog, link: String, back: () -> Unit, file: (String) -> Unit, centre: (String) -> Unit) {
    val p = palette
    val entry = catalog.byLink(link)
    val links = remember(catalog, entry, library.bodyLinks[link], library.showMature) { entry?.let { library.connections(catalog, it) }.orEmpty() }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Icons.Back, "Back", p.ink, onClick = back)
            Text("Connections", Modifier.padding(start = 6.dp), color = p.ink, style = Type.section)
        }
        if (entry == null) { Message("Not in the catalogue", "This file may have been removed from the wiki."); return@Column }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item(key = "title") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(entry.id, color = p.ink, style = Type.screen)
                    if (entry.name.isNotEmpty()) Text(entry.name, color = p.dim, style = Type.label)
                }
            }
            if (links.isEmpty()) item(key = "none") {
                Message("No connections", "No other file links to this one, and it links to none.") { ActionButton("Open the file") { file(entry.link) } }
            } else {
                item(key = "map") { LinkMap(catalog, entry, links, file, centre) }
                item(key = "hint") {
                    val shown = minOf(links.size, INNER + OUTER)
                    Text(
                        if (shown < links.size) "Showing $shown of ${links.size}, top rated first. Tap a file to move to it." else "Tap a file to move to it, or the centre to read it.",
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp), color = p.dim, style = Type.small, textAlign = TextAlign.Center,
                    )
                }
                for (d in Direction.entries) {
                    val group = links.filter { it.direction == d }
                    if (group.isEmpty()) continue
                    item(key = d.name) { Section(d.label) }
                    items(group, key = { "${d.name}/${it.entry.link}" }) { c -> FileRow(c.entry) { file(c.entry.link) } }
                }
            }
        }
    }
}

/** Files on two rings around the current one. A solid line is a mention, a dashed one is a mention from the other side. */
@Composable
private fun LinkMap(catalog: Catalog, centre: Entry, links: List<Connection>, file: (String) -> Unit, move: (String) -> Unit) {
    val p = palette
    val shown = remember(links) { links.take(INNER + OUTER) }
    // One ring needs far less room than two.
    val midY = if (shown.size > INNER) 240.dp else 170.dp
    BoxWithConstraints(Modifier.fillMaxWidth().height(midY * 2 + 20.dp)) {
        val w = maxWidth.coerceAtMost(520.dp)
        val left = (maxWidth - w) / 2
        val spots = remember(shown, w) {
            val inner = minOf(shown.size, INNER); val outer = shown.size - inner
            shown.indices.map { i ->
                val onInner = i < inner
                val n = if (onInner) inner else outer
                val turn = if (onInner) 0.0 else PI / n.coerceAtLeast(1)
                val a = -PI / 2 + turn + 2 * PI * (if (onInner) i else i - inner) / n
                val rx = if (onInner) w * 0.25f else w * 0.415f
                val ry = if (onInner) 118.dp else 205.dp
                (left + w / 2 + rx * cos(a).toFloat()) to (midY + ry * sin(a).toFloat())
            }
        }
        val middle = (left + w / 2) to midY
        Canvas(Modifier.fillMaxSize()) {
            fun at(s: Pair<Dp, Dp>) = Offset(s.first.toPx(), s.second.toPx())
            // Ties among the neighbours themselves sit faintly behind.
            for (i in shown.indices) for (j in i + 1 until shown.size) {
                if (catalog.connections.linked(shown[i].entry, shown[j].entry)) drawLine(p.line, at(spots[i]), at(spots[j]), 1.dp.toPx())
            }
            shown.forEachIndexed { i, c ->
                val dash = if (c.direction == Direction.In) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())) else null
                drawLine(p.of(c.entry.objectClass).copy(alpha = 0.75f), at(middle), at(spots[i]), (if (c.direction == Direction.Both) 3.dp else 1.5.dp).toPx(), pathEffect = dash)
            }
        }
        shown.forEachIndexed { i, c -> Node(c.entry, spots[i], 46.dp, "Move to ${c.entry.id} ${c.entry.name}. ${c.direction.label}") { move(c.entry.link) } }
        Node(centre, middle, 88.dp, "Read ${centre.id}", labelled = false) { file(centre.link) }
    }
}

@Composable
private fun Node(e: Entry, at: Pair<Dp, Dp>, size: Dp, action: String, labelled: Boolean = true, onClick: () -> Unit) {
    val p = palette
    val width = maxOf(size, 72.dp)
    Column(
        Modifier.offset(at.first - width / 2, at.second - size / 2).width(width).semantics(mergeDescendants = true) { contentDescription = action }
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Cover(e, Modifier.size(size).clip(CircleShape).background(p.raised).border(2.dp, p.of(e.objectClass), CircleShape))
        if (labelled) Text(
            e.id.removePrefix("SCP-"), Modifier.padding(top = 2.dp).background(p.ground.copy(alpha = 0.8f), CardShape).padding(horizontal = 4.dp),
            color = p.ink, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
