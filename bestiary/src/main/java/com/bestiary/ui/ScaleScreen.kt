package com.bestiary.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.bestiary.model.Art
import com.bestiary.model.Entity
import com.bestiary.model.Look
import com.bestiary.model.Reference
import com.bestiary.render.LensedImage
import com.bestiary.render.LocalSyncRender
import com.bestiary.render.blackHoleStyle
import com.bestiary.render.bodyScale
import com.bestiary.render.drawBlackHoleGpu
import com.bestiary.render.artTint
import com.bestiary.render.drawArtGpu
import com.bestiary.render.drawBodyGpu
import com.bestiary.render.gpuPortraits
import com.bestiary.render.jetFor
import com.bestiary.render.drawLook
import com.bestiary.render.drawSprite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The scale dive: see ScaleDive.kt for the spiral and its stops.
 *
 * Swipe up for the next larger object and down for the previous one: every swipe moves exactly
 * one stop, whatever its length or speed. Pinch to zoom. The ruler on the right spans every size in the dive:
 * drag along it to cross many tenfold steps at once, or tap one of its dots to fly there.
 */

private val items get() = Dive.items

/** Where the spiral's centre sits on screen. */
private fun origin(w: Float, h: Float) = Offset(w * 0.5f, h * 0.70f)

private class Placed(val item: ScaleItem, val c: Offset, val r: Float, val alpha: Float)

private fun scene(z: Double, cam: Double, w: Float, h: Float): List<Placed> {
    val o = origin(w, h)
    val pxPerM = w / 10.0.pow(z)
    return items.map {
        val r = (it.diameter / 2 * pxPerM).toFloat()
        val dist = r * it.reach * SPREAD
        val a = it.angle + cam
        val c = Offset(o.x + dist * cos(a).toFloat(), o.y + dist * sin(a).toFloat())
        val vis = r * it.reach
        val alpha = smooth(0.4f, 1.6f, vis) * (1 - smooth(0.5f * w, 1.25f * w, vis))
        Placed(it, c, r, alpha)
    }
}

// The ruler: a strip down the right edge, with the largest sizes at the top.
private fun rulerTop(h: Float) = h * 0.30f
private fun rulerBottom(h: Float) = h * 0.80f
private fun rulerY(z: Double, h: Float): Float =
    rulerBottom(h) - ((z - Dive.zMin) / (Dive.zMax - Dive.zMin)).toFloat() * (rulerBottom(h) - rulerTop(h))
private fun rulerZ(y: Float, h: Float): Double =
    Dive.zMin + ((rulerBottom(h) - y) / (rulerBottom(h) - rulerTop(h))).coerceIn(0f, 1f) * (Dive.zMax - Dive.zMin)

@Composable
fun ScaleScreen(focus: Entity?, time: () -> Float, onBack: () -> Unit, onOpen: (Entity) -> Unit) {
    val start = remember { Dive.stopOf(focus) }
    var pos by remember { mutableFloatStateOf(start.toFloat()) }
    var featuredIndex by remember { mutableIntStateOf(start) }
    var touring by remember { mutableStateOf(false) }
    var onRuler by remember { mutableStateOf(false) }
    val motion = remember { arrayOfNulls<Job>(1) }
    // The stop a swipe is gliding to, so a quick second swipe carries on from there.
    val heading = remember { intArrayOf(start) }
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val haptics = LocalHapticFeedback.current
    val lensed = if (gpuPortraits) emptyMap() else rememberLensedPortraits()

    fun stop() {
        motion[0]?.cancel()
        motion[0] = null
        touring = false
    }

    /** Glide to stop [target], starting at [velocity] stops per second. */
    fun settle(target: Int, velocity: Float = 0f) {
        stop()
        heading[0] = target
        motion[0] = scope.launch {
            animate(pos, target.toFloat(), velocity, spring(dampingRatio = 0.9f, stiffness = 70f)) { v, _ -> pos = v }
        }
    }

    fun glide(target: Int, millis: Int) {
        stop()
        motion[0] = scope.launch {
            animate(pos, target.toFloat(), animationSpec = tween(millis, easing = FastOutSlowInEasing)) { v, _ -> pos = v }
        }
    }

    /** Ease from stop to stop outward, resting on each. */
    fun tour() {
        stop()
        touring = true
        motion[0] = scope.launch {
            var i = pos.roundToInt()
            if (abs(pos - i) > 0.01f) {
                animate(pos, i.toFloat(), animationSpec = tween(500, easing = FastOutSlowInEasing)) { v, _ -> pos = v }
                delay(900)
            }
            while (i < Dive.last) {
                val dz = Dive.stopZ(i + 1) - Dive.stopZ(i)
                i++
                animate(pos, i.toFloat(), animationSpec = tween((850 + 550 * min(dz, 3.0)).toInt(), easing = FastOutSlowInEasing)) { v, _ -> pos = v }
                delay(1500)
            }
            touring = false
        }
    }

    // The header names a new object only once we are clearly nearer it, so it never flickers.
    LaunchedEffect(Unit) {
        snapshotFlow { pos }.collect { if (abs(it - featuredIndex) > 0.62f) featuredIndex = it.roundToInt().coerceIn(0, Dive.last) }
    }
    // A light tick as each object passes beneath your finger.
    LaunchedEffect(Unit) {
        snapshotFlow { pos.roundToInt() }.drop(1).collect { if (!touring) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }

    val z = Dive.zAt(pos)
    val featured = items[featuredIndex]

    Box(Modifier.fillMaxSize().background(Void)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    val stopPx = size.height * 0.2f
                    val h = size.height.toFloat()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val from = if (motion[0]?.isActive == true && !touring) heading[0] else pos.roundToInt()
                        stop()
                        val ruler = down.position.x > size.width - 52.dp.toPx() &&
                            down.position.y in rulerTop(h) - 24.dp.toPx()..rulerBottom(h) + 24.dp.toPx()
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var travel = 0f
                        var dragging = false
                        var pinching = false
                        if (ruler) {
                            onRuler = true
                            pos = Dive.sAtZ(rulerZ(down.position.y, h))
                            down.consume()
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (ruler) {
                                pos = Dive.sAtZ(rulerZ(pressed[0].position.y, h))
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            if (pressed.size >= 2) {
                                pinching = true
                                val zoom = event.calculateZoom()
                                if (zoom != 1f) pos = Dive.sAtZ(Dive.zAt(pos) - log10(zoom))
                                event.changes.forEach { it.consume() }
                            } else if (!pinching) {
                                val ch = pressed[0]
                                val dy = ch.position.y - ch.previousPosition.y
                                travel += dy
                                if (!dragging && abs(travel) > viewConfiguration.touchSlop) dragging = true
                                if (dragging) {
                                    // The view follows the finger, but one swipe only ever reaches the next stop.
                                    pos = (pos - dy / stopPx).coerceIn(max(from - 1, 0).toFloat(), min(from + 1, Dive.last).toFloat())
                                    ch.consume()
                                }
                                tracker.addPosition(ch.uptimeMillis, ch.position)
                            }
                        }
                        onRuler = false
                        when {
                            ruler || pinching -> settle(pos.roundToInt())
                            dragging -> {
                                // Any swipe, however short or long, moves exactly one stop: up for the
                                // next larger thing, down for the previous one.
                                val v = (-tracker.calculateVelocity().y / stopPx).coerceIn(-6f, 6f)
                                // A drag that ends back where it began stays put.
                                if (abs(travel) < viewConfiguration.touchSlop) settle(from) else settle(Dive.swipeTarget(from, up = travel < 0f), v)
                            }
                            else -> {
                                val w = size.width.toFloat()
                                val hit = scene(z = Dive.zAt(pos), cam = Dive.camAt(pos), w = w, h = h)
                                    .filter { it.alpha > 0.3f && it.item.entity != null }
                                    .map { it to (down.position - it.c).getDistance() / max(it.r * it.item.reach * 1.1f, 40.dp.toPx()) }
                                    .filter { it.second < 1f }
                                    .minByOrNull { it.second }
                                hit?.let { onOpen(it.first.item.entity!!) }
                            }
                        }
                    }
                }
        ) {
            drawDive(z, Dive.camAt(pos), time(), measurer, featured, lensed)
            drawRuler(z, onRuler)
        }

        Column(Modifier.statusBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("WIDTH OF VIEW", style = Type.overline)
                    Text(formatLength(10.0.pow(z)), style = Type.title)
                }
            }
            // Dims while we travel between objects; crossfades when the object changes.
            val between = abs(pos - featuredIndex) > 0.3f
            AnimatedContent(
                targetState = featured,
                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                label = "featured",
                modifier = Modifier.alpha(if (between) 0.55f else 1f),
            ) { item -> Caption(item, onOpen) }
        }

        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pill(if (touring) "Pause" else "Dive outward") {
                if (touring) stop() else tour()
            }
            Pill("Back to you") {
                val dz = abs(Dive.stopZ(Dive.home) - z)
                glide(Dive.home, (900 + 120 * dz).toInt().coerceAtMost(3200))
            }
        }
    }
}

@Composable
private fun Caption(item: ScaleItem, onOpen: (Entity) -> Unit) {
    Column(Modifier.padding(top = 22.dp, start = 4.dp)) {
        val e = item.entity
        if (e != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).background(e.certainty.color, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(e.certainty.label.uppercase(), style = Type.overline.copy(color = e.certainty.color))
            }
            Spacer(Modifier.size(6.dp))
        }
        Text(item.name, style = Type.display.copy(fontSize = Type.title.fontSize * 1.4f, lineHeight = Type.title.lineHeight * 1.3f))
        Text(
            e?.let { "${it.kind} · ${formatLength(it.diameterM)} across" } ?: "${formatLength(item.diameter)} across",
            style = Type.small.copy(color = e?.accent ?: Dim),
            modifier = Modifier.padding(top = 4.dp),
        )
        if (e != null) {
            Text(
                "Tap it to read more",
                style = Type.small.copy(color = Dim.copy(alpha = 0.7f)),
                modifier = Modifier.padding(top = 2.dp).clickable { onOpen(e) },
            )
        }
    }
}

@Composable
private fun Pill(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .glass(RoundedCornerShape(50), 0.08f)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) { Text(label, style = Type.label) }
}

/** Every size in the dive, from the proton to the universe; a dot for each object, a mark for where we are. */
private fun DrawScope.drawRuler(z: Double, active: Boolean) {
    val h = size.height
    val x = size.width - 20 * density
    val top = rulerTop(h)
    val bottom = rulerBottom(h)
    val strength = if (active) 1f else 0.6f
    drawLine(Ink.copy(alpha = 0.18f * strength), Offset(x, top), Offset(x, bottom), 1f * density)
    // A tick every tenfold step, longer every thousandfold.
    for (d in kotlin.math.ceil(Dive.zMin).toInt()..floor(Dive.zMax).toInt()) {
        val y = rulerY(d.toDouble(), h)
        val len = (if (d % 3 == 0) 6f else 3f) * density
        drawLine(Ink.copy(alpha = 0.25f * strength), Offset(x - len, y), Offset(x, y), 1f * density)
    }
    for (i in items.indices) {
        val it = items[i]
        val col = it.entity?.accent ?: Ink.copy(alpha = 0.6f)
        drawCircle(col.copy(alpha = col.alpha * 0.85f * strength), radius = (if (it.entity != null) 2.2f else 1.5f) * density, center = Offset(x + 6 * density, rulerY(Dive.stopZ(i), h)))
    }
    val y = rulerY(z, h)
    drawLine(Ink.copy(alpha = 0.9f), Offset(x - 9 * density, y), Offset(x + 2 * density, y), 2f * density)
    drawCircle(Ink.copy(alpha = 0.9f), radius = (if (active) 5f else 3.5f) * density, center = Offset(x + 6 * density, y), style = Stroke(1.4f * density))
}

/** Ray-traced portraits of the black holes, built once in the background. */
@Composable
private fun rememberLensedPortraits(): SnapshotStateMap<String, LensedImage> {
    val sync = LocalSyncRender.current
    val wanted = remember { items.mapNotNull { it.entity }.mapNotNull { e -> blackHoleStyle(e)?.let { e.id to it.copy(viewHalf = 14.0, vignette = true) } } }
    val map = remember {
        mutableStateMapOf<String, LensedImage>().apply { if (sync) wanted.forEach { (id, s) -> put(id, LensedImage(240, s)) } }
    }
    LaunchedEffect(Unit) {
        for ((id, s) in wanted) if (id !in map) map[id] = withContext(Dispatchers.Default) { LensedImage(240, s) }
    }
    return map
}

private fun DrawScope.drawDive(z: Double, cam: Double, t: Float, measurer: TextMeasurer, featured: ScaleItem, lensed: Map<String, LensedImage>) {
    val w = size.width
    val h = size.height
    val o = origin(w, h)

    drawStarfield(z, cam, o)

    // Everything smaller than the view collapses into a faint glow at the spiral's centre.
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFBFC7FF).copy(alpha = 0.22f), Color.Transparent), center = o, radius = w * 0.09f),
        radius = w * 0.09f, center = o,
    )

    val placed = scene(z, cam, w, h)
    for (p in placed.sortedByDescending { it.r * it.item.reach }) {
        val vis = p.r * p.item.reach
        if (p.alpha < 0.01f) continue
        if (p.c.x + vis * 2 < 0 || p.c.x - vis * 2 > w || p.c.y + vis * 2 < 0 || p.c.y - vis * 2 > h) continue
        val e = p.item.entity
        when {
            vis < 2.5f * density -> {
                // Too small to draw: a point of light.
                val col = e?.accent ?: Ink
                drawCircle(col.copy(alpha = 0.9f * p.alpha), radius = max(0.8f, vis) * 1.2f, center = p.c)
            }
            e != null -> faded(p.alpha) { drawEntity(e, p, t, lensed[e.id]) }
            else -> drawReference(p.item.ref!!, p.c, p.r, p.alpha, t)
        }
    }

    // Names beneath everything big enough to see, except the one the header already names.
    val taken = ArrayList<Rect>()
    for (p in placed.sortedByDescending { it.r * it.item.reach }) {
        val vis = p.r * p.item.reach
        if (p.item === featured || p.alpha < 0.4f || vis < 9 * density || vis > w * 0.45f) continue
        val e = p.item.entity
        val col = (e?.accent ?: Dim).copy(alpha = p.alpha)
        val name = measurer.measure(p.item.name, Type.small.copy(color = col))
        val sizeText = measurer.measure(formatLength(p.item.diameter), Type.small.copy(color = Dim.copy(alpha = 0.7f * p.alpha), fontSize = Type.small.fontSize * 0.88f))
        val bw = max(name.size.width, sizeText.size.width).toFloat()
        val top = p.c.y + p.r * min(p.item.reach, 1.4f) + 8 * density
        val box = Rect(p.c.x - bw / 2, top, p.c.x + bw / 2, top + name.size.height + sizeText.size.height)
        if (box.left < 6 * density || box.right > w - 6 * density || box.bottom > h * 0.86f || box.top < h * 0.22f) continue
        if (taken.any { it.overlaps(box.inflate(6 * density)) }) continue
        taken += box
        drawText(name, topLeft = Offset(p.c.x - name.size.width / 2f, top))
        drawText(sizeText, topLeft = Offset(p.c.x - sizeText.size.width / 2f, top + name.size.height))
    }

    // Keep the header readable whatever drifts beneath it.
    drawRect(
        Brush.verticalGradient(0f to Void.copy(alpha = 0.92f), 0.6f to Void.copy(alpha = 0.6f), 1f to Color.Transparent, endY = h * 0.27f),
        size = androidx.compose.ui.geometry.Size(w, h * 0.27f),
    )
    drawScaleBar(z, measurer)
}

/** Draws [block] at [alpha] opacity; the portraits themselves always paint fully opaque. */
private inline fun DrawScope.faded(alpha: Float, block: DrawScope.() -> Unit) {
    if (alpha >= 0.98f) return block()
    drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint().apply { this.alpha = alpha }) }
    block()
    drawIntoCanvas { it.restore() }
}

private fun DrawScope.drawEntity(e: Entity, p: Placed, t: Float, lensed: LensedImage?) {
    val r = p.r
    if (gpuPortraits && r >= 5 * density) {
        val screen = Rect(Offset.Zero, size)
        val style = blackHoleStyle(e)
        if (style != null) {
            // The horizon (radius 2 M) is r pixels; fade out by 14 M.
            val rect = Rect(p.c, r * 7f).intersect(screen)
            if (!rect.isEmpty) drawBlackHoleGpu(style, p.c, r / 2f, t, rect, background = false, fadeM = 14f, jet = jetFor(e), jetColor = e.accent, localSky = true)
            return
        }
        // Room for each look's glow; the shader fades to nothing before the rectangle's edge.
        val reach = when (e.look) {
            Look.Pulsar, Look.Magnetar -> 4.5f
            Look.WhiteDwarf, Look.WhiteHole -> 3.2f
            else -> 2.4f
        }
        val fill = bodyFill(e.look)
        val rect = Rect(p.c, r * reach).intersect(screen)
        if (!rect.isEmpty && drawBodyGpu(e, p.c, r / fill, t, rect, background = false, context = false, edge = reach * fill, localSky = bendsLight(e.look))) return
    }
    when (e.look) {
        Look.BlackHole, Look.Quasar, Look.DisklessBlackHole, Look.Wormhole -> {
            if (lensed == null) {
                drawSprite(e, p.c, r, t)
                return
            }
            // The portrait spans ±14 M and fades out at its edge; the horizon radius is 2 M.
            val half = r * 7f
            lensed.render(t)
            drawImage(
                lensed.bitmap.asImageBitmap(),
                dstOffset = IntOffset((p.c.x - half).toInt(), (p.c.y - half).toInt()),
                dstSize = IntSize((2 * half).toInt(), (2 * half).toInt()),
                filterQuality = FilterQuality.Low,
            )
        }
        // Portraits that keep to themselves are drawn in full once they are big enough to see.
        Look.RedSupergiant, Look.DysonSphere, Look.DarkHalo, Look.RoguePlanet, Look.IcePlanet, Look.QuarkStar,
        Look.BosonStar, Look.Gravastar, Look.FalseVacuum, Look.PlanckStar, Look.WhiteHole ->
            if (r < 10 * density) drawSprite(e, p.c, r, t) else drawLook(e, t, r / bodyScale(e.look), p.c)
        // Neutron stars: the full portraits' field lines would sprawl over everything nearby.
        Look.Pulsar, Look.Magnetar -> {
            val spin = t * (if (e.look == Look.Pulsar) 2.2f else 0.6f)
            for (k in 0..1) {
                val a = spin + k * PI.toFloat()
                val tip = p.c + Offset(cos(a), sin(a) * 0.45f) * (r * 3.2f)
                drawLine(
                    Brush.linearGradient(listOf(e.accent.copy(alpha = 0.55f), Color.Transparent), start = p.c, end = tip),
                    p.c, tip, strokeWidth = r * 0.5f,
                )
            }
            drawSprite(e, p.c, r, t)
        }
        else -> drawSprite(e, p.c, r, t)
    }
}

/** Stars at every scale: each decade has its own layer, which swells into view and fades as it passes. */
private fun DrawScope.drawStarfield(z: Double, cam: Double, o: Offset) {
    val w = size.width
    val base = floor(z).toInt()
    for (d in base - 1..base + 2) {
        val f = 10.0.pow(d - z).toFloat() // this layer's zoom: grows as you dive in, shrinks as you dive out
        val fade = 1f - abs(log10(f) - 0.3f) / 1.4f
        if (fade <= 0f) continue
        var seed = d * 7919 + 17
        fun next(): Float {
            seed = seed * 1103515245 + 12345
            return ((seed ushr 8) and 0xFFFF) / 65535f
        }
        rotate(Math.toDegrees(cam + d * 0.7).toFloat(), o) {
            repeat(70) {
                val x = (next() * 2 - 1) * w * 1.6f * f
                val y = (next() * 2 - 1) * w * 1.6f * f
                val b = next()
                drawCircle(Color.White.copy(alpha = fade * (0.12f + 0.5f * b * b)), radius = (0.5f + b) * density * 0.7f, center = Offset(o.x + x, o.y + y))
            }
        }
    }
}

private fun DrawScope.drawReference(ref: Reference, c: Offset, r: Float, alpha: Float, t: Float) {
    if (gpuPortraits && ref.art != Art.Orbit) {
        faded(alpha) { drawArtGpu(ref.art, c, r, t) }
        return
    }
    val line = Ink.copy(alpha = 0.5f * alpha)
    val stroke = 1.dp.toPx()
    when (ref.name) {
        "Earth" -> {
            drawCircle(Brush.radialGradient(listOf(Color(0xFF6FB6FF).copy(alpha = 0.35f * alpha), Color.Transparent), center = c, radius = r * 1.25f), radius = r * 1.25f, center = c)
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFBFE4FF), Color(0xFF2F7BD0), Color(0xFF0B2B55), Color(0xFF040A18)), center = c - Offset(r * 0.45f, r * 0.4f), radius = r * 1.9f),
                radius = r, center = c, alpha = alpha,
            )
        }
        "Jupiter" -> drawCircle(
            Brush.verticalGradient(
                listOf(Color(0xFFE8D2B0), Color(0xFFC49A6C), Color(0xFFE9D9BE), Color(0xFFB0805A), Color(0xFFE2C9A4), Color(0xFFC9A27A)),
                startY = c.y - r, endY = c.y + r,
            ),
            radius = r, center = c, alpha = alpha,
        )
        "The Sun" -> {
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFD27A).copy(alpha = 0.45f * alpha), Color.Transparent), center = c, radius = r * 2.2f), radius = r * 2.2f, center = c)
            drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFFFE08A), Color(0xFFFF9A2E)), center = c, radius = r), radius = r, center = c, alpha = alpha)
        }
        "A person" -> {
            val s = r * 2
            val ink = Ink.copy(alpha = 0.9f * alpha)
            val sw = max(1f, s * 0.045f)
            drawCircle(ink, radius = s * 0.07f, center = Offset(c.x, c.y - r + s * 0.08f))
            drawLine(ink, Offset(c.x, c.y - r + s * 0.16f), Offset(c.x, c.y + r * 0.15f), sw)
            drawLine(ink, Offset(c.x, c.y + r * 0.15f), Offset(c.x - s * 0.1f, c.y + r), sw)
            drawLine(ink, Offset(c.x, c.y + r * 0.15f), Offset(c.x + s * 0.1f, c.y + r), sw)
            drawLine(ink, Offset(c.x - s * 0.14f, c.y - r * 0.38f), Offset(c.x + s * 0.14f, c.y - r * 0.38f), sw)
        }
        "The Moon" -> drawCircle(
            Brush.radialGradient(listOf(Color(0xFFF2F0EA), Color(0xFFA9A69E), Color(0xFF3C3B38)), center = c - Offset(r * 0.4f, r * 0.35f), radius = r * 1.8f),
            radius = r, center = c, alpha = alpha,
        )
        "Mount Everest" -> {
            val ink = Ink.copy(alpha = 0.6f * alpha)
            val sw = max(1f, r * 0.025f)
            val peak = Offset(c.x + r * 0.1f, c.y - r * 0.55f)
            drawLine(ink, Offset(c.x - r, c.y + r * 0.45f), Offset(c.x - r * 0.35f, c.y - r * 0.1f), sw)
            drawLine(ink, Offset(c.x - r * 0.35f, c.y - r * 0.1f), peak, sw)
            drawLine(ink, peak, Offset(c.x + r, c.y + r * 0.45f), sw)
            drawLine(Color.White.copy(alpha = 0.8f * alpha), Offset(peak.x - r * 0.14f, peak.y + r * 0.16f), peak, sw * 1.6f)
            drawLine(Color.White.copy(alpha = 0.8f * alpha), peak, Offset(peak.x + r * 0.16f, peak.y + r * 0.14f), sw * 1.6f)
        }
        "A blue whale" -> {
            val ink = Color(0xFF7FA6D9).copy(alpha = 0.8f * alpha)
            drawOval(ink, topLeft = Offset(c.x - r, c.y - r * 0.16f), size = androidx.compose.ui.geometry.Size(r * 1.7f, r * 0.34f))
            val tail = Offset(c.x + r * 0.68f, c.y)
            drawLine(ink, tail, Offset(c.x + r, c.y - r * 0.16f), max(1f, r * 0.06f))
            drawLine(ink, tail, Offset(c.x + r, c.y + r * 0.12f), max(1f, r * 0.06f))
        }
        "The Eiffel Tower" -> {
            val ink = Ink.copy(alpha = 0.6f * alpha)
            val sw = max(1f, r * 0.03f)
            val top = Offset(c.x, c.y - r)
            drawLine(ink, top, Offset(c.x - r * 0.38f, c.y + r), sw)
            drawLine(ink, top, Offset(c.x + r * 0.38f, c.y + r), sw)
            drawLine(ink, Offset(c.x - r * 0.12f, c.y - r * 0.05f), Offset(c.x + r * 0.12f, c.y - r * 0.05f), sw)
            drawLine(ink, Offset(c.x - r * 0.25f, c.y + r * 0.45f), Offset(c.x + r * 0.25f, c.y + r * 0.45f), sw)
        }
        "A hydrogen atom" -> {
            drawCircle(Brush.radialGradient(listOf(Color(0xFF9CC7FF).copy(alpha = 0.35f * alpha), Color.Transparent), center = c, radius = r), radius = r, center = c)
            drawCircle(Color(0xFFFFB38A).copy(alpha = alpha), radius = max(1f, r * 0.03f), center = c)
            val a = t * 1.7f
            drawCircle(Color(0xFF9CC7FF).copy(alpha = alpha), radius = max(1.2f, r * 0.04f), center = c + Offset(cos(a) * r * 0.55f, sin(a) * r * 0.55f))
        }
        "A proton" -> {
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFF9FC0).copy(alpha = 0.3f * alpha), Color.Transparent), center = c, radius = r), radius = r, center = c)
            val cols = listOf(Color(0xFFFF6B6B), Color(0xFF6BFFB0), Color(0xFF6BA8FF))
            for (i in 0..2) {
                val a = t * 0.9f + i * 2.094f
                drawCircle(cols[i].copy(alpha = alpha), radius = r * 0.16f, center = c + Offset(cos(a) * r * 0.42f, sin(a) * r * 0.42f))
            }
        }
        "A football" -> {
            drawCircle(Color(0xFFEDEAF5).copy(alpha = 0.9f * alpha), radius = r, center = c)
            drawCircle(Color(0xFF1A1A22).copy(alpha = alpha), radius = r * 0.3f, center = c)
        }
        "The Milky Way's disc" -> drawGalaxy(c, r, alpha, t, Color(0xFFFFE6C0))
        "The Local Group" -> {
            drawCircle(line, radius = r, center = c, style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))))
            drawGalaxy(c + Offset(-r * 0.3f, r * 0.1f), r * 0.05f, alpha, t, Color(0xFFFFE6C0))
            drawGalaxy(c + Offset(r * 0.35f, -r * 0.15f), r * 0.06f, alpha, t, Color(0xFFCFE0FF))
        }
        "The observable universe" -> drawCircle(
            Brush.radialGradient(
                0f to Color.Transparent, 0.82f to Color(0xFF3A1F5A).copy(alpha = 0.25f * alpha),
                0.97f to Color(0xFFFF9A5A).copy(alpha = 0.55f * alpha), 1f to Color.Transparent,
                center = c, radius = r,
            ),
            radius = r, center = c,
        )
        else -> {
            if (ref.isOrbit) {
                // An orbit around a small sun, with its planet partway round.
                drawCircle(line, radius = r, center = c, style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))))
                drawCircle(Color(0xFFFFD27A).copy(alpha = alpha), radius = 2.2f * density, center = c)
                val a = t * 0.05f + log10(ref.diameterM).toFloat()
                drawCircle(Ink.copy(alpha = alpha), radius = 1.8f * density, center = c + Offset(cos(a) * r, sin(a) * r))
            } else if (ref.art != Art.Orbit) {
                // Without the GPU portraits (before Android 13): a soft disc in the thing's colour.
                val tint = artTint(ref.art)
                drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.9f * alpha), tint.copy(alpha = 0.25f * alpha), Color.Transparent), center = c, radius = r), radius = r, center = c)
            } else {
                drawCircle(line, radius = r, center = c, style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
                drawCircle(Ink.copy(alpha = 0.04f * alpha), radius = r, center = c)
            }
        }
    }
}

private fun DrawScope.drawGalaxy(c: Offset, r: Float, alpha: Float, t: Float, tint: Color) {
    drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.5f * alpha), tint.copy(alpha = 0.08f * alpha), Color.Transparent), center = c, radius = r), radius = r, center = c)
    if (r < 6 * density) return
    val spin = t * 0.02f
    for (arm in 0..1) {
        for (i in 0 until 90) {
            val f = i / 90f
            val a = spin + arm * PI.toFloat() + f * 7f
            val rr = r * (0.08f + 0.9f * f)
            val jitter = sin(i * 12.9898f + arm * 78.233f) * r * 0.04f
            val p = c + Offset(cos(a) * rr + jitter, sin(a) * rr * 0.92f - jitter)
            drawCircle(Color(0xFFDCE6FF).copy(alpha = alpha * (0.55f - 0.45f * f)), radius = max(0.8f, r * 0.012f), center = p)
        }
    }
    drawCircle(Color(0xFFFFF0D8).copy(alpha = alpha), radius = r * 0.06f, center = c)
}

/** A map-style scale bar: a round length, drawn to scale. */
private fun DrawScope.drawScaleBar(z: Double, measurer: TextMeasurer) {
    val w = size.width
    val pxPerM = w / 10.0.pow(z)
    val target = w * 0.3 / pxPerM
    val mag = 10.0.pow(floor(log10(target)))
    val len = listOf(1.0, 2.0, 5.0).map { it * mag }.last { it <= target * 1.4 }
    val px = (len * pxPerM).toFloat()
    val y = size.height * 0.845f
    val x0 = 22 * density
    val col = Ink.copy(alpha = 0.55f)
    drawLine(col, Offset(x0, y), Offset(x0 + px, y), 1.2f * density)
    drawLine(col, Offset(x0, y - 4 * density), Offset(x0, y + 4 * density), 1.2f * density)
    drawLine(col, Offset(x0 + px, y - 4 * density), Offset(x0 + px, y + 4 * density), 1.2f * density)
    val text = measurer.measure(formatLength(len), Type.small.copy(color = Dim))
    drawText(text, topLeft = Offset(x0, y - text.size.height - 6 * density))
}

private fun smooth(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}


/** Looks whose portraits bend the light behind them: in the dive they bring a patch of stars to bend. */
private fun bendsLight(look: Look): Boolean = when (look) {
    Look.DarkHalo, Look.BosonStar, Look.Gravastar, Look.PrimordialBlackHole, Look.CosmicString,
    Look.FalseVacuum, Look.QuarkStar, Look.PlanckStar, Look.Kilonova, Look.WarpBubble -> true
    else -> false
}

/** In the GPU portraits, how much of its radius a look's visible body fills. */
private fun bodyFill(look: Look): Float = when (look) {
    Look.DarkHalo -> 1.3f
    Look.BoltzmannBrain -> 0.9f
    else -> 1f
}
