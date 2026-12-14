package com.bestiary.render

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.bestiary.model.Entity
import com.bestiary.model.Look
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()

/** Lensing styles for the entities drawn by the ray tracer. */
fun blackHoleStyle(e: Entity): BlackHoleStyle? = when (e.id) {
    "sgra" -> BlackHoleStyle(inclinationDeg = 80.0, diskOuter = 16.0, viewHalf = 21.0)
    "cygx1" -> BlackHoleStyle(
        inclinationDeg = 68.0, diskOuter = 13.0, viewHalf = 18.0,
        hot = Color(0xFFF4F7FF), warm = Color(0xFFFFB878), cool = Color(0xFF7A2410), spin = 14f,
    )
    "m87" -> BlackHoleStyle(
        inclinationDeg = 17.0, diskOuter = 12.0, viewHalf = 19.0,
        hot = Color(0xFFFFF0C8), warm = Color(0xFFFF9A2E), cool = Color(0xFF6E1A06),
    )
    "ton618" -> BlackHoleStyle(
        inclinationDeg = 62.0, diskOuter = 20.0, viewHalf = 25.0,
        hot = Color(0xFFF3F7FF), warm = Color(0xFF8EAEFF), cool = Color(0xFF1E2A8C), spin = 9f,
    )
    "3c273" -> BlackHoleStyle(
        inclinationDeg = 48.0, diskOuter = 17.0, viewHalf = 22.0,
        hot = Color(0xFFFBF2FF), warm = Color(0xFFB79CFF), cool = Color(0xFF3B1680), spin = 10f,
    )
    "omegacen" -> BlackHoleStyle(hasDisk = false, viewHalf = 30.0, backdrop = Backdrop.Cluster)
    "wormhole" -> BlackHoleStyle(hasDisk = false, viewHalf = 17.0, wormhole = true)
    "gaiabh3" -> BlackHoleStyle(hasDisk = false, viewHalf = 16.0, companion = floatArrayOf(6.2f, 2.6f, 0.8f))
    "phoenixa" -> BlackHoleStyle(
        inclinationDeg = 74.0, diskOuter = 19.0, viewHalf = 24.0,
        hot = Color(0xFFFFF6E2), warm = Color(0xFFFFC27A), cool = Color(0xFF7A2A0C), spin = 8f,
    )
    else -> null
}

/**
 * A living portrait of [entity]. [resolution] sets the ray tracer's pixel grid for
 * black holes; everything else is vector-drawn and animated by [time] (seconds).
 */
@Composable
fun Specimen(entity: Entity, time: () -> Float, modifier: Modifier = Modifier, resolution: Int = 360) {
    val style = blackHoleStyle(entity)
    if (gpuPortraits) {
        // Drawn per pixel on the GPU, at full screen resolution, every frame.
        Box(modifier) {
            Canvas(Modifier.fillMaxSize()) {
                val t = time()
                if (style != null) {
                    drawBlackHoleGpu(style, center, size.minDimension / 2f / style.viewHalf.toFloat(), t, jet = jetFor(entity), jetColor = entity.accent)
                } else {
                    drawBodyGpu(entity, center, size.minDimension * 0.24f * bodyScale(entity.look), t)
                }
            }
            if (style?.hasDisk == true) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        Brush.radialGradient(
                            0f to Color.Transparent, 0.3f to style.warm.copy(alpha = 0.1f), 0.6f to style.warm.copy(alpha = 0.03f), 1f to Color.Transparent,
                            center = center, radius = size.minDimension * 0.62f,
                        ),
                        radius = size.minDimension * 0.62f, center = center, blendMode = BlendMode.Plus,
                    )
                }
            }
        }
        return
    }
    Box(modifier) {
        if (style != null) {
            LensedBlackHole(style, resolution, time, Modifier.fillMaxSize())
            if (style.hasDisk) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        Brush.radialGradient(
                            0f to Color.Transparent, 0.28f to style.warm.copy(alpha = 0.16f), 0.6f to style.warm.copy(alpha = 0.05f), 1f to Color.Transparent,
                            center = center, radius = size.minDimension * 0.62f,
                        ),
                        radius = size.minDimension * 0.62f, center = center, blendMode = BlendMode.Plus,
                    )
                }
            }
            if (entity.look == Look.Quasar) {
                Canvas(Modifier.fillMaxSize()) { drawJets(entity.accent, time(), entity.id == "m87") }
            }
        } else {
            Canvas(Modifier.fillMaxSize()) {
                drawBackdropStars(entity.look != Look.CosmicString)
                drawLook(entity, time(), size.minDimension * 0.24f)
            }
        }
    }
}

// ── Shared pieces ───────────────────────────────────────────

private class StarPoint(val x: Float, val y: Float, val size: Float, val bright: Float, val tw: Float)

private val backdrop: List<StarPoint> by lazy {
    val rnd = Random(3)
    List(260) {
        val b = rnd.nextFloat().let { it * it * it }
        StarPoint(rnd.nextFloat(), rnd.nextFloat(), 0.5f + b * 1.6f, 0.18f + b * 0.8f, rnd.nextFloat() * TAU)
    }
}

private fun DrawScope.drawBackdropStars(withVoid: Boolean = true) {
    if (withVoid) {
        drawRect(
            Brush.radialGradient(
                listOf(Color(0xFF0B0C1E), Color(0xFF030308)),
                center = center, radius = size.maxDimension * 0.75f,
            )
        )
    }
    for (s in backdrop) {
        drawCircle(
            Color.White.copy(alpha = s.bright * 0.8f),
            radius = s.size * density * 0.5f,
            center = Offset(s.x * size.width, s.y * size.height),
        )
    }
}

private fun DrawScope.glow(c: Offset, radius: Float, color: Color, alpha: Float, falloff: Float = 0.35f) {
    if (radius <= 0f) return
    drawCircle(
        Brush.radialGradient(
            0f to color.copy(alpha = alpha),
            falloff to color.copy(alpha = alpha * 0.35f),
            1f to Color.Transparent,
            center = c, radius = radius,
        ),
        radius = radius, center = c,
    )
}

private fun DrawScope.sphere(c: Offset, r: Float, light: Color, mid: Color, dark: Color, lightDir: Offset = Offset(-0.35f, -0.4f)) {
    drawCircle(
        Brush.radialGradient(
            0f to light, 0.55f to mid, 1f to dark,
            center = Offset(c.x + lightDir.x * r, c.y + lightDir.y * r), radius = r * 1.45f,
        ),
        radius = r, center = c,
    )
}

private fun DrawScope.drawJets(accent: Color, t: Float, narrow: Boolean) {
    val c = center
    val len = size.minDimension * 0.5f
    val w0 = size.minDimension * (if (narrow) 0.018f else 0.028f)
    for (dir in listOf(-1f, 1f)) {
        val tip = Offset(c.x + len * 0.08f * dir, c.y + len * dir)
        // Several widening, fading layers read as a soft column of plasma.
        for ((layer, a) in listOf(3.2f to 0.06f, 2f to 0.1f, 1.1f to 0.2f, 0.45f to 0.45f)) {
            val w = w0 * layer
            val path = Path().apply {
                moveTo(c.x - w * 0.25f, c.y)
                lineTo(tip.x - w, tip.y)
                lineTo(tip.x + w, tip.y)
                lineTo(c.x + w * 0.25f, c.y)
                close()
            }
            drawPath(
                path,
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = a), accent.copy(alpha = a * 0.7f), Color.Transparent),
                    start = c, end = tip,
                ),
                blendMode = BlendMode.Plus,
            )
        }
        for (k in 0 until 5) {
            val f = ((t * 0.18f + k / 5f) % 1f)
            val p = Offset(c.x + (tip.x - c.x) * f, c.y + (tip.y - c.y) * f)
            glow(p, w0 * (1.6f + f * 2f), accent, 0.4f * (1 - f))
        }
    }
}

// ── The bestiary ───────────────────────────────────────────

/** How large each portrait's body is, relative to the r passed to [drawLook]. */
fun bodyScale(look: Look): Float = when (look) {
    Look.Pulsar, Look.Magnetar -> 0.42f
    Look.WhiteDwarf -> 0.5f
    Look.RedSupergiant -> 1.25f
    Look.QuarkStar -> 0.55f
    Look.BosonStar -> 1.1f
    Look.Gravastar -> 0.85f
    Look.RoguePlanet -> 0.95f
    Look.IcePlanet -> 0.9f
    Look.DarkHalo -> 1.5f
    Look.PrimordialBlackHole -> 0.6f
    Look.WhiteHole -> 0.55f
    Look.PlanckStar -> 0.8f
    Look.DysonSphere -> 1.05f
    Look.FalseVacuum -> 1.4f
    Look.BoltzmannBrain -> 1.15f
    Look.EtaCarinae -> 1.6f
    Look.BrownDwarf -> 0.9f
    Look.LavaWorld -> 0.8f
    Look.Kilonova -> 0.9f
    Look.ThorneZytkow -> 1.25f
    Look.DarkStar -> 1.15f
    Look.Matrioshka -> 1.25f
    Look.WarpBubble -> 1.1f
    else -> 1f
}

fun DrawScope.drawLook(e: Entity, t: Float, r: Float, c: Offset = center) {
    when (e.look) {
        Look.Pulsar -> drawNeutronStar(c, r * 0.42f, t, e.accent, magnetar = false)
        Look.Magnetar -> drawNeutronStar(c, r * 0.42f, t, e.accent, magnetar = true)
        Look.WhiteDwarf -> drawWhiteDwarf(c, r * 0.5f, t)
        Look.RedSupergiant -> drawSupergiant(c, r * 1.25f, t)
        Look.QuarkStar -> drawQuarkStar(c, r * 0.55f, t, e.accent)
        Look.BosonStar -> drawBosonStar(c, r * 1.1f, t, e.accent)
        Look.Gravastar -> drawGravastar(c, r * 0.85f, t, e.accent)
        Look.RoguePlanet -> drawRoguePlanet(c, r * 0.95f, t)
        Look.IcePlanet -> drawIcePlanet(c, r * 0.9f, t)
        Look.Oumuamua -> drawOumuamua(c, r, t)
        Look.DarkHalo -> drawHalo(c, r * 1.5f, t, e.accent)
        Look.PrimordialBlackHole -> drawPrimordial(c, r * 0.6f, t)
        Look.WhiteHole -> drawWhiteHole(c, r * 0.55f, t)
        Look.PlanckStar -> drawPlanckStar(c, r * 0.8f, t)
        Look.CosmicString -> drawCosmicString(t)
        Look.DysonSphere -> drawDyson(c, r * 1.05f, t)
        Look.FalseVacuum -> drawFalseVacuum(c, r * 1.4f, t, e.accent)
        Look.BoltzmannBrain -> drawBoltzmann(c, r * 1.15f, t, e.accent)
        // Newer looks are GPU-only; older phones get a simple sprite.
        Look.EtaCarinae, Look.BrownDwarf, Look.LavaWorld, Look.Kilonova, Look.ThorneZytkow,
        Look.DarkStar, Look.Matrioshka, Look.WarpBubble -> drawSprite(e, c, r * bodyScale(e.look) * 0.8f, t)
        // Lensed looks fall back to a simple portrait (used in the scale dive).
        Look.BlackHole, Look.Quasar, Look.DisklessBlackHole, Look.Wormhole -> drawBlackHoleSprite(c, r * 0.6f, e.accent, t, e.look)
    }
}

/** A simple black hole, for places where the ray tracer would be overkill. */
fun DrawScope.drawBlackHoleSprite(c: Offset, r: Float, accent: Color, t: Float, look: Look) {
    if (look == Look.Wormhole) {
        glow(c, r * 2.2f, Color(0xFF8FD8FF), 0.35f)
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFFFC38A), Color(0xFF6A2A7A), Color(0xFF0A0A20)), center = c, radius = r),
            radius = r, center = c,
        )
        drawCircle(Color.White.copy(alpha = 0.6f), radius = r, center = c, style = Stroke(r * 0.06f))
        return
    }
    if (look != Look.DisklessBlackHole) {
        glow(c, r * 3f, accent, 0.45f)
        withTransform({ scale(1f, 0.28f, pivot = c) }) {
            drawCircle(
                Brush.sweepGradient(
                    listOf(accent, Color.White, accent, accent.copy(alpha = 0.4f), accent),
                    center = c,
                ),
                radius = r * 2.3f, center = c, style = Stroke(r * 0.9f),
            )
        }
        drawCircle(Color.White.copy(alpha = 0.85f), radius = r * 1.06f, center = c, style = Stroke(r * 0.06f))
        glow(c, r * 1.5f, accent, 0.5f, 0.75f)
    } else {
        glow(c, r * 2.4f, Color(0xFFFFE2B0), 0.3f)
        drawCircle(Color.White.copy(alpha = 0.6f), radius = r * 1.05f, center = c, style = Stroke(r * 0.08f))
    }
    drawCircle(Color.Black, radius = r, center = c)
}

private fun DrawScope.drawNeutronStar(c: Offset, r: Float, t: Float, accent: Color, magnetar: Boolean) {
    // Nebula remnant glow (the Crab) or magnetic haze.
    if (!magnetar) {
        glow(Offset(c.x - r * 2.2f, c.y + r * 1.2f), r * 5f, Color(0xFF2E8FA8), 0.18f)
        glow(Offset(c.x + r * 2.4f, c.y - r * 1.5f), r * 4.6f, Color(0xFFE8794A), 0.16f)
        glow(Offset(c.x + r * 0.6f, c.y + r * 2.6f), r * 4f, Color(0xFF6D58C8), 0.14f)
    } else {
        glow(c, r * 7f, accent, 0.22f)
    }

    val spin = t * TAU / (if (magnetar) 4.5f else 1.6f)
    val tilt = if (magnetar) 0.55f else 0.5f
    // Magnetic axis, tilted from the vertical spin axis.
    val mx = sin(tilt) * cos(spin)
    val my = -cos(tilt)
    val mz = sin(tilt) * sin(spin)

    // An orthonormal frame around the magnetic axis.
    var ux = -my; var uy = mx; var uz = 0f
    val ul = sqrt(ux * ux + uy * uy).coerceAtLeast(1e-4f); ux /= ul; uy /= ul
    val vx = my * uz - mz * uy
    val vy = mz * ux - mx * uz
    val vz = mx * uy - my * ux

    val shells = if (magnetar) listOf(2.0f, 2.8f, 3.8f, 5.0f, 6.4f) else listOf(2.4f, 3.6f, 5.0f)
    val azimuths = if (magnetar) 8 else 6
    for (shell in shells) {
        for (a in 0 until azimuths) {
            val az = a * TAU / azimuths + (if (magnetar) sin(t * 0.7f + a) * 0.08f else 0f)
            val ex = ux * cos(az) + vx * sin(az)
            val ey = uy * cos(az) + vy * sin(az)
            val ez = uz * cos(az) + vz * sin(az)
            val path = Path()
            var depthSum = 0f
            var started = false
            var th = 0.18f
            while (th < PI.toFloat() - 0.18f) {
                val rr = shell * sin(th) * sin(th)
                val px = rr * (sin(th) * ex + cos(th) * mx)
                val py = rr * (sin(th) * ey + cos(th) * my)
                val pz = rr * (sin(th) * ez + cos(th) * mz)
                depthSum += pz
                val sx = c.x + px * r
                val sy = c.y + py * r
                if (!started) { path.moveTo(sx, sy); started = true } else path.lineTo(sx, sy)
                th += 0.06f
            }
            val front = (depthSum > 0)
            drawPath(
                path,
                accent.copy(alpha = if (front) 0.55f else 0.16f),
                style = Stroke(width = (if (front) 1.3f else 0.9f) * density, cap = StrokeCap.Round),
            )
        }
    }

    // Lighthouse beams along the magnetic axis; they flare as they sweep towards us.
    if (!magnetar) {
        for (sgn in listOf(1f, -1f)) {
            val dx = mx * sgn
            val dy = my * sgn
            val dz = mz * sgn
            val len = r * 9f * sqrt((dx * dx + dy * dy).coerceAtLeast(0.05f))
            val dir = Offset(dx, dy).let { it / max(it.getDistance(), 1e-3f) }
            val perp = Offset(-dir.y, dir.x)
            val tip = c + dir * len
            val spread = len * 0.16f
            val strength = 0.35f + 0.65f * max(0f, dz).let { it * it }
            val beam = Path().apply {
                moveTo(c.x, c.y)
                lineTo(tip.x + perp.x * spread, tip.y + perp.y * spread)
                lineTo(tip.x - perp.x * spread, tip.y - perp.y * spread)
                close()
            }
            drawPath(beam, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.7f * strength), Color(0xFF9CD3FF).copy(alpha = 0.25f * strength), Color.Transparent), start = c, end = tip))
            if (dz > 0.6f) glow(c, r * 6f, Color(0xFFCDE8FF), 0.35f * (dz - 0.6f) / 0.4f)
        }
    } else {
        // Crackling flares: every few seconds a starquake lights it up.
        val phase = (t % 5f) / 5f
        if (phase < 0.25f) {
            val k = 1f - phase / 0.25f
            glow(c, r * 9f * (1.2f - k * 0.2f), Color(0xFFF3D2FF), 0.5f * k)
            val rnd = Random(floor(t / 5f).toInt())
            repeat(7) {
                val ang = rnd.nextFloat() * TAU
                var p = c + Offset(cos(ang), sin(ang)) * r
                val path = Path().apply { moveTo(p.x, p.y) }
                repeat(6) { s ->
                    val jitter = (rnd.nextFloat() - 0.5f) * 0.9f
                    p += Offset(cos(ang + jitter), sin(ang + jitter)) * (r * (0.5f + s * 0.12f))
                    path.lineTo(p.x, p.y)
                }
                drawPath(path, Color.White.copy(alpha = 0.8f * k), style = Stroke(1.4f * density, cap = StrokeCap.Round))
            }
        }
    }
    glow(c, r * 3f, accent, 0.6f)
    sphere(c, r, Color.White, Color(0xFFCFE4FF), accent.copy(alpha = 1f))
}

private fun DrawScope.drawWhiteDwarf(c: Offset, r: Float, t: Float) {
    val pulse = 1f + 0.03f * sin(t * 1.3f)
    glow(c, r * 10f, Color(0xFF9CC4FF), 0.28f, 0.15f)
    glow(c, r * 4f * pulse, Color(0xFFE6F0FF), 0.7f)
    // Diffraction spikes, as a telescope would see it.
    for (k in 0 until 4) {
        val a = k * PI.toFloat() / 2 + 0.785f
        val d = Offset(cos(a), sin(a))
        drawLine(
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.7f), Color.Transparent), start = c, end = c + d * r * 9f),
            c, c + d * r * 9f, strokeWidth = 1.2f * density,
        )
    }
    sphere(c, r, Color.White, Color(0xFFEAF2FF), Color(0xFFA9C8FF))
}

private val granules: List<Triple<Float, Float, Float>> by lazy {
    val rnd = Random(9)
    List(70) { Triple(rnd.nextFloat() * TAU, sqrt(rnd.nextFloat()), 0.12f + rnd.nextFloat() * 0.22f) }
}

private fun DrawScope.drawSupergiant(c: Offset, r: Float, t: Float) {
    glow(c, r * 2.2f, Color(0xFFFF5A2A), 0.35f)
    // Dust it has shed: faint lumpy shells.
    for (k in 0 until 3) {
        val a = 1.2f + k * 2.1f + t * 0.02f
        glow(c + Offset(cos(a), sin(a)) * r * (1.25f + k * 0.08f), r * 0.6f, Color(0xFFB04A2A), 0.16f)
    }
    val disc = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
    clipPath(disc) {
        drawCircle(Color(0xFF8E1F0C), radius = r, center = c)
        for ((i, g) in granules.withIndex()) {
            val (a, d, s) = g
            val wobble = 0.05f * sin(t * 0.35f + i)
            val p = c + Offset(cos(a + wobble), sin(a + wobble)) * (d * r)
            val heat = 0.55f + 0.45f * sin(t * 0.5f + i * 1.7f)
            glow(p, r * s * (1f + 0.15f * heat), Color(0xFFFFA45A), 0.55f * heat, 0.5f)
        }
        // Limb darkening.
        drawCircle(
            Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0xFF3A0802).copy(alpha = 0.85f), center = c, radius = r),
            radius = r, center = c,
        )
    }
}

private fun DrawScope.drawQuarkStar(c: Offset, r: Float, t: Float, accent: Color) {
    glow(c, r * 4.5f, accent, 0.4f)
    sphere(c, r, Color(0xFFFFF4FF), Color(0xFFD9C4FF), accent)
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }) {
        val colours = listOf(Color(0xFFFF5470), Color(0xFF52E39A), Color(0xFF5C8CFF))
        for (i in 0 until 36) {
            val orbit = 0.25f + (i % 6) * 0.12f
            val a = t * (0.6f + (i % 5) * 0.2f) * (if (i % 2 == 0) 1 else -1) + i * 1.3f
            val p = c + Offset(cos(a), sin(a * 1.1f)) * (orbit * r)
            glow(p, r * 0.16f, colours[i % 3], 0.75f, 0.4f)
        }
    }
    drawCircle(Color.White.copy(alpha = 0.35f), radius = r, center = c, style = Stroke(1.2f * density))
}

private fun DrawScope.drawBosonStar(c: Offset, r: Float, t: Float, accent: Color) {
    // You can see the stars through it.
    for (k in 5 downTo 1) {
        val rr = r * k / 5f
        drawCircle(accent.copy(alpha = 0.06f), radius = rr, center = c)
    }
    glow(c, r * 1.3f, accent, 0.35f, 0.6f)
    // Standing waves rippling outward.
    for (k in 0 until 4) {
        val f = ((t * 0.12f + k / 4f) % 1f)
        drawCircle(accent.copy(alpha = 0.45f * (1 - f)), radius = r * f, center = c, style = Stroke(1.1f * density))
    }
    glow(c, r * 0.35f, Color.White, 0.5f)
}

private fun DrawScope.drawGravastar(c: Offset, r: Float, t: Float, accent: Color) {
    glow(c, r * 2.2f, accent, 0.25f)
    drawCircle(Color(0xFF02030C), radius = r, center = c)
    // Interior: dark energy, a slow violet swirl.
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }) {
        for (i in 0 until 5) {
            val a = t * 0.15f * (i + 1) + i
            glow(c + Offset(cos(a), sin(a)) * (r * 0.35f), r * 0.7f, Color(0xFF5A3AD0), 0.18f)
        }
    }
    // The shell: impossibly thin, shimmering.
    drawCircle(
        Brush.sweepGradient(listOf(accent, Color.White, accent, Color(0xFF6AA8FF), accent), center = c),
        radius = r, center = c, style = Stroke(2.2f * density),
    )
    rotate(t * 20f, c) {
        drawCircle(
            Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.9f), Color.Transparent, Color.Transparent), center = c),
            radius = r, center = c, style = Stroke(4f * density),
        )
    }
}

private fun DrawScope.drawRoguePlanet(c: Offset, r: Float, t: Float) {
    drawCircle(Color(0xFF070A12), radius = r, center = c)
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }) {
        // Faint banding from inner heat.
        for (i in -5..5) {
            val y = c.y + i * r * 0.18f + sin(t * 0.2f + i) * r * 0.02f
            drawRect(Color(0xFF1A2A44).copy(alpha = 0.25f + 0.1f * (i % 2)), topLeft = Offset(c.x - r, y), size = Size(r * 2, r * 0.07f))
        }
        drawCircle(
            Brush.radialGradient(0.7f to Color.Transparent, 1f to Color(0xFF7FA6C9).copy(alpha = 0.35f), center = c, radius = r),
            radius = r, center = c,
        )
    }
    // Aurora at the poles, powered by its own magnetic field.
    for (pole in listOf(-1f, 1f)) {
        val pc = Offset(c.x, c.y + pole * r * 0.88f)
        val shimmer = 0.7f + 0.3f * sin(t * 1.7f + pole)
        withTransform({ scale(1f, 0.32f, pivot = pc) }) {
            drawCircle(
                Brush.radialGradient(
                    0f to Color.Transparent, 0.55f to Color(0xFF6DFFB8).copy(alpha = 0.28f * shimmer), 1f to Color.Transparent,
                    center = pc, radius = r * 0.5f,
                ),
                radius = r * 0.5f, center = pc,
            )
        }
    }
}

private fun DrawScope.drawIcePlanet(c: Offset, r: Float, t: Float) {
    // The Sun, hundreds of times farther than Earth: just a bright star.
    val sun = Offset(c.x - r * 2.3f, c.y - r * 1.6f)
    glow(sun, r * 0.5f, Color(0xFFFFF2D8), 0.9f, 0.1f)
    drawCircle(
        Brush.radialGradient(
            0f to Color(0xFFCFEFFF), 0.35f to Color(0xFF6E9FB8), 0.75f to Color(0xFF1C3140), 1f to Color(0xFF05080C),
            center = Offset(c.x - r * 0.55f, c.y - r * 0.45f), radius = r * 1.7f,
        ),
        radius = r, center = c,
    )
    drawCircle(Color.White.copy(alpha = 0.18f + 0.04f * sin(t)), radius = r, center = c, style = Stroke(1f * density))
}

private fun DrawScope.drawOumuamua(c: Offset, r: Float, t: Float) {
    // Stars streak past: it is moving fast.
    val rnd = Random(5)
    repeat(26) {
        val y = rnd.nextFloat() * size.height
        val x = ((rnd.nextFloat() + t * 0.05f * (0.5f + rnd.nextFloat())) % 1f) * size.width
        drawLine(Color.White.copy(alpha = 0.25f), Offset(x, y), Offset(x - 18f * density, y), 1f * density)
    }
    val tumble = t * TAU / 7.5f
    val apparent = 0.35f + 0.65f * abs(cos(tumble))
    rotate(-18f + sin(tumble * 0.5f) * 8f, c) {
        val w = r * 2.1f * apparent
        val h = r * 0.34f
        val rect = androidx.compose.ui.geometry.Rect(c.x - w, c.y - h, c.x + w, c.y + h)
        drawOval(
            Brush.linearGradient(
                listOf(Color(0xFFD9A27A), Color(0xFF7A4A34), Color(0xFF2A1810)),
                start = Offset(c.x, c.y - h), end = Offset(c.x, c.y + h),
            ),
            topLeft = rect.topLeft, size = rect.size,
        )
        drawOval(Color.White.copy(alpha = 0.12f), topLeft = Offset(rect.left + w * 0.3f, rect.top + h * 0.2f), size = Size(w, h * 0.5f))
    }
}

private val galaxy: List<FloatArray> by lazy {
    val rnd = Random(12)
    List(900) {
        val arm = rnd.nextInt(2)
        val d = sqrt(rnd.nextFloat())
        val a = arm * PI.toFloat() + d * 5.2f + (rnd.nextFloat() - 0.5f) * 0.9f * (1.2f - d)
        floatArrayOf(a, d, 0.4f + rnd.nextFloat() * 1.2f, rnd.nextFloat())
    }
}

private val darkGrains: List<FloatArray> by lazy {
    val rnd = Random(13)
    List(420) { floatArrayOf(rnd.nextFloat() * TAU, sqrt(rnd.nextFloat()), rnd.nextFloat()) }
}

private fun DrawScope.drawHalo(c: Offset, r: Float, t: Float, accent: Color) {
    // The invisible part, made faintly visible.
    glow(c, r * 1.15f, accent, 0.22f, 0.6f)
    for (g in darkGrains) {
        val a = g[0] + t * 0.01f
        val p = c + Offset(cos(a), sin(a)) * (g[1] * r * 1.1f)
        drawCircle(accent.copy(alpha = 0.10f + 0.12f * g[2]), radius = 1.1f * density, center = p)
    }
    // The galaxy we can see: a small, tilted spiral inside it.
    val gr = r * 0.38f
    glow(c, gr * 0.5f, Color(0xFFFFE6C0), 0.7f)
    withTransform({ scale(1f, 0.55f, pivot = c) }) {
        for (s in galaxy) {
            val a = s[0] + t * 0.06f
            val p = c + Offset(cos(a), sin(a)) * (s[1] * gr)
            val col = if (s[3] > 0.7f) Color(0xFFBFD4FF) else Color(0xFFFFE7C8)
            drawCircle(col.copy(alpha = 0.55f), radius = s[2] * density * 0.6f, center = p)
        }
    }
}

private fun DrawScope.drawPrimordial(c: Offset, r: Float, t: Float) {
    val rnd = Random(21)
    // Hawking radiation: particles fizzing away from an almost invisible speck.
    repeat(60) {
        val ang = rnd.nextFloat() * TAU
        val speed = 0.4f + rnd.nextFloat()
        val f = ((t * 0.25f * speed + rnd.nextFloat()) % 1f)
        val p = c + Offset(cos(ang), sin(ang)) * (r * 0.15f + f * r * 3.2f)
        val col = if (rnd.nextBoolean()) Color(0xFFFFE6B0) else Color(0xFFB8D4FF)
        drawCircle(col.copy(alpha = (1 - f) * 0.9f), radius = (1.6f - f) * density, center = p)
    }
    glow(c, r * 1.2f, Color(0xFFFFE6B0), 0.5f, 0.15f)
    drawCircle(Color.White.copy(alpha = 0.8f), radius = r * 0.11f, center = c, style = Stroke(1.2f * density))
    drawCircle(Color.Black, radius = r * 0.08f, center = c)
}

private fun DrawScope.drawWhiteHole(c: Offset, r: Float, t: Float) {
    glow(c, r * 7f, Color(0xFFDDE8FF), 0.35f, 0.2f)
    // Matter and light pouring out, never in.
    val rnd = Random(8)
    repeat(70) {
        val ang = rnd.nextFloat() * TAU
        val f = ((t * 0.3f * (0.5f + rnd.nextFloat()) + rnd.nextFloat()) % 1f)
        val from = c + Offset(cos(ang), sin(ang)) * (r * (0.9f + f * 4f))
        val to = from + Offset(cos(ang), sin(ang)) * (r * 0.5f * (0.3f + f))
        drawLine(Color.White.copy(alpha = (1 - f) * 0.7f), from, to, 1.3f * density, cap = StrokeCap.Round)
    }
    for (k in 0 until 3) {
        val f = ((t * 0.2f + k / 3f) % 1f)
        drawCircle(Color.White.copy(alpha = 0.35f * (1 - f)), radius = r * (1f + f * 4f), center = c, style = Stroke(1.5f * density))
    }
    glow(c, r * 2f, Color.White, 0.95f, 0.45f)
    drawCircle(Color.White, radius = r, center = c)
}

private fun DrawScope.drawPlanckStar(c: Offset, r: Float, t: Float) {
    glow(c, r * 2.2f, Color(0xFFFFE8B0), 0.15f)
    // The horizon that hides it.
    drawCircle(Color(0xFF000000), radius = r, center = c)
    drawCircle(Color(0xFFFFE8B0).copy(alpha = 0.35f), radius = r, center = c, style = Stroke(1.2f * density))
    // Inside: collapse, stall, bounce.
    val phase = (t % 3f) / 3f
    val squeeze = if (phase < 0.7f) 1f - phase / 0.7f else (phase - 0.7f) / 0.3f
    val core = r * (0.06f + 0.42f * squeeze)
    val heat = 1f - squeeze
    glow(c, core * 3f, Color(0xFFFFD38A), 0.4f + 0.5f * heat)
    drawCircle(
        Brush.radialGradient(listOf(Color.White, Color(0xFFFFC46B), Color(0xFFB04A1A)), center = c, radius = core),
        radius = core, center = c,
    )
}

private fun DrawScope.drawCosmicString(t: Float) {
    drawRect(Brush.radialGradient(listOf(Color(0xFF0B0C1E), Color(0xFF030308)), center = center, radius = size.maxDimension * 0.75f))
    // A string runs diagonally; everything behind it appears twice.
    val a = Offset(size.width * 0.12f, size.height * 1.05f)
    val b = Offset(size.width * 0.88f, -size.height * 0.05f)
    val dir = (b - a) / (b - a).getDistance()
    val normal = Offset(-dir.y, dir.x)
    val split = size.minDimension * 0.045f
    for (s in backdrop) {
        val p = Offset(s.x * size.width, s.y * size.height)
        val side = (p - a).x * normal.x + (p - a).y * normal.y
        val col = Color.White.copy(alpha = s.bright * 0.85f)
        drawCircle(col, radius = s.size * density * 0.55f, center = p)
        if (abs(side) < split * 3.5f) {
            val twin = p - normal * (if (side > 0) split * 2f else -split * 2f)
            drawCircle(col.copy(alpha = col.alpha * 0.85f), radius = s.size * density * 0.55f, center = twin)
        }
    }
    // A distant galaxy, doubled.
    val gal = a + (b - a) * 0.42f + normal * (split * 0.6f)
    for (twin in listOf(gal, gal - normal * (split * 2f))) {
        withTransform({ rotate(35f, twin); scale(1f, 0.45f, pivot = twin) }) {
            glow(twin, split * 1.6f, Color(0xFFFFE0B0), 0.75f, 0.25f)
        }
    }
    // The string itself, vibrating.
    val path = Path()
    val n = 80
    for (i in 0..n) {
        val f = i / n.toFloat()
        val wob = sin(f * 18f + t * 3f) * 0.004f * size.minDimension * sin(f * PI.toFloat())
        val p = a + (b - a) * f + normal * wob
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    drawPath(path, Color(0xFFFFE08A).copy(alpha = 0.25f), style = Stroke(6f * density))
    drawPath(path, Color.White.copy(alpha = 0.85f), style = Stroke(1f * density))
}

private val dysonPanels: List<FloatArray> by lazy {
    // Fibonacci sphere: evenly spread collectors.
    val n = 320
    val golden = PI.toFloat() * (3 - sqrt(5f))
    List(n) { i ->
        val y = 1 - 2f * (i + 0.5f) / n
        val rad = sqrt(1 - y * y)
        val th = golden * i
        floatArrayOf(cos(th) * rad, y, sin(th) * rad)
    }
}

private fun DrawScope.drawDyson(c: Offset, r: Float, t: Float) {
    val rot = t * 0.12f
    val tilt = 0.35f
    fun project(p: FloatArray): Triple<Float, Float, Float> {
        val x = p[0] * cos(rot) - p[2] * sin(rot)
        val z0 = p[0] * sin(rot) + p[2] * cos(rot)
        val y = p[1] * cos(tilt) - z0 * sin(tilt)
        val z = p[1] * sin(tilt) + z0 * cos(tilt)
        return Triple(x, y, z)
    }
    val projected = dysonPanels.mapIndexed { i, p -> i to project(p) }
    val panelSize = r * 0.075f
    fun panel(x: Float, y: Float, z: Float, front: Boolean, i: Int) {
        val p = Offset(c.x + x * r, c.y + y * r)
        val facing = abs(z).coerceAtLeast(0.15f)
        val w = panelSize * (0.55f + 0.45f * facing)
        // Some panels are missing: the swarm is unfinished.
        if (i % 7 == 3) return
        if (front) {
            drawRect(Color(0xFF15100A), topLeft = p - Offset(w / 2, w / 2), size = Size(w, w))
            drawRect(Color(0xFFFFC46B).copy(alpha = 0.55f * facing), topLeft = p - Offset(w / 2, w / 2), size = Size(w, w), style = Stroke(1f * density))
        } else {
            drawRect(Color(0xFFFFB050).copy(alpha = 0.55f), topLeft = p - Offset(w / 2, w / 2), size = Size(w, w))
        }
    }
    // Orbital rings the collectors ride on.
    for (k in 0 until 3) {
        withTransform({ rotate(-25f + k * 30f, c); scale(1f, 0.32f + 0.1f * k, pivot = c) }) {
            drawCircle(Color(0xFFFFC46B).copy(alpha = 0.18f), radius = r * 1.02f, center = c, style = Stroke(1f * density / (0.32f + 0.1f * k)))
        }
    }
    projected.filter { it.second.third < 0 }.forEach { (i, p) -> panel(p.first, p.second, p.third, false, i) }
    glow(c, r * 1.6f, Color(0xFFFFB050), 0.55f)
    glow(c, r * 0.5f, Color(0xFFFFF0D0), 0.95f, 0.5f)
    projected.filter { it.second.third >= 0 }.forEach { (i, p) -> panel(p.first, p.second, p.third, true, i) }
}

private fun DrawScope.drawFalseVacuum(c: Offset, r: Float, t: Float, accent: Color) {
    val f = ((t % 8f) / 8f).let { 0.25f + 0.75f * it }
    val br = r * f
    // Inside the bubble, physics is different: rendered as an inverted, gridded void.
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, br)) }) {
        drawCircle(Color(0xFF12000E), radius = br, center = c)
        val step = r * 0.16f
        var x = c.x - br
        while (x < c.x + br) {
            drawLine(accent.copy(alpha = 0.12f), Offset(x, c.y - br), Offset(x, c.y + br), 1f)
            x += step
        }
        var y = c.y - br
        while (y < c.y + br) {
            drawLine(accent.copy(alpha = 0.12f), Offset(c.x - br, y), Offset(c.x + br, y), 1f)
            y += step
        }
        glow(c, br, accent, 0.25f, 0.7f)
    }
    glow(c, br * 1.12f, accent, 0.4f, 0.85f)
    drawCircle(
        Brush.sweepGradient(listOf(accent, Color.White, accent, Color(0xFF8A6BFF), accent), center = c),
        radius = br, center = c, style = Stroke(2.4f * density),
    )
}

private class Neuron(val p: Offset, val phase: Float)

private val brain: Pair<List<Neuron>, List<Pair<Int, Int>>> by lazy {
    val rnd = Random(17)
    val pts = ArrayList<Neuron>()
    while (pts.size < 150) {
        val x = rnd.nextFloat() * 2 - 1
        val y = rnd.nextFloat() * 2 - 1
        // Two hemispheres seen from above-side, with a groove between.
        val inside = (x * x) / 1.0f + (y * y) / 0.62f < 1f && abs(x) > 0.05f
        if (inside) pts += Neuron(Offset(x, y * 0.8f), rnd.nextFloat() * TAU)
    }
    val edges = ArrayList<Pair<Int, Int>>()
    for (i in pts.indices) {
        pts.indices.filter { it != i }
            .sortedBy { (pts[it].p - pts[i].p).getDistance() }
            .take(3)
            .forEach { j -> if (i < j) edges += i to j }
    }
    pts to edges
}

private fun DrawScope.drawBoltzmann(c: Offset, r: Float, t: Float, accent: Color) {
    // The chaotic void it condenses from.
    val rnd = Random(floor(t * 8f).toInt())
    repeat(90) {
        val p = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height)
        drawCircle(Color.White.copy(alpha = 0.08f + rnd.nextFloat() * 0.1f), radius = 0.8f * density, center = p)
    }
    val (pts, edges) = brain
    val presence = 0.65f + 0.35f * sin(t * 0.6f)
    glow(c, r * 1.6f, accent, 0.22f * presence)
    for ((i, j) in edges) {
        val a = c + pts[i].p * r
        val b = c + pts[j].p * r
        val fire = 0.5f + 0.5f * sin(t * 2.3f + pts[i].phase)
        drawLine(accent.copy(alpha = 0.25f * fire * presence), a, b, 0.9f * density)
    }
    for (n in pts) {
        val fire = 0.5f + 0.5f * sin(t * 2.3f + n.phase)
        val p = c + n.p * r
        if (fire > 0.85f) glow(p, 7f * density, Color.White, 0.6f * presence)
        drawCircle(accent.copy(alpha = (0.3f + 0.7f * fire) * presence), radius = 1.5f * density, center = p)
    }
}


/** A compact portrait at true scale, for comparisons and the scale dive. [r] is the object's radius. */
fun DrawScope.drawSprite(e: Entity, c: Offset, r: Float, t: Float) {
    when (e.look) {
        Look.BlackHole, Look.Quasar, Look.DisklessBlackHole, Look.Wormhole ->
            drawBlackHoleSprite(c, r, e.accent, t, e.look)
        Look.PrimordialBlackHole -> {
            glow(c, r * 3f, e.accent, 0.5f)
            drawCircle(Color.Black, radius = r, center = c)
        }
        Look.WhiteHole -> { glow(c, r * 2.5f, Color.White, 0.6f); drawCircle(Color.White, radius = r, center = c) }
        Look.DarkHalo -> {
            glow(c, r, e.accent, 0.35f, 0.7f)
            drawCircle(e.accent.copy(alpha = 0.5f), radius = r, center = c, style = Stroke(1f))
            glow(c, r * 0.08f, Color(0xFFFFE6C0), 0.9f)
        }
        Look.DysonSphere -> {
            glow(c, r * 1.4f, Color(0xFFFFB050), 0.35f)
            drawCircle(Color(0xFFFFC46B).copy(alpha = 0.8f), radius = r, center = c,
                style = Stroke(max(1f, r * 0.04f), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(r * 0.08f + 2f, r * 0.05f + 1f))))
            glow(c, r * 0.12f, Color(0xFFFFF0D0), 1f)
        }
        Look.FalseVacuum -> {
            drawCircle(Color(0xFF12000E), radius = r, center = c)
            drawCircle(e.accent, radius = r, center = c, style = Stroke(max(1.5f, r * 0.03f)))
            glow(c, r * 1.1f, e.accent, 0.25f, 0.85f)
        }
        Look.Gravastar -> {
            drawCircle(Color(0xFF02030C), radius = r, center = c)
            drawCircle(e.accent, radius = r, center = c, style = Stroke(max(1.5f, r * 0.05f)))
        }
        Look.BosonStar -> {
            drawCircle(e.accent.copy(alpha = 0.18f), radius = r, center = c)
            drawCircle(e.accent.copy(alpha = 0.6f), radius = r, center = c, style = Stroke(1.2f))
        }
        Look.Oumuamua -> rotate(-18f, c) {
            drawOval(Color(0xFF9A6446), topLeft = Offset(c.x - r, c.y - r * 0.17f), size = Size(r * 2, r * 0.34f))
        }
        Look.BoltzmannBrain -> {
            glow(c, r * 1.6f, e.accent, 0.4f)
            drawCircle(e.accent.copy(alpha = 0.75f), radius = r, center = c, style = Stroke(max(1f, r * 0.08f)))
        }
        Look.RedSupergiant -> {
            glow(c, r * 1.6f, Color(0xFFFF5A2A), 0.4f)
            sphere(c, r, Color(0xFFFFB070), Color(0xFFE0502A), Color(0xFF5A0E04))
        }
        Look.RoguePlanet -> {
            sphere(c, r, Color(0xFF34475E), Color(0xFF131C2A), Color(0xFF05070C))
            drawCircle(e.accent.copy(alpha = 0.5f), radius = r, center = c, style = Stroke(1f))
        }
        Look.IcePlanet -> sphere(c, r, Color(0xFFCFEFFF), Color(0xFF6E9FB8), Color(0xFF1C3140))
        Look.WhiteDwarf -> { glow(c, r * 3f, Color(0xFFCFE3FF), 0.6f); sphere(c, r, Color.White, Color(0xFFEAF2FF), Color(0xFFA9C8FF)) }
        else -> { glow(c, r * 2.5f, e.accent, 0.5f); sphere(c, r, Color.White, e.accent, e.accent.copy(alpha = 0.6f)) }
    }
}
