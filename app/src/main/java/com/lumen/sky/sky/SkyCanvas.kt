package com.lumen.sky.sky

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** The inputs to one frame of sky. Angles in radians unless noted. */
data class SkyScene(
    val sunBearing: Double,
    val sunAltitude: Double,
    val moonBearing: Double,
    val moonAltitude: Double,
    val moonPhase: Double,
    val moonFraction: Double,
    val siderealDeg: Double,
    /** Compass bearing the viewer faces: towards the noon sun. */
    val facing: Double,
    val southernHemisphere: Boolean,
    val colors: SkyColors,
    /** Horizontal parallax shift, -1..1, from scrubbing. */
    val parallax: Float = 0f,
)

/** Fraction of the height where the horizon line sits. */
const val HORIZON = 0.64f

private class Star(
    val r: Float, // distance from pivot, in units of the canvas height
    val theta: Float, // angle around the pivot
    val size: Float,
    val brightness: Float,
    val twinkleSpeed: Float,
    val twinklePhase: Float,
    val tint: Color,
)

private class Cloud(
    val y: Float, // fraction of horizon height
    val x: Float,
    val width: Float, // fraction of canvas width
    val thickness: Float, // fraction of canvas height
    val speed: Float,
    val alpha: Float,
    val puffs: List<Triple<Float, Float, Float>>, // dx, dy, radius (relative)
)

private val starTints = listOf(
    Color(0xFFFFFFFF), Color(0xFFDDE6FF), Color(0xFFBFD0FF), Color(0xFFFFF1D9), Color(0xFFFFE0C2),
)

private fun makeStars(seed: Int): List<Star> {
    val rnd = Random(seed)
    val stars = ArrayList<Star>(5200)
    // Stars wheel about a pivot below the horizon; fill the annulus that sweeps the screen.
    val rMin = 0.30f
    val rMax = 1.12f
    repeat(3600) {
        val r = sqrt(rMin * rMin + rnd.nextFloat() * (rMax * rMax - rMin * rMin))
        val bright = rnd.nextFloat().let { it * it * it }
        stars += Star(
            r = r,
            theta = rnd.nextFloat() * 2f * PI.toFloat(),
            size = 0.7f + bright * 2.1f,
            brightness = 0.35f + bright * 0.65f,
            twinkleSpeed = 0.6f + rnd.nextFloat() * 2.2f,
            twinklePhase = rnd.nextFloat() * 6.28f,
            tint = starTints[rnd.nextInt(starTints.size)],
        )
    }
    // The galactic band: dense, faint dust of stars along a gentle arc.
    repeat(1600) {
        val theta = rnd.nextFloat() * 2f * PI.toFloat()
        val spread = (rnd.nextFloat() + rnd.nextFloat() + rnd.nextFloat() - 1.5f) * 0.06f
        val r = 0.72f + 0.16f * sin(theta * 2f + 0.8f) + spread
        stars += Star(
            r = r,
            theta = theta,
            size = 0.5f + rnd.nextFloat() * 0.6f,
            brightness = 0.18f + rnd.nextFloat() * 0.4f,
            twinkleSpeed = 1f + rnd.nextFloat(),
            twinklePhase = rnd.nextFloat() * 6.28f,
            tint = starTints[rnd.nextInt(3)],
        )
    }
    return stars
}

private fun makeClouds(seed: Int): List<Cloud> {
    val rnd = Random(seed)
    return List(7) { i ->
        val puffCount = 5 + rnd.nextInt(5)
        Cloud(
            y = 0.48f + i * 0.065f + rnd.nextFloat() * 0.03f,
            x = rnd.nextFloat(),
            width = 0.35f + rnd.nextFloat() * 0.45f,
            thickness = 0.008f + rnd.nextFloat() * 0.014f,
            speed = 0.0025f + rnd.nextFloat() * 0.004f,
            alpha = 0.35f + rnd.nextFloat() * 0.4f,
            puffs = List(puffCount) {
                Triple(rnd.nextFloat() - 0.5f, (rnd.nextFloat() - 0.5f) * 0.8f, 0.5f + rnd.nextFloat() * 0.6f)
            },
        )
    }
}

/** Smooth 1-D value noise, octaves summed into a ridgeline. */
private fun ridgeNoise(x: Float, seed: Int, octaves: Int, roughness: Float): Float {
    var amp = 1f
    var freq = 1f
    var sum = 0f
    var norm = 0f
    repeat(octaves) { o ->
        val xx = x * freq
        val i = floor(xx).toInt()
        val f = xx - i
        val u = f * f * (3 - 2 * f)
        val a = hash(i, seed + o * 131)
        val b = hash(i + 1, seed + o * 131)
        sum += (a + (b - a) * u) * amp
        norm += amp
        amp *= roughness
        freq *= 2.1f
    }
    return sum / norm
}

private fun hash(i: Int, seed: Int): Float {
    var h = i * 374761393 + seed * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0x7fffffff) / 2147483647f
}

private fun ridgePath(size: Size, layer: Int): Path {
    val w = size.width
    val h = size.height
    val horizon = h * HORIZON
    // Farther layers are lower, smoother and more muted; nearer ones are taller and craggier.
    val base = horizon + h * (0.005f + layer * 0.034f)
    val amp = h * (0.05f + layer * 0.018f)
    val scale = 2.2f - layer * 0.35f
    val path = Path()
    val start = -0.2f * w
    val end = 1.2f * w
    path.moveTo(start, h)
    var x = start
    val step = w / 160f
    while (x <= end) {
        val n = ridgeNoise(x / w * scale + layer * 7.3f, 97 + layer * 17, 5, 0.52f)
        val shaped = n * n * (1.6f - 0.6f * n) // sharpen peaks, broaden valleys
        path.lineTo(x, base - shaped * amp * 2f + amp * 0.4f)
        x += step
    }
    path.lineTo(end, h)
    path.close()
    return path
}

/** Maps a sky position to the screen: viewer faces [facing], horizon at [HORIZON]. */
private fun skyToScreen(size: Size, bearing: Double, altitude: Double, facing: Double): Offset? {
    var d = bearing - facing
    while (d > PI) d -= 2 * PI
    while (d < -PI) d += 2 * PI
    if (abs(d) > PI * 0.92) return null
    val x = size.width * (0.5f + (d / PI).toFloat() * 0.62f)
    val horizon = size.height * HORIZON
    val y = horizon - (altitude / (PI / 2)).toFloat() * (horizon - size.height * 0.07f)
    return Offset(x, y)
}

private fun smoothstep(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/**
 * The living sky. [timeSec] is a free-running animation clock for twinkles, drifting
 * clouds and meteors; the astronomy itself arrives through [scene].
 */
@Composable
fun SkyCanvas(scene: SkyScene, timeSec: () -> Float, modifier: Modifier = Modifier) {
    Box(
        modifier.drawWithCache {
            val stars = makeStars(7)
            val clouds = makeClouds(11)
            val ridges = List(4) { ridgePath(size, it) }
            onDrawBehind {
                val t = timeSec()
                drawSkyGradient(scene)
                drawStars(scene, stars, t)
                drawMoon(scene)
                drawSunLight(scene)
                drawClouds(scene, clouds, t)
                drawMeteor(scene, t)
                drawRidges(scene, ridges)
            }
        }
    )
}

private fun DrawScope.drawSkyGradient(scene: SkyScene) {
    val c = scene.colors
    val horizon = size.height * HORIZON
    drawRect(
        Brush.verticalGradient(
            0f to c.zenith,
            HORIZON * 0.55f to c.mid,
            HORIZON * 0.97f to c.horizon,
            1f to c.horizon,
            startY = 0f,
            endY = size.height,
        )
    )
    // A faint haze that brightens the lowest band of sky.
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, c.horizon.copy(alpha = 0.35f)),
            startY = horizon - size.height * 0.18f,
            endY = horizon + size.height * 0.02f,
        )
    )
}

private fun DrawScope.drawStars(scene: SkyScene, stars: List<Star>, t: Float) {
    val alpha = scene.colors.starAlpha
    if (alpha <= 0.01f) return
    val h = size.height
    val horizon = h * HORIZON
    val pivot = Offset(size.width * 0.5f, horizon + h * 0.30f)
    val dir = if (scene.facing < PI / 2 || scene.facing > 3 * PI / 2) -1f else 1f
    val spin = (scene.siderealDeg * PI / 180).toFloat() * dir

    // The galactic glow: soft, broad and barely there, following the band of dust.
    for (k in 0 until 12) {
        val theta = k * (2f * PI.toFloat() / 12f)
        val r = (0.72f + 0.16f * sin(theta * 2f + 0.8f)) * h
        val a = theta + spin
        val p = Offset(pivot.x + cos(a) * r, pivot.y + sin(a) * r)
        if (p.y > horizon + h * 0.1f || p.x < -h * 0.3f || p.x > size.width + h * 0.3f) continue
        val rad = h * 0.16f
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFB9C3FF).copy(alpha = 0.07f * alpha), Color.Transparent),
                center = p,
                radius = rad,
            ),
            radius = rad,
            center = p,
        )
    }

    for (s in stars) {
        val a = s.theta + spin
        val x = pivot.x + cos(a) * s.r * h
        val y = pivot.y + sin(a) * s.r * h
        if (x < -4 || x > size.width + 4 || y < -4 || y > horizon) continue
        // Stars dim near the horizon where the air is thick.
        val extinction = smoothstep(horizon, horizon - h * 0.22f, y)
        val twinkle = 0.72f + 0.28f * sin(t * s.twinkleSpeed + s.twinklePhase)
        val a2 = (alpha * s.brightness * twinkle * (0.25f + 0.75f * extinction)).coerceIn(0f, 1f)
        val px = s.size * density * 0.55f
        if (s.brightness > 0.78f) {
            val c = Offset(x, y)
            drawCircle(
                Brush.radialGradient(listOf(s.tint.copy(alpha = a2 * 0.35f), Color.Transparent), center = c, radius = px * 4.5f),
                radius = px * 4.5f,
                center = c,
            )
        }
        drawCircle(s.tint.copy(alpha = a2), radius = px, center = Offset(x, y))
    }
}

private fun DrawScope.drawSunLight(scene: SkyScene) {
    val c = scene.colors
    val altDeg = (scene.sunAltitude * 180 / PI).toFloat()
    val horizon = size.height * HORIZON
    val w = size.width

    // Locate the sun; if it is behind us, its light still warms the horizon a little.
    val pos = skyToScreen(size, scene.sunBearing, scene.sunAltitude, scene.facing)
    val sunX = pos?.x ?: (w * 0.5f)

    // The broad horizon band: brightest when the sun is just below the skyline.
    val bandStrength = exp(-((altDeg - 0.5f) / 7f).let { it * it }) * (if (pos == null) 0.35f else 1f)
    if (bandStrength > 0.01f) {
        val bandW = w * 1.6f
        val bandH = size.height * 0.30f
        translate(sunX, horizon) {
            scale(bandW / bandH, 1f, pivot = Offset.Zero) {
                drawCircle(
                    Brush.radialGradient(
                        0f to c.glow.copy(alpha = 0.85f * bandStrength),
                        0.45f to c.glow.copy(alpha = 0.32f * bandStrength),
                        1f to Color.Transparent,
                        center = Offset.Zero,
                        radius = bandH,
                    ),
                    radius = bandH,
                    center = Offset.Zero,
                )
            }
        }
    }

    if (pos == null || altDeg < -12f) return

    // Atmospheric bloom around the sun.
    val nearHorizon = 1f - smoothstep(2f, 30f, altDeg)
    val bloomR = w * (0.45f + 0.45f * nearHorizon)
    val bloomA = (0.55f * smoothstep(-10f, 0f, altDeg)) * (0.55f + 0.45f * nearHorizon)
    drawCircle(
        Brush.radialGradient(
            0f to c.glow.copy(alpha = bloomA),
            0.25f to c.glow.copy(alpha = bloomA * 0.45f),
            1f to Color.Transparent,
            center = pos,
            radius = bloomR,
        ),
        radius = bloomR,
        center = pos,
    )

    if (altDeg < -1.5f) return
    val coreR = w * 0.042f
    val halo = coreR * 3.2f
    drawCircle(
        Brush.radialGradient(
            0f to c.sunCore.copy(alpha = 0.9f),
            0.3f to c.sunCore.copy(alpha = 0.35f),
            1f to Color.Transparent,
            center = pos,
            radius = halo,
        ),
        radius = halo,
        center = pos,
    )
    drawCircle(
        Brush.radialGradient(
            0f to Color.White,
            0.55f to c.sunCore,
            0.92f to c.sunCore,
            1f to c.sunCore.copy(alpha = 0f),
            center = pos,
            radius = coreR,
        ),
        radius = coreR,
        center = pos,
    )
}

private fun DrawScope.drawMoon(scene: SkyScene) {
    val pos = skyToScreen(size, scene.moonBearing, scene.moonAltitude, scene.facing) ?: return
    if (scene.moonAltitude < -0.05) return
    val sunAlt = (scene.sunAltitude * 180 / PI).toFloat()
    // By day the moon is a pale ghost; at night it glows.
    val nightness = smoothstep(4f, -8f, sunAlt)
    val r = size.width * 0.05f
    val glowA = (0.08f + 0.22f * nightness) * scene.moonFraction.toFloat()
    val glowR = r * 6f
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFDCE4FF).copy(alpha = glowA), Color.Transparent),
            center = pos,
            radius = glowR,
        ),
        radius = glowR,
        center = pos,
    )
    drawMoonDisc(
        center = pos,
        radius = r,
        phase = scene.moonPhase,
        lit = Color(0xFFF4F1E8).copy(alpha = 0.55f + 0.45f * nightness),
        dark = scene.colors.zenith.copy(alpha = 0.85f * smoothstep(-6f, -14f, sunAlt)),
        mirrored = scene.southernHemisphere,
    )
}

/**
 * Paints a moon disc for a lunar [phase] (0 new, 0.5 full). The terminator is drawn as
 * half an ellipse whose width follows cos(2π·phase), which is how a lit sphere looks.
 */
fun DrawScope.drawMoonDisc(
    center: Offset,
    radius: Float,
    phase: Double,
    lit: Color,
    dark: Color,
    mirrored: Boolean = false,
    craters: Boolean = true,
) {
    val p = ((phase % 1.0) + 1.0) % 1.0
    drawCircle(dark, radius = radius, center = center)
    val waxing = p < 0.5
    val local = if (waxing) p else 1.0 - p // 0 new .. 0.5 full
    val k = cos(2 * PI * local).toFloat() // 1 at new, -1 at full
    val path = Path().apply {
        val disc = Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
        arcTo(disc, -90f, 180f, forceMoveTo = true) // the lit limb, on the right
        val ew = abs(k) * radius
        val ellipse = Rect(center.x - ew, center.y - radius, center.x + ew, center.y + radius)
        arcTo(ellipse, 90f, if (k > 0) -180f else 180f, forceMoveTo = false)
        close()
    }
    val flip = waxing == mirrored // waxing lights the right side in the north
    scale(if (flip) -1f else 1f, 1f, pivot = center) {
        drawPath(path, lit)
        if (craters) {
            clipPath(path) {
                val maria = listOf(
                    Triple(-0.30f, -0.28f, 0.26f), Triple(0.18f, -0.35f, 0.20f),
                    Triple(0.28f, 0.12f, 0.24f), Triple(-0.12f, 0.30f, 0.18f),
                    Triple(-0.42f, 0.10f, 0.14f), Triple(0.05f, -0.02f, 0.12f),
                )
                for ((dx, dy, rr) in maria) {
                    drawCircle(
                        Color(0xFF8E8A99).copy(alpha = 0.22f * lit.alpha),
                        radius = rr * radius,
                        center = Offset(center.x + dx * radius, center.y + dy * radius),
                    )
                }
            }
        }
    }
    // A cool limb highlight to round the sphere.
    drawCircle(
        Brush.radialGradient(
            0.78f to Color.Transparent,
            1f to Color.White.copy(alpha = 0.10f * lit.alpha),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

private fun DrawScope.drawClouds(scene: SkyScene, clouds: List<Cloud>, t: Float) {
    val w = size.width
    val horizon = size.height * HORIZON
    val color = scene.colors.cloud
    for (cl in clouds) {
        val span = 1f + cl.width
        val left = ((cl.x * span + t * cl.speed) % span) - cl.width
        val cx = (left + cl.width / 2f) * w
        val cy = horizon * cl.y
        val thick = cl.thickness * size.height
        val cw = cl.width * w
        for ((dx, dy, rr) in cl.puffs) {
            val pc = Offset(cx + dx * cw, cy + dy * thick * 2f)
            val rad = thick * 2.2f * rr
            val stretch = (cw * 0.35f) / rad
            scale(stretch, 1f, pivot = pc) {
                drawCircle(
                    Brush.radialGradient(
                        0f to color.copy(alpha = cl.alpha * 0.55f),
                        0.6f to color.copy(alpha = cl.alpha * 0.22f),
                        1f to Color.Transparent,
                        center = pc,
                        radius = rad,
                    ),
                    radius = rad,
                    center = pc,
                )
            }
        }
    }
}

private fun DrawScope.drawMeteor(scene: SkyScene, t: Float) {
    if (scene.colors.starAlpha < 0.6f) return
    val period = 11f
    val cycle = floor(t / period).toInt()
    val local = t - cycle * period
    val life = 0.9f
    if (local > life) return
    val rnd = Random(cycle * 7919)
    if (rnd.nextFloat() > 0.7f) return
    val horizon = size.height * HORIZON
    val start = Offset(size.width * (0.15f + rnd.nextFloat() * 0.7f), horizon * (0.08f + rnd.nextFloat() * 0.4f))
    val angle = (0.35f + rnd.nextFloat() * 0.5f) * (if (rnd.nextBoolean()) 1 else -1)
    val dir = Offset(sin(angle), cos(angle))
    val p = local / life
    val travel = size.width * 0.35f
    val head = start + dir * (travel * p)
    val tailLen = size.width * 0.12f * sin(p * PI.toFloat())
    val tail = head - dir * tailLen
    val fade = sin(p * PI.toFloat()) * scene.colors.starAlpha
    drawLine(
        Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.9f * fade)), start = tail, end = head),
        start = tail,
        end = head,
        strokeWidth = 1.6f * density,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawRidges(scene: SkyScene, ridges: List<Path>) {
    val c = scene.colors
    val h = size.height
    val horizon = h * HORIZON
    ridges.forEachIndexed { i, path ->
        val color = c.ridges[i]
        val shift = scene.parallax * size.width * 0.012f * (i + 1)
        translate(left = shift) {
            val top = horizon - h * 0.1f
            drawPath(
                path,
                Brush.verticalGradient(
                    0f to Oklab.mix(color, c.horizon, 0.18f - i * 0.04f),
                    0.35f to color,
                    1f to Oklab.mix(color, Color.Black, 0.25f),
                    startY = top,
                    endY = h,
                ),
            )
        }
        // Mist pools in the valleys between ranges.
        if (i < ridges.size - 1) {
            val mistY = horizon + h * (0.02f + i * 0.036f)
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, c.horizon.copy(alpha = 0.16f), Color.Transparent),
                    startY = mistY - h * 0.03f,
                    endY = mistY + h * 0.05f,
                ),
                topLeft = Offset(0f, mistY - h * 0.03f),
                size = Size(size.width, h * 0.08f),
            )
        }
    }
    // A gentle vignette grounds the scene.
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)),
            startY = horizon,
            endY = h,
        ),
        topLeft = Offset(0f, horizon),
        size = Size(size.width, h - horizon),
    )
}
