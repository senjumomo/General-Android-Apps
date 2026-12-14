package com.bestiary.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.bestiary.model.Bestiary
import com.bestiary.model.Certainty
import com.bestiary.model.Entity
import com.bestiary.model.Look
import com.bestiary.render.Specimen
import com.bestiary.render.drawBlackHoleSprite

@Composable
fun HomeScreen(
    filter: Certainty?,
    onFilter: (Certainty?) -> Unit,
    onOpen: (Entity) -> Unit,
    onScale: () -> Unit,
    time: () -> Float,
    gridState: LazyGridState,
) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        modifier = Modifier.fillMaxSize().background(Void),
        contentPadding = PaddingValues(
            start = 18.dp, end = 18.dp,
            top = insets.calculateTopPadding() + 20.dp,
            bottom = insets.calculateBottomPadding() + 32.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Column(Modifier.padding(horizontal = 4.dp)) {
                Text("A FIELD GUIDE TO THE STRANGE", style = Type.overline)
                Text("Bestiary", style = Type.hero, modifier = Modifier.padding(top = 6.dp))
                Text(
                    "Black holes, dead stars and things that may not exist at all, ranked by how sure we are that they're real.",
                    style = Type.body,
                    modifier = Modifier.padding(top = 6.dp, end = 12.dp),
                )
            }
        }
        item(span = { GridItemSpan(2) }) { ScaleDiveCard(onScale) }
        item(span = { GridItemSpan(2) }) { Filters(filter, onFilter) }

        Certainty.entries.filter { filter == null || it == filter }.forEach { c ->
            item(span = { GridItemSpan(2) }, key = "h-${c.name}") { SectionHeader(c) }
            items(Bestiary.all.filter { it.certainty == c }, key = { it.id }) { e ->
                SpecimenCard(e, time) { onOpen(e) }
            }
        }
        item(span = { GridItemSpan(2) }) {
            Text(
                "Planet, Moon and Sun maps: Solar System Scope (solarsystemscope.com), CC BY 4.0 " +
                    "(creativecommons.org/licenses/by/4.0). Lit and animated in the app.",
                style = Type.small.copy(color = Dim.copy(alpha = 0.6f)),
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 28.dp, bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun ScaleDiveCard(onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .glass(RoundedCornerShape(28.dp), 0.03f)
            .clickable(onClick = onClick)
    ) {
        // A row of ever-larger things, vanishing off to the right.
        Canvas(Modifier.fillMaxSize()) {
            val base = size.height * 0.78f
            var x = size.width * 0.42f
            val sizes = listOf(3f, 6f, 12f, 24f, 48f, 96f, 190f)
            val colours = listOf(
                Color(0xFF8FB0FF), Color(0xFFCFE3FF), Color(0xFF6EA8E6), Color(0xFFFFC46B),
                Color(0xFFFF6A3D), Color(0xFFFFA24C), Color(0xFF7F8CFF),
            )
            sizes.forEachIndexed { i, d ->
                val r = d * density / 2
                val c = Offset(x + r, base - r)
                if (i == 5) {
                    drawBlackHoleSprite(c, r * 0.55f, colours[i], 0f, Look.BlackHole)
                } else {
                    drawCircle(
                        Brush.radialGradient(listOf(Color.White, colours[i], colours[i].copy(alpha = 0.2f)), center = c - Offset(r * 0.3f, r * 0.3f), radius = r * 1.4f),
                        radius = r, center = c,
                    )
                }
                x += r * 2 + 6 * density
            }
            drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, base + 1), Offset(size.width, base + 1), 1f)
        }
        Column(Modifier.padding(20.dp)) {
            Text("THE SCALE DIVE", style = Type.overline.copy(color = Color(0xFFFFC46B)))
            Text("From you to the\nedge of everything", style = Type.title, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun Filters(filter: Certainty?, onFilter: (Certainty?) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Chip("All", null, filter == null) { onFilter(null) }
        Certainty.entries.forEach { c -> Chip(c.label, c.color, filter == c) { onFilter(if (filter == c) null else c) } }
    }
}

@Composable
private fun Chip(label: String, dot: Color?, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .background(if (selected) Ink else Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = if (selected) 0f else 0.1f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(7.dp))
        }
        Text(label, style = Type.label.copy(fontSize = Type.small.fontSize, color = if (selected) Void else Ink))
    }
}

@Composable
private fun SectionHeader(c: Certainty) {
    Column(Modifier.padding(top = 18.dp, start = 4.dp, end = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CertaintyMeter(c)
            Spacer(Modifier.width(10.dp))
            Text(c.label.uppercase(), style = Type.overline.copy(color = c.color))
        }
        Text(c.blurb, style = Type.italic.copy(fontSize = Type.label.fontSize, lineHeight = Type.body.lineHeight, color = Ink.copy(alpha = 0.7f)), modifier = Modifier.padding(top = 4.dp))
    }
}

/** Four bars: how real is it? */
@Composable
fun CertaintyMeter(c: Certainty, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        for (i in 1..4) {
            Box(
                Modifier
                    .width(4.dp)
                    .height((5 + i * 3).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i <= c.level) c.color else Color.White.copy(alpha = 0.12f))
            )
        }
    }
}

@Composable
private fun SpecimenCard(e: Entity, time: () -> Float, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.clip(shape).clickable(onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(Color.Black)
                .border(1.dp, Color.White.copy(alpha = 0.07f), shape)
        ) {
            Specimen(e, time, Modifier.fillMaxSize(), resolution = 170)
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                CertaintyMeter(e.certainty, Modifier.height(14.dp))
            }
        }
        Text(e.name, style = Type.label, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
        Text(e.kind, style = Type.small, modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 4.dp))
    }
}
