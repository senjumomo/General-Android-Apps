package com.bestiary.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.bestiary.model.Bestiary
import com.bestiary.model.Entity
import com.bestiary.model.Look
import com.bestiary.model.Reference
import com.bestiary.model.References
import com.bestiary.render.LensedImage
import com.bestiary.render.LocalSyncRender
import com.bestiary.render.blackHoleStyle
import com.bestiary.render.bodyScale
import com.bestiary.render.drawBlackHoleGpu
import com.bestiary.render.drawBodyGpu
import com.bestiary.render.gpuPortraits
import com.bestiary.render.jetFor
import com.bestiary.render.drawLook
import com.bestiary.render.drawSprite
import kotlinx.coroutines.Dispatchers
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
import kotlin.math.sin

/*
 * The scale dive.
 *
 * Every object sits on one logarithmic spiral: its distance from the centre of the spiral is
 * proportional to its own size, and its angle grows with the log of its size. Zooming out by
 * any factor therefore looks the same as zooming out by any other: the thing you are looking at
 * shrinks and swings toward the centre, and the next larger thing swings in from the edge.
 * The camera turns with the spiral so that whatever fits the view best is always near the middle.
 */

private class ScaleItem(val name: String, val diameter: Double, val entity: Entity?, val ref: Reference?) {
    val logD = log10(diameter)
    /** Some things look larger than their size: a black hole's disc reaches well past its horizon. */
    val reach: Float = when (entity?.look) {
        Look.BlackHole, Look.Quasar -> 3.2f
        Look.DisklessBlackHole, Look.Wormhole -> 2.0f
        else -> 1f
    }
    val logReach = logD + log10(reach.toDouble())
    /** Extra turn that keeps this item clear of others its size. */
    var fan = 0.0
    val angle get() = TURN * logReach + fan
}

/** Radians the spiral turns per tenfold step in size. */
private const val TURN = 1.75
/** Distance of an object's centre from the spiral's centre, in units of its visible radius. */
private const val SPREAD = 2.5f
/** log10 of (an object's visible diameter / view width) for the object we hold in the middle. */
private const val HOLD = -0.42

private val items: List<ScaleItem> by lazy {
    val list = (Bestiary.all.filter { it.inScale }.map { ScaleItem(it.name, it.diameterM, it, null) } +
        References.ladder.map { ScaleItem(it.name, it.diameterM, null, it) })
        .sortedBy { it.logReach }
    // Things of nearly the same size would sit on top of each other; fan them out.
    var run = 0
    list.forEachIndexed { i, it ->
        run = if (i > 0 && it.logReach - list[i - 1].logReach < 0.12) run + 1 else 0
        it.fan = if (run == 0) 0.0 else (if (run % 2 == 1) 1 else -1) * 0.95 * ((run + 1) / 2)
    }
    list
}

private const val Z_MIN = -15.6
private const val Z_MAX = 27.3
private val Z_HOME = (log10(1.7) + 0.55).toFloat()

/** Where the spiral's centre sits on screen. */
private fun origin(w: Float, h: Float) = Offset(w * 0.5f, h * 0.70f)

/**
 * The camera's turn at view scale z: the object that fills the view points straight up.
 * Where several things share a size, it settles on a blend of them, leaning to [focus].
 */
private fun cameraAngle(z: Double, focus: Entity?): Double {
    val target = z + HOLD
    var sum = 0.04
    var fan = 0.0
    for (it in items) {
        val d = (it.logReach - target) / 0.1
        if (abs(d) > 4) continue
        val w = kotlin.math.exp(-d * d) * (if (focus != null && it.entity?.id == focus.id) 6.0 else 1.0)
        sum += w
        fan += w * it.fan
    }
    return -TURN * target - fan / sum - PI / 2
}

private class Placed(val item: ScaleItem, val c: Offset, val r: Float, val alpha: Float)

private fun scene(z: Double, w: Float, h: Float, focus: Entity?): List<Placed> {
    val o = origin(w, h)
    val pxPerM = w / 10.0.pow(z)
    val cam = cameraAngle(z, focus)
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

/** The object that best fills the view at scale z, preferring [focus] when it is close. */
private fun featuredAt(z: Double, focus: Entity?): ScaleItem {
    val target = z + HOLD
    focus?.let { f -> items.firstOrNull { it.entity?.id == f.id && abs(it.logReach - target) < 0.2 } }?.let { return it }
    return items.minBy { abs(it.logReach - target) }
}

@Composable
fun ScaleScreen(focus: Entity?, time: () -> Float, onBack: () -> Unit, onOpen: (Entity) -> Unit) {
    val start = focus?.let { f -> items.first { it.entity?.id == f.id }.logReach - HOLD } ?: Z_HOME.toDouble()
    val z = remember { Animatable(start.toFloat()) }
    var diving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val lensed = if (gpuPortraits) emptyMap() else rememberLensedPortraits()
    val zv = z.value.toDouble()
    val featured = featuredAt(zv, focus)

    Box(Modifier.fillMaxSize().background(Void)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        diving = false
                        scope.launch {
                            z.stop()
                            // Pinch to zoom; or drag up to go outward, down to come back in.
                            val next = z.value - log10(zoom) + pan.y / size.height * 2.6f
                            z.snapTo(next.coerceIn(Z_MIN.toFloat(), Z_MAX.toFloat()))
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { tap ->
                        scene(z.value.toDouble(), size.width.toFloat(), size.height.toFloat(), focus)
                            .filter { it.alpha > 0.3f && it.item.entity != null }
                            .sortedBy { it.r }
                            .firstOrNull { (tap - it.c).getDistance() < max(it.r * it.item.reach, 26.dp.toPx()) }
                            ?.let { onOpen(it.item.entity!!) }
                    }
                }
        ) {
            drawDive(zv, time(), measurer, featured, focus, lensed)
        }

        Column(Modifier.statusBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("WIDTH OF VIEW", style = Type.overline)
                    Text(formatLength(10.0.pow(zv)), style = Type.title)
                }
            }
            Column(Modifier.padding(top = 22.dp, start = 4.dp)) {
                val e = featured.entity
                if (e != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(e.certainty.color, CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(e.certainty.label.uppercase(), style = Type.overline.copy(color = e.certainty.color))
                    }
                    Spacer(Modifier.size(6.dp))
                }
                Text(featured.name, style = Type.display.copy(fontSize = Type.title.fontSize * 1.4f, lineHeight = Type.title.lineHeight * 1.3f))
                Text(
                    e?.let { "${it.kind} · ${formatLength(it.diameterM)} across" } ?: "${formatLength(featured.diameter)} across",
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

        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pill(if (diving) "Pause" else "Dive outward") {
                if (diving) {
                    diving = false
                    scope.launch { z.stop() }
                } else {
                    diving = true
                    scope.launch {
                        val remaining = Z_MAX - z.value
                        z.animateTo(Z_MAX.toFloat(), tween((remaining * 1600).toInt().coerceAtLeast(400), easing = LinearEasing))
                        diving = false
                    }
                }
            }
            Pill("Back to you") {
                diving = false
                scope.launch { z.animateTo(Z_HOME, tween(2200)) }
            }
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

private fun DrawScope.drawDive(z: Double, t: Float, measurer: TextMeasurer, featured: ScaleItem, focus: Entity?, lensed: Map<String, LensedImage>) {
    val w = size.width
    val h = size.height
    val o = origin(w, h)
    val cam = cameraAngle(z, focus)

    drawStarfield(z, cam, o)

    // Everything smaller than the view collapses into a faint glow at the spiral's centre.
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFBFC7FF).copy(alpha = 0.22f), Color.Transparent), center = o, radius = w * 0.09f),
        radius = w * 0.09f, center = o,
    )

    val placed = scene(z, w, h, focus)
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
            if (!rect.isEmpty) drawBlackHoleGpu(style, p.c, r / 2f, t, rect, background = false, fadeM = 14f, jet = jetFor(e), jetColor = e.accent)
            return
        }
        val reach = when (e.look) {
            Look.Pulsar, Look.Magnetar -> 4.5f
            Look.WhiteDwarf, Look.WhiteHole -> 3f
            Look.RedSupergiant, Look.QuarkStar, Look.Gravastar -> 2f
            else -> 1.6f
        }
        val rect = Rect(p.c, r * reach).intersect(screen)
        if (!rect.isEmpty && drawBodyGpu(e, p.c, r / bodyFill(e.look), t, rect, background = false, context = false)) return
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

/** In the GPU portraits, how much of its radius a look's visible body fills. */
private fun bodyFill(look: Look): Float = when (look) {
    Look.DarkHalo -> 1.3f
    Look.BoltzmannBrain -> 0.9f
    else -> 1f
}
