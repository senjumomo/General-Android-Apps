package com.lumen.sky.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.lumen.sky.astro.Astro
import com.lumen.sky.model.Place
import com.lumen.sky.model.Places
import com.lumen.sky.model.SkyState
import com.lumen.sky.sky.SkyPalette
import java.text.Normalizer

private fun String.fold() = Normalizer.normalize(this, Normalizer.Form.NFD)
    .replace(Regex("\\p{M}"), "").lowercase()

@Composable
fun PlacesScreen(
    current: Place,
    devicePlace: Place?,
    nowMs: Long,
    onChoose: (Place) -> Unit,
    onUseLocation: () -> Unit,
    onClose: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim().fold()
        Places.all.filter { q.isEmpty() || it.name.fold().contains(q) || it.region.fold().contains(q) }
    }
    val minute = nowMs / 60_000

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xE605060E), Color(0xCC080B1E), Color(0xEB05060E))
                )
            )
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
    ) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 18.dp, end = 18.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp,
            ),
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp, start = 4.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f).padding(top = 6.dp)) {
                        Text("SKIES OF THE WORLD", style = Type.overline)
                        Text("Where to?", style = Type.display, modifier = Modifier.padding(top = 4.dp))
                    }
                    CloseButton(onClose)
                }
                Spacer(Modifier.height(18.dp))
                SearchField(query) { query = it }
                Spacer(Modifier.height(12.dp))
            }
            if (query.isBlank()) {
                item {
                    val here = devicePlace
                    if (here != null) {
                        PlaceRow(here, nowMs, minute, selected = current.isDevice, onClick = { onChoose(here) })
                    } else {
                        UseLocationRow(onUseLocation)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            items(filtered, key = { it.key }) { p ->
                PlaceRow(p, nowMs, minute, selected = p.key == current.key, onClick = { onChoose(p) })
                Spacer(Modifier.height(8.dp))
            }
            if (filtered.isEmpty()) {
                item {
                    Text(
                        "No sky by that name… yet.",
                        style = Type.phase.copy(fontSize = Type.title.fontSize, color = Color.White.copy(alpha = 0.6f)),
                        modifier = Modifier.padding(vertical = 30.dp, horizontal = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(18.dp), 0.2f)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(16.dp)) {
            val s = 1.6.dp.toPx()
            drawCircle(Color.White.copy(alpha = 0.6f), radius = size.width * 0.34f, center = Offset(size.width * 0.42f, size.height * 0.42f), style = Stroke(s))
            drawLine(Color.White.copy(alpha = 0.6f), Offset(size.width * 0.68f, size.height * 0.68f), Offset(size.width, size.height), s)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Search a city", style = Type.value.copy(color = Color.White.copy(alpha = 0.4f)))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = Type.value,
                cursorBrush = SolidColor(Color(0xFFFFD29A)),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun UseLocationRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(22.dp), 0.18f)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x22FFD29A)), contentAlignment = Alignment.Center) {
            LocationGlyph(Modifier.size(16.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text("Use my location", style = Type.value)
            Text("See the sky right above you", style = Type.body.copy(fontSize = Type.label.fontSize, shadow = null))
        }
    }
}

@Composable
private fun PlaceRow(place: Place, nowMs: Long, minute: Long, selected: Boolean, onClick: () -> Unit) {
    // Recomputed once a minute: a small live preview of every sky.
    val alt = remember(place, minute) { Astro.sunPosition(nowMs, place.lat, place.lon).altitudeDeg }
    val colors = remember(alt) { SkyPalette.forAltitude(alt) }
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (selected) Modifier.glass(shape, 0.3f).background(colors.accent.copy(alpha = 0.06f))
                else Modifier.glass(shape, 0.1f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(44.dp).clip(CircleShape)) {
            drawRect(Brush.verticalGradient(listOf(colors.zenith, colors.mid, colors.horizon)))
            if (alt > -2) {
                val y = size.height * (0.78f - (alt / 90f).toFloat().coerceIn(0f, 1f) * 0.6f)
                drawCircle(
                    Brush.radialGradient(listOf(colors.glow, Color.Transparent), center = Offset(size.width / 2, y), radius = size.width * 0.45f),
                    radius = size.width * 0.45f, center = Offset(size.width / 2, y),
                )
                drawCircle(colors.sunCore, radius = size.width * 0.09f, center = Offset(size.width / 2, y))
            } else if (colors.starAlpha > 0.3f) {
                listOf(0.3f to 0.3f, 0.7f to 0.22f, 0.55f to 0.5f, 0.2f to 0.62f).forEach { (x, y) ->
                    drawCircle(Color.White.copy(alpha = colors.starAlpha * 0.8f), radius = 1.dp.toPx(), center = Offset(x * size.width, y * size.height))
                }
            }
            drawRect(Color.Black.copy(alpha = 0.55f), topLeft = Offset(0f, size.height * 0.8f))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(place.name, style = Type.value)
            Text(place.region, style = Type.body.copy(fontSize = Type.label.fontSize, shadow = null, color = Color.White.copy(alpha = 0.55f)))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(SkyState.formatTime(nowMs, place), style = Type.value)
            Text(
                phaseTitle(alt, place, nowMs),
                style = Type.phase.copy(fontSize = Type.label.fontSize, shadow = null, color = colors.accent.copy(alpha = 0.9f)),
            )
        }
    }
}

private fun phaseTitle(alt: Double, place: Place, nowMs: Long): String {
    val rising = Astro.sunPosition(nowMs + 60_000, place.lat, place.lon).altitudeDeg > alt
    return when {
        alt > Astro.GOLDEN_ALT -> "Daylight"
        alt > Astro.SUNRISE_ALT -> "Golden hour"
        alt > Astro.BLUE_HIGH_ALT -> if (rising) "Dawn" else "Dusk"
        alt > Astro.BLUE_LOW_ALT -> "Blue hour"
        alt > Astro.ASTRO_ALT -> "Twilight"
        else -> "Night"
    }
}
