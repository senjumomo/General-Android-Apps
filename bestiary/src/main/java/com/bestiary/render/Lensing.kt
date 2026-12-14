package com.bestiary.render

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Light paths around a Schwarzschild black hole, in units where its mass M = 1
 * (horizon at r = 2, photon sphere at r = 3).
 *
 * A photon's path depends only on its impact parameter b, so every path is traced once
 * with the orbit equation u'' = 3u² − u (u = 1/r) and stored as r(φ). Each pixel of an
 * image then needs only lookups.
 */
object Geodesics {
    const val B_CRIT = 5.196152422706632 // 3√3: rays inside this fall in
    const val B_MAX = 48.0
    private const val N_B = 1400
    private const val H = 0.01
    private const val STORE_EVERY = 2
    const val PHI_STEP = H * STORE_EVERY
    const val U0 = 1.0 / 4000

    class Ray(
        /** r sampled every [PHI_STEP] radians from the start of the path. */
        val r: FloatArray,
        /** Angle swept until escape or capture (grid frame). */
        val phiEnd: Double,
        val captured: Boolean,
    )

    val bStep = B_MAX / (N_B - 1)

    val rays: Array<Ray> by lazy { Array(N_B) { trace(it * bStep) } }

    fun trace(b: Double): Ray {
        if (b < 1e-3) return Ray(floatArrayOf(4000f), 0.0, true)
        var u = U0
        var w = sqrt(max(1.0 / (b * b) - u * u * (1 - 2 * u), 0.0))
        val out = ArrayList<Float>(1024)
        var phi = 0.0
        var step = 0
        while (true) {
            if (step % STORE_EVERY == 0) out += (1.0 / max(u, U0)).toFloat()
            // RK4 on (u, w) with u' = w, w' = 3u² − u
            val k1u = w; val k1w = 3 * u * u - u
            val u2 = u + 0.5 * H * k1u; val w2 = w + 0.5 * H * k1w
            val k2u = w2; val k2w = 3 * u2 * u2 - u2
            val u3 = u + 0.5 * H * k2u; val w3 = w + 0.5 * H * k2w
            val k3u = w3; val k3w = 3 * u3 * u3 - u3
            val u4 = u + H * k3u; val w4 = w + H * k3w
            val k4u = w4; val k4w = 3 * u4 * u4 - u4
            val nu = u + H / 6 * (k1u + 2 * k2u + 2 * k3u + k4u)
            val nw = w + H / 6 * (k1w + 2 * k2w + 2 * k3w + k4w)
            phi += H
            step++
            if (nu >= 0.5) return Ray(out.toFloatArray(), phi, true)
            if (nu <= 0) {
                val frac = u / (u - nu)
                return Ray(out.toFloatArray(), phi - H + H * frac, false)
            }
            if (phi > 6 * PI) return Ray(out.toFloatArray(), phi, true)
            u = nu
            w = nw
        }
    }

    /** Index and blend weight for impact parameter [b]. */
    fun rayFor(b: Double): Ray = rays[(b / bStep).toInt().coerceIn(0, N_B - 1)]

    /** r at true angle [phiTrue] along [ray], or NaN past its end. */
    fun rAt(ray: Ray, b: Double, phiTrue: Double): Float {
        val p = (phiTrue - b * U0) / PHI_STEP
        if (p < 0) return Float.NaN
        val i = p.toInt()
        if (i + 1 >= ray.r.size) return Float.NaN
        val f = (p - i).toFloat()
        return ray.r[i] * (1 - f) + ray.r[i + 1] * f
    }

    /** Total bending of an escaping ray, in radians. */
    fun deflection(ray: Ray, b: Double) = ray.phiEnd + b * U0 - PI // traced to r = ∞, so only the start needs correcting
}

enum class Backdrop { Stars, Cluster }

/** Everything that distinguishes one black hole portrait from another. */
data class BlackHoleStyle(
    val inclinationDeg: Double = 80.0,
    val hasDisk: Boolean = true,
    val diskInner: Double = 6.0,
    val diskOuter: Double = 18.0,
    val hot: Color = Color(0xFFFFF4DC),
    val warm: Color = Color(0xFFFFA24C),
    val cool: Color = Color(0xFF8A1E0A),
    val viewHalf: Double = 22.0,
    val backdrop: Backdrop = Backdrop.Stars,
    val wormhole: Boolean = false,
    val spin: Float = 11f,
    /** A star behind the hole, for the shader to bend: x, y in units of M, and its radius; null for none. */
    val companion: FloatArray? = null,
    /** Fade the image to transparent towards its edge, so it can sit on any background. */
    val vignette: Boolean = false,
)

/** Renders [style] into a square bitmap of [n]×[n] pixels; call [render] each frame. */
class LensedImage(private val n: Int, private val style: BlackHoleStyle) {
    val bitmap: Bitmap = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    private val background = IntArray(n * n)
    private val pixels = IntArray(n * n)
    private var diskIdx = IntArray(0)
    private var diskR = FloatArray(0)
    private var diskPsi = FloatArray(0)
    private var diskBoost = FloatArray(0)
    private var lastT = Float.NaN
    /** Per-pixel opacity when [BlackHoleStyle.vignette] is on. */
    private val opacity: FloatArray? = if (!style.vignette) null else FloatArray(n * n) { i ->
        val dx = (i % n + 0.5f) / n * 2 - 1
        val dy = (i / n + 0.5f) / n * 2 - 1
        1 - smooth(0.62f, 0.98f, sqrt(dx * dx + dy * dy))
    }

    private val hot = style.hot
    private val warm = style.warm
    private val cool = style.cool

    // Disc texture: filaments and rings, periodic in angle so it can spin forever.
    private val texR = 96
    private val texPsi = 512
    private val texture = FloatArray(texR * texPsi).also { tex ->
        val rnd = kotlin.random.Random(41)
        val waves = List(9) {
            Triple(rnd.nextInt(2, 14).toDouble(), rnd.nextDouble(2.0, 9.0), rnd.nextDouble(0.0, 2 * PI))
        }
        for (i in 0 until texR) {
            val r = style.diskInner + (style.diskOuter - style.diskInner) * i / (texR - 1)
            for (j in 0 until texPsi) {
                val psi = 2 * PI * j / texPsi
                var v = 0.0
                waves.forEachIndexed { k, (m, twist, ph) ->
                    v += sin(m * psi + twist * ln(r) * 2.2 + ph) / (1 + k * 0.35)
                }
                v = v / 4.2 + 0.18 * sin(r * 3.1 + 1.3) + 0.12 * sin(r * 7.7)
                tex[i * texPsi + j] = (0.5 + 0.5 * v).toFloat().coerceIn(0f, 1f)
            }
        }
    }

    init {
        build()
    }

    private fun build() {
        val inc = style.inclinationDeg * PI / 180
        val sinI = sin(inc)
        val cosI = cos(inc)
        val half = n / 2.0
        val dIdx = ArrayList<Int>()
        val dR = ArrayList<Float>()
        val dPsi = ArrayList<Float>()
        val dBoost = ArrayList<Float>()
        for (py in 0 until n) {
            for (px in 0 until n) {
                val x = (px + 0.5 - half) / half * style.viewHalf
                val y = -(py + 0.5 - half) / half * style.viewHalf
                val b = sqrt(x * x + y * y)
                val idx = py * n + px
                val ray = Geodesics.rayFor(b)
                val cosA = if (b > 0) x / b else 1.0
                val sinA = if (b > 0) y / b else 0.0

                var hit = false
                if (style.hasDisk) {
                    // The disc plane meets this ray's plane where tan φ = −cos i / (sin α sin i).
                    var phi0 = atan2(-cosI, sinA * sinI)
                    if (phi0 <= 0) phi0 += PI
                    for (k in 0..4) {
                        val phi = phi0 + k * PI
                        if (phi >= ray.phiEnd + b * Geodesics.U0) break
                        val r = Geodesics.rAt(ray, b, phi)
                        if (r.isNaN()) break
                        if (r >= style.diskInner && r <= style.diskOuter) {
                            val sp = sin(phi)
                            val p0 = sp * cosA
                            val p1 = sp * sinA
                            val p2 = cos(phi)
                            val psi = atan2(p1 * cosI - p2 * sinI, p0)
                            // Doppler beaming: the side swinging towards us blazes brighter.
                            val beta = min(0.62, sqrt(1.0 / (r - 2.0)))
                            val towards = -sinI * p0
                            val gamma = 1 / sqrt(1 - beta * beta)
                            val g = sqrt(1 - 3.0 / r) / (gamma * (1 - beta * towards))
                            dIdx += idx
                            dR += r
                            dPsi += psi.toFloat()
                            dBoost += g.pow(3.4).toFloat()
                            hit = true
                            break
                        }
                    }
                }
                background[idx] = if (ray.captured) {
                    if (style.wormhole) otherSide(b, cosA, sinA) else 0xFF000000.toInt()
                } else {
                    val q = b - 16.0 * Geodesics.deflection(ray, b)
                    sky(q * cosA, q * sinA)
                }
                if (!hit) pixels[idx] = background[idx]
            }
        }
        diskIdx = dIdx.toIntArray()
        diskR = dR.toFloatArray()
        diskPsi = dPsi.toFloatArray()
        diskBoost = dBoost.toFloatArray()
        opacity?.let { op -> for (i in pixels.indices) { background[i] = fade(background[i], op[i]); pixels[i] = fade(pixels[i], op[i]) } }
        if (diskIdx.isEmpty()) bitmap.setPixels(background, 0, n, 0, 0, n, n)
    }

    private fun fade(argb: Int, a: Float): Int = ((a * 255).toInt().coerceIn(0, 255) shl 24) or (argb and 0xFFFFFF)

    fun render(t: Float) {
        if (diskIdx.isEmpty() || t == lastT) return
        lastT = t
        val rin = style.diskInner.toFloat()
        val rout = style.diskOuter.toFloat()
        for (k in diskIdx.indices) {
            val r = diskR[k]
            val omega = r.toDouble().pow(-1.5).toFloat() * style.spin
            var psi = (diskPsi[k] - omega * t) / (2 * PI.toFloat())
            psi -= floor(psi)
            val ti = ((r - rin) / (rout - rin) * (texR - 1)).toInt().coerceIn(0, texR - 1)
            val tj = (psi * texPsi).toInt().coerceIn(0, texPsi - 1)
            val tex = texture[ti * texPsi + tj]
            val emission = (rin / r).pow(2.1f) *
                smooth(rin, rin * 1.12f, r) * (1 - smooth(rout * 0.62f, rout, r))
            val v = emission * (0.4f + 1.2f * tex) * diskBoost[k] * 2.1f
            val i = diskIdx[k]
            val lit = screen(background[i] or (0xFF shl 24), palette(v), (v * 2.4f).coerceIn(0f, 1f))
            pixels[i] = if (opacity == null) lit else fade(lit, opacity[i])
        }
        bitmap.setPixels(pixels, 0, n, 0, 0, n, n)
    }

    private fun palette(v: Float): Color = when {
        v < 0.35f -> lerp(cool, warm, v / 0.35f)
        v < 0.8f -> lerp(warm, hot, (v - 0.35f) / 0.45f)
        else -> lerp(hot, Color.White, ((v - 0.8f) / 0.8f).coerceIn(0f, 1f))
    }

    // ── Backdrops ─────────────────────────────────────────────

    private fun sky(x: Double, y: Double): Int {
        val cluster = style.backdrop == Backdrop.Cluster
        val rr = sqrt(x * x + y * y)
        val density = if (cluster) (0.9 * exp(-rr / 26) + 0.2) else 0.28
        val s = stars(x, y, if (cluster) 0.7 else 0.85, density, 7, if (cluster) 2.6 else 1.3)
        val neb = nebula(x * 0.045, y * 0.045, 3)
        val base = if (cluster) {
            val glow = (0.9 * exp(-rr / 18)).toFloat()
            Color(0.16f * glow + 0.02f, 0.11f * glow + 0.016f, 0.05f * glow + 0.03f)
        } else {
            Color(0.012f + 0.05f * neb, 0.012f + 0.025f * neb, 0.035f + 0.07f * neb)
        }
        val warmStar = if (cluster) Color(1f, 0.9f, 0.72f) else Color(0.86f, 0.9f, 1f)
        return screen(base.toArgb(), warmStar, s.coerceIn(0f, 1f))
    }

    /** The far side of a wormhole: a different, warmer universe. */
    private fun otherSide(b: Double, cosA: Double, sinA: Double): Int {
        val f = b / Geodesics.B_CRIT
        val q = 2.6 * f / (1.04 - f) // the far sky crowds in towards the rim
        val x = q * cosA
        val y = q * sinA
        val neb = nebula(x * 0.35 + 11, y * 0.35 - 4, 9)
        val neb2 = nebula(x * 0.7 - 3, y * 0.7 + 8, 13)
        // A bright galaxy sits dead ahead on the far side.
        val core = exp(-(x * x + y * y) / 1.4).toFloat()
        val base = Color(
            (0.08f + 0.75f * neb + 0.9f * core).coerceIn(0f, 1f),
            (0.05f + 0.30f * neb + 0.30f * neb2 + 0.75f * core).coerceIn(0f, 1f),
            (0.16f + 0.55f * neb2 + 0.55f * core).coerceIn(0f, 1f),
        )
        val s = stars(x * 3, y * 3, 0.7, 0.45, 23, 2.0)
        val rim = exp(-((1 - f) / 0.025).let { it * it }).toFloat()
        return screen(screen(base.toArgb(), Color(1f, 0.92f, 0.85f), s.coerceIn(0f, 1f)), Color(0.85f, 0.93f, 1f), rim)
    }

    private fun stars(x: Double, y: Double, cell: Double, density: Double, seed: Int, gain: Double): Float {
        val ix = floor(x / cell).toInt()
        val iy = floor(y / cell).toInt()
        var sum = 0.0
        val sigma2 = 0.0045 * style.viewHalf / 22.0
        for (dx in -1..1) for (dy in -1..1) {
            val cx = ix + dx
            val cy = iy + dy
            if (hash(cx, cy, seed) > density) continue
            val sx = (cx + hash(cx, cy, seed + 1)) * cell
            val sy = (cy + hash(cx, cy, seed + 2)) * cell
            val br = hash(cx, cy, seed + 3).let { it * it * it } * 0.9 + 0.1
            val d2 = (x - sx) * (x - sx) + (y - sy) * (y - sy)
            sum += br * exp(-d2 / (sigma2 * (0.6 + br)))
        }
        return (sum * gain).toFloat()
    }

    private fun nebula(x: Double, y: Double, seed: Int): Float {
        var v = 0.0
        var amp = 0.55
        var f = 1.0
        repeat(4) {
            v += amp * valueNoise(x * f, y * f, seed + it * 17)
            amp *= 0.5
            f *= 2.03
        }
        return ((v - 0.35) * 1.6).toFloat().coerceIn(0f, 1f)
    }

    private fun valueNoise(x: Double, y: Double, seed: Int): Double {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val fx = x - ix
        val fy = y - iy
        val ux = fx * fx * (3 - 2 * fx)
        val uy = fy * fy * (3 - 2 * fy)
        val a = hash(ix, iy, seed)
        val b = hash(ix + 1, iy, seed)
        val c = hash(ix, iy + 1, seed)
        val d = hash(ix + 1, iy + 1, seed)
        return a + (b - a) * ux + (c - a) * uy + (a - b - c + d) * ux * uy
    }
}

internal fun hash(x: Int, y: Int, seed: Int): Double {
    var h = x * 374761393 + y * 668265263 + seed * 1274126177
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0x7fffffff) / 2147483647.0
}

private fun smooth(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

private fun lerp(a: Color, b: Color, t: Float): Color {
    val k = t.coerceIn(0f, 1f)
    return Color(
        a.red + (b.red - a.red) * k,
        a.green + (b.green - a.green) * k,
        a.blue + (b.blue - a.blue) * k,
    )
}

/** Screen blend: light adds to light without clipping harshly. */
private fun screen(under: Int, over: Color, alpha: Float): Int {
    val r0 = ((under shr 16) and 0xFF) / 255f
    val g0 = ((under shr 8) and 0xFF) / 255f
    val b0 = (under and 0xFF) / 255f
    val r = 1 - (1 - r0) * (1 - over.red * alpha)
    val g = 1 - (1 - g0) * (1 - over.green * alpha)
    val b = 1 - (1 - b0) * (1 - over.blue * alpha)
    return (0xFF shl 24) or ((r * 255).toInt().coerceIn(0, 255) shl 16) or
        ((g * 255).toInt().coerceIn(0, 255) shl 8) or (b * 255).toInt().coerceIn(0, 255)
}

/** Tests render synchronously so screenshots are never caught half-built. */
val LocalSyncRender = staticCompositionLocalOf { false }

@Composable
fun LensedBlackHole(
    style: BlackHoleStyle,
    resolution: Int,
    time: () -> Float,
    modifier: Modifier = Modifier,
) {
    val sync = LocalSyncRender.current
    val image by produceState(if (sync) LensedImage(resolution, style) else null, style, resolution) {
        if (value == null) value = withContext(Dispatchers.Default) { LensedImage(resolution, style) }
    }
    Canvas(modifier) {
        val img = image ?: return@Canvas
        img.render(time())
        drawImage(
            img.bitmap.asImageBitmap(),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            filterQuality = FilterQuality.High,
        )
    }
}
