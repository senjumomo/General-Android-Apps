package com.lumen.sky.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lumen.sky.astro.Astro
import com.lumen.sky.model.SkyState
import com.lumen.sky.sky.drawMoonDisc
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

private const val SYNODIC_DAYS = 29.530588

private data class Night(val day: Int, val weekday: String, val phase: Double, val label: String?)

@Composable
fun MoonScreen(state: SkyState, onClose: () -> Unit) {
    val place = state.place
    val zone = state.zone
    val illum = state.moonLight
    val southern = place.lat < 0

    val info = remember(place, state.date) {
        val (rise, set) = Astro.moonRiseSet(state.date, zone, place.lat, place.lon)
        val nextFull = Astro.nextPhase(state.epochMs, 0.5)
        val nextNew = Astro.nextPhase(state.epochMs, 0.0)
        val fullDays = mutableSetOf<java.time.LocalDate>()
        val newDays = mutableSetOf<java.time.LocalDate>()
        for ((target, into) in listOf(0.5 to fullDays, 0.0 to newDays)) {
            var t = state.date.atStartOfDay(zone).toInstant().toEpochMilli()
            repeat(2) {
                val hit = Astro.nextPhase(t, target)
                into += Instant.ofEpochMilli(hit).atZone(zone).toLocalDate()
                t = hit + 86_400_000L
            }
        }
        val nights = (0 until 30).map { i ->
            val d = state.date.plusDays(i.toLong())
            val ms = d.atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
            Night(
                day = d.dayOfMonth,
                weekday = d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
                phase = Astro.moonIllumination(ms).phase,
                label = when (d) {
                    in fullDays -> "Full"
                    in newDays -> "New"
                    else -> null
                },
            )
        }
        MoonInfo(rise, set, nextFull, nextNew, nights)
    }

    val stars = remember { List(140) { Random(it * 31 + 5).let { r -> Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } } }
    val dayFmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF02030A), Color(0xFF080C24), Color(0xFF121844))))
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Canvas(Modifier.fillMaxSize()) {
            stars.forEach { (x, y, b) ->
                drawCircle(
                    Color.White.copy(alpha = 0.15f + b * b * 0.6f),
                    radius = (0.5f + b * b * 1.2f) * density * 0.6f,
                    center = Offset(x * size.width, y * size.height * 0.7f),
                )
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("THE MOON", style = Type.overline)
                    Text("Over ${place.name}", style = Type.label.copy(color = Color.White.copy(alpha = 0.8f)))
                }
                CloseButton(onClose)
            }

            Box(Modifier.padding(top = 28.dp).size(250.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color(0xFFCFD8FF).copy(alpha = 0.10f + 0.20f * illum.fraction.toFloat()), Color.Transparent),
                            center = center, radius = size.minDimension / 2,
                        ),
                    )
                    drawMoonDisc(
                        center = center,
                        radius = size.minDimension * 0.29f,
                        phase = illum.phase,
                        lit = Color(0xFFF6F2E6),
                        dark = Color(0xFF161B38),
                        mirrored = southern,
                    )
                }
            }

            Text(Astro.phaseName(illum.phase), style = Type.display, textAlign = TextAlign.Center)
            Text(
                "${(illum.fraction * 100).toInt()}% illuminated  ·  ${"%.1f".format(illum.phase * SYNODIC_DAYS)} days old",
                style = Type.body,
                modifier = Modifier.padding(top = 6.dp),
            )

            Row(
                Modifier
                    .padding(top = 26.dp)
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(24.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                MoonStat("MOONRISE", SkyState.formatTime(info.rise, place), Modifier.weight(1f))
                MoonStat("MOONSET", SkyState.formatTime(info.set, place), Modifier.weight(1f))
                MoonStat("FULL", Instant.ofEpochMilli(info.nextFull).atZone(zone).format(dayFmt), Modifier.weight(1f))
                MoonStat("NEW", Instant.ofEpochMilli(info.nextNew).atZone(zone).format(dayFmt), Modifier.weight(1f))
            }

            Text(
                "THE NEXT THIRTY NIGHTS",
                style = Type.overline,
                modifier = Modifier.fillMaxWidth().padding(top = 30.dp, bottom = 12.dp),
            )
            info.nights.chunked(6).forEachIndexed { row, week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    week.forEachIndexed { col, night ->
                        NightCell(night, isToday = row == 0 && col == 0, southern = southern, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private class MoonInfo(val rise: Long?, val set: Long?, val nextFull: Long, val nextNew: Long, val nights: List<Night>)

@Composable
private fun MoonStat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = Type.overline)
        Text(value, style = Type.value, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun NightCell(night: Night, isToday: Boolean, southern: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .then(
                if (isToday) Modifier.glass(shape, 0.3f)
                else Modifier.background(Color.White.copy(alpha = 0.035f), shape)
            )
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(night.weekday, style = Type.overline.copy(color = Color.White.copy(alpha = 0.4f)))
        Canvas(Modifier.padding(vertical = 7.dp).fillMaxWidth(0.62f).aspectRatio(1f)) {
            drawMoonDisc(
                center = center,
                radius = size.minDimension / 2,
                phase = night.phase,
                lit = Color(0xFFF4F1E8),
                dark = Color.White.copy(alpha = 0.07f),
                mirrored = southern,
                craters = false,
            )
        }
        Text(
            night.label ?: night.day.toString(),
            style = Type.label.copy(
                color = when {
                    night.label != null -> Color(0xFFFFD29A)
                    isToday -> Color.White
                    else -> Color.White.copy(alpha = 0.7f)
                },
            ),
        )
    }
}

@Composable
fun CloseButton(onClick: () -> Unit) {
    Pressable(onClick = onClick, modifier = Modifier.size(44.dp)) {
        Canvas(Modifier.size(12.dp).align(Alignment.Center)) {
            val s = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round)
            drawLine(Color.White, Offset.Zero, Offset(size.width, size.height), s.width, StrokeCap.Round)
            drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), s.width, StrokeCap.Round)
        }
    }
}
