package com.lumen.sky.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lumen.sky.astro.Astro
import com.lumen.sky.model.Place
import com.lumen.sky.model.SkyState
import com.lumen.sky.sky.SkyCanvas
import com.lumen.sky.sky.SkyPalette
import com.lumen.sky.sky.SkyScene
import com.lumen.sky.sky.drawMoonDisc
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

enum class Overlay { None, Moon, Places }

private const val HOUR = 3_600_000L

fun sceneFor(state: SkyState, parallax: Float = 0f): SkyScene {
    val noonBearing = Astro.sunPosition(state.sunDay.solarNoon, state.place.lat, state.place.lon).azimuth
    val facing = if (cos(noonBearing) > 0) 0.0 else PI
    return SkyScene(
        sunBearing = state.sun.azimuth,
        sunAltitude = state.sun.altitude,
        moonBearing = state.moon.azimuth,
        moonAltitude = state.moon.altitude,
        moonPhase = state.moonLight.phase,
        moonFraction = state.moonLight.fraction,
        siderealDeg = Astro.localSiderealDeg(state.epochMs, state.place.lon),
        facing = facing,
        southernHemisphere = state.place.lat < 0,
        colors = SkyPalette.forAltitude(state.sun.altitudeDeg),
        parallax = parallax,
    )
}

/**
 * @param now supplies the real time; tests pin it.
 * @param animated drives twinkles, clouds and entrance motion; off for still captures.
 */
@Composable
fun LumenApp(
    place: Place,
    devicePlace: Place?,
    onPlaceChosen: (Place) -> Unit,
    onRequestLocation: () -> Unit,
    now: () -> Long = System::currentTimeMillis,
    animated: Boolean = true,
    initialOverlay: Overlay = Overlay.None,
    initialOffsetMs: Long = 0L,
) {
    var nowMs by remember { mutableLongStateOf(now()) }
    val offset = remember { Animatable(initialOffsetMs.toFloat()) }
    var overlay by remember { mutableStateOf(initialOverlay) }
    var scrubbing by remember { mutableStateOf(false) }
    var hasTravelled by remember { mutableStateOf(initialOffsetMs != 0L) }
    val timeSec = remember { mutableFloatStateOf(37f) }
    val entrance = remember { Animatable(if (animated) 0f else 1f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    if (animated) {
        LaunchedEffect(Unit) {
            while (true) {
                nowMs = now()
                delay(1000)
            }
        }
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) {
                withFrameNanos { timeSec.floatValue = 37f + (it - start) / 1e9f }
            }
        }
        LaunchedEffect(Unit) { entrance.animateTo(1f, tween(1600, easing = FastOutSlowInEasing)) }
    }

    val epoch = nowMs + offset.value.toLong()
    val state = remember(place, epoch / 5_000) { SkyState(place, epoch) }
    val parallax = (offset.value / (12f * HOUR)).coerceIn(-1f, 1f)
    val scene = sceneFor(state, parallax)

    // A soft tick whenever travelling through time crosses into a new part of the day.
    LaunchedEffect(state.phase) {
        if (scrubbing) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun backToNow() {
        scope.launch {
            offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 40f))
        }
    }

    BackHandler(enabled = overlay != Overlay.None) { overlay = Overlay.None }

    val dim by animateFloatAsState(if (overlay != Overlay.None) 1f else 0f, tween(450), label = "dim")
    Box(Modifier.fillMaxSize().background(Color(0xFF05060E))) {
      Box(
          Modifier
              .fillMaxSize()
              .then(if (dim > 0f) Modifier.blur((dim * 22).dp) else Modifier)
              .graphicsLayer { alpha = 1f - dim * 0.45f }
      ) {
        SkyCanvas(
            scene = scene,
            timeSec = { timeSec.floatValue },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = entrance.value }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { scrubbing = true; hasTravelled = true },
                        onDragEnd = { scrubbing = false },
                        onDragCancel = { scrubbing = false },
                    ) { change, dx ->
                        change.consume()
                        val ms = dx / size.width * 12f * HOUR
                        scope.launch { offset.snapTo((offset.value + ms).coerceIn(-48f * HOUR, 48f * HOUR)) }
                    }
                },
        )

        Hero(
            state = state,
            showHint = !hasTravelled,
            entrance = entrance.value,
            onPlaces = { overlay = Overlay.Places },
            onMoon = { overlay = Overlay.Moon },
        )

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .graphicsLayer {
                    alpha = entrance.value
                    translationY = (1f - entrance.value) * 80.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(
                visible = abs(offset.value) > 60_000f,
                enter = fadeIn() + scaleIn(initialScale = 0.9f),
                exit = fadeOut() + scaleOut(targetScale = 0.9f),
            ) {
                TravelPill(offsetMs = offset.value.toLong(), onClick = ::backToNow)
            }
            Spacer(Modifier.height(10.dp))
            BottomPanel(
                state = state,
                onScrub = { ms ->
                    scrubbing = true
                    hasTravelled = true
                    scope.launch { offset.snapTo((ms - nowMs).toFloat()) }
                },
                onScrubEnd = { scrubbing = false },
            )
        }

      }

        AnimatedVisibility(
            visible = overlay == Overlay.Moon,
            enter = fadeIn(tween(400)) + slideInVertically(tween(500, easing = FastOutSlowInEasing)) { it / 6 },
            exit = fadeOut(tween(300)) + slideOutVertically(tween(300)) { it / 6 },
        ) {
            MoonScreen(state = state, onClose = { overlay = Overlay.None })
        }
        AnimatedVisibility(
            visible = overlay == Overlay.Places,
            enter = fadeIn(tween(300)) + slideInVertically(tween(450, easing = FastOutSlowInEasing)) { it / 3 },
            exit = fadeOut(tween(250)) + slideOutVertically(tween(300)) { it / 3 },
        ) {
            PlacesScreen(
                current = place,
                devicePlace = devicePlace,
                nowMs = nowMs,
                onChoose = {
                    onPlaceChosen(it)
                    overlay = Overlay.None
                    scope.launch { offset.snapTo(0f) }
                },
                onUseLocation = onRequestLocation,
                onClose = { overlay = Overlay.None },
            )
        }
    }
}

private val dateFmt = DateTimeFormatter.ofPattern("EEEE · d MMMM", Locale.getDefault())

@Composable
private fun Hero(
    state: SkyState,
    showHint: Boolean,
    entrance: Float,
    onPlaces: () -> Unit,
    onMoon: () -> Unit,
) {
    val local = Instant.ofEpochMilli(state.epochMs).atZone(state.zone)
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 22.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Pressable(onClick = onPlaces) {
                Row(
                    Modifier.padding(start = 14.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LocationGlyph(Modifier.size(14.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(state.place.name, style = Type.label)
                    Spacer(Modifier.width(6.dp))
                    Chevron(Modifier.size(width = 9.dp, height = 6.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            Pressable(onClick = onMoon, modifier = Modifier.size(44.dp)) {
                Canvas(Modifier.size(20.dp).align(Alignment.Center)) {
                    drawMoonDisc(
                        center = center,
                        radius = size.minDimension / 2,
                        phase = state.moonLight.phase,
                        lit = Color(0xFFF4F1E8),
                        dark = Color.White.copy(alpha = 0.12f),
                        mirrored = state.place.lat < 0,
                        craters = false,
                    )
                }
            }
        }

        Column(
            Modifier
                .padding(top = 34.dp)
                .graphicsLayer {
                    alpha = entrance
                    translationY = (1f - entrance) * 24.dp.toPx()
                }
        ) {
            Text(local.format(dateFmt).uppercase(), style = Type.overline.copy(color = Color.White.copy(alpha = 0.75f)))
            Text(
                SkyState.formatTime(state.epochMs, state.place),
                style = Type.clock,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(state.phase.title, style = Type.phase, modifier = Modifier.padding(top = 0.dp))
            Text(
                state.phase.line,
                style = Type.body,
                modifier = Modifier.padding(top = 6.dp),
            )
            AnimatedVisibility(visible = showHint, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    "Swipe across the sky to travel through the day",
                    style = Type.body.copy(fontSize = Type.label.fontSize, color = Color.White.copy(alpha = 0.55f)),
                    modifier = Modifier.padding(top = 18.dp),
                )
            }
        }
    }
}

@Composable
private fun TravelPill(offsetMs: Long, onClick: () -> Unit) {
    val sign = if (offsetMs >= 0) "+" else "−"
    Pressable(onClick = onClick, tint = 0.32f) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(12.dp)) {
                drawArc(
                    Color.White, startAngle = -60f, sweepAngle = 290f, useCenter = false,
                    style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round),
                )
                val tip = Offset(center.x + size.width / 2 * 0.5f, center.y - size.height / 2 * 0.866f)
                drawCircle(Color.White, radius = 1.6.dp.toPx(), center = tip)
            }
            Spacer(Modifier.width(8.dp))
            Text("Back to now", style = Type.label)
            Spacer(Modifier.width(10.dp))
            Text(
                "$sign${SkyState.formatDuration(offsetMs)}",
                style = Type.label.copy(color = Color.White.copy(alpha = 0.6f)),
            )
        }
    }
}

@Composable
private fun BottomPanel(state: SkyState, onScrub: (Long) -> Unit, onScrubEnd: () -> Unit) {
    val day = state.sunDay
    val next = state.nextEvent
    Column(
        Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(30.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        day.alwaysUp -> "MIDNIGHT SUN"
                        day.alwaysDown -> "POLAR NIGHT"
                        else -> "NEXT"
                    },
                    style = Type.overline,
                )
                Text(
                    next?.let { "${it.label} in ${SkyState.formatDuration(it.epochMs - state.epochMs)}" }
                        ?: if (day.alwaysUp) "The sun will not set today" else "The sun stays below the horizon",
                    style = Type.title,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            next?.let {
                Text(SkyState.formatTime(it.epochMs, state.place), style = Type.value.copy(color = Color.White.copy(alpha = 0.7f)))
            }
        }
        Spacer(Modifier.height(10.dp))
        DayArc(
            place = state.place,
            date = state.date,
            dayStartMs = day.dayStartMs,
            dayEndMs = day.dayEndMs,
            currentMs = state.epochMs,
            onScrub = onScrub,
            onScrubEnd = onScrubEnd,
            modifier = Modifier.fillMaxWidth().height(104.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("00", "06", "12", "18", "24").forEach {
                Text(it, style = Type.overline.copy(color = Color.White.copy(alpha = 0.38f), letterSpacing = Type.overline.letterSpacing))
            }
        }
        Box(
            Modifier
                .padding(vertical = 14.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.08f))
        )
        Row(Modifier.fillMaxWidth()) {
            Stat("SUNRISE", SkyState.formatTime(day.sunrise, state.place), Modifier.weight(1f))
            Stat("SUNSET", SkyState.formatTime(day.sunset, state.place), Modifier.weight(1f))
            Stat("DAYLIGHT", SkyState.formatShortDuration(day.dayLengthMs), Modifier.weight(1.15f))
            Stat("MOON", "${(state.moonLight.fraction * 100).toInt()}%", Modifier.weight(0.85f), TextAlign.End)
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, align: TextAlign = TextAlign.Start) {
    Column(modifier, horizontalAlignment = if (align == TextAlign.End) Alignment.End else Alignment.Start) {
        Text(label, style = Type.overline)
        Text(value, style = Type.value, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun LocationGlyph(modifier: Modifier = Modifier, color: Color = Color(0xFFFFD29A)) {
    Canvas(modifier) {
        drawCircle(color.copy(alpha = 0.25f), radius = size.minDimension / 2)
        drawCircle(color, radius = size.minDimension / 4.2f)
    }
}

@Composable
private fun Chevron(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, 0f); lineTo(size.width / 2, size.height); lineTo(size.width, 0f)
        }
        drawPath(p, Color.White.copy(alpha = 0.7f), style = s)
    }
}
