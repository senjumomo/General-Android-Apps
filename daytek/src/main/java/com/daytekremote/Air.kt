package com.daytekremote

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** How far the air has travelled, and where the swing has it pointing. Read only while drawing. */
@Stable
class Air {
    /** Rises by 1 a second at the lowest fan speed. Starts part-way, so that a still picture has air in it. */
    var travel by mutableDoubleStateOf(40.0)
        internal set
    var upDown by mutableFloatStateOf(0f)
        internal set
    var leftRight by mutableFloatStateOf(0f)
        internal set
}

/** Air that moves as fast as the fan blows. It stands still while the AC is off, or if the phone has animations removed. */
@Composable
fun rememberAir(remote: Remote): Air {
    val air = remember { Air() }
    val s by rememberUpdatedState(remote.state)
    val fan by rememberUpdatedState(remote.ac.fanNow(remote.state))
    LaunchedEffect(s.on) {
        if (!s.on || coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        var last = 0L
        var clock = 0.0
        var speed = 0f
        var tall = 0f
        var wide = 0f
        while (true) withInfiniteAnimationFrameNanos { now ->
            val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
            last = now
            clock += dt
            // Everything eases towards its target, as a real fan and louvre would.
            val k = 1 - exp(-dt * 2.2f)
            speed += (pace(s, fan) - speed) * k
            tall += ((if (s.swingUpDown) 1f else 0f) - tall) * k
            wide += ((if (s.swingLeftRight) 1f else 0f) - wide) * k
            air.travel += (dt * speed).toDouble()
            air.upDown = tall * sin(clock * 0.9).toFloat()
            air.leftRight = wide * sin(clock * 0.7).toFloat()
        }
    }
    return air
}

private fun pace(s: AcState, fan: FanSpeed) = when {
    s.turbo -> 4.2f
    s.sleep -> 0.6f
    else -> when (fan) { FanSpeed.Low -> 1f; FanSpeed.Auto, FanSpeed.Mid -> 1.8f; FanSpeed.High -> 3f }
}

/** Top and bottom colour of the sky. All are dark enough for white text. Cool gets icier and Heat redder with each degree. */
fun sky(s: AcState, dark: Boolean): Pair<Color, Color> {
    val (top, bottom) = if (!s.on) OFF else {
        val t = ((s.temp - 16) / 14f).coerceIn(0f, 1f)
        when (s.mode) {
            Mode.Cool -> mix(Color(0xFF0B2A78) to Color(0xFF1F63CF), Color(0xFF07566F) to Color(0xFF147C96), t)
            Mode.Heat -> mix(Color(0xFF7A3D08) to Color(0xFFAE5C10), Color(0xFF6B0F1C) to Color(0xFFCB3518), t)
            Mode.Dry -> Color(0xFF0A4A3F) to Color(0xFF1A7C5E)
            Mode.Fan -> Color(0xFF27424F) to Color(0xFF4A7082)
            Mode.Auto -> Color(0xFF3B1F63) to Color(0xFF8A3F8F)
        }
    }
    return if (dark) dim(top, 0.5f) to dim(bottom, 0.56f) else top to bottom
}

private val OFF = Color(0xFF3A464B) to Color(0xFF566469)
private fun mix(a: Pair<Color, Color>, b: Pair<Color, Color>, t: Float) =
    lerp(a.first, b.first, t) to lerp(a.second, b.second, t)
private fun dim(c: Color, by: Float) = Color(c.red * by, c.green * by, c.blue * by)

/** The sky behind the display. Switching on spreads it from the power key below; switching off draws it back. */
@Composable
fun Sky(state: AcState, air: Air, top: Color, bottom: Color, offTop: Color, offBottom: Color, modifier: Modifier) {
    val lit by animateFloatAsState(if (state.on) 1f else 0f, tween(if (state.on) 700 else 420), label = "lit")
    val reveal = remember { Path() }
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(offTop, offBottom)))
        if (lit == 0f) return@Canvas
        val from = Offset(size.width / 2, size.height * 1.15f)
        reveal.rewind()
        reveal.addOval(Rect(from, hypot(from.x, from.y) * lit * 1.02f))
        clipPath(reveal) {
            drawRect(Brush.verticalGradient(listOf(top, bottom)))
            weather(state.mode, air)
        }
    }
}

private fun part(x: Double) = (x - floor(x)).toFloat()

/** Scattered but fixed values between 0 and 1 for the [i]-th particle. */
private fun seed(i: Int, k: Int) = part(sin(i * 127.1 + k * 311.7) * 43758.5453)

private fun DrawScope.weather(mode: Mode, air: Air) {
    val p = air.travel
    val w = size.width
    val h = size.height
    when (mode) {
        Mode.Cool -> glow(Offset(w * 0.86f, h * 0.05f), w * 0.75f, Color(0xFFBFEBFF), 0.30f)
        Mode.Heat -> glow(Offset(w * 0.72f, h * 1.1f), w * 0.85f, Color(0xFFFFB43C), 0.42f)
        Mode.Dry -> glow(Offset(w * 0.9f, h * 0.1f), w * 0.7f, Color(0xFFD9FFC9), 0.24f)
        Mode.Fan -> glow(Offset(w * 0.8f, h * 0.2f), w * 0.8f, Color.White, 0.16f)
        Mode.Auto -> glow(Offset(w * 0.85f, h * 0.95f), w * 0.8f, Color(0xFFFFA98A), 0.34f)
    }
    breeze(air, if (mode == Mode.Fan) 11 else 6, if (mode == Mode.Fan) 0.42f else 0.24f)
    val count = when (mode) { Mode.Cool -> 30; Mode.Heat -> 34; Mode.Dry -> 22; Mode.Fan -> 0; Mode.Auto -> 18 }
    for (i in 0 until count) {
        // Near ones are larger, faster and fainter, as if out of focus.
        val z = seed(i, 1).let { 0.35f + it * it * 1.15f }
        val run = part(seed(i, 2) + p * (0.035 + 0.055 * z))
        val wave = sin(p * (0.5 + seed(i, 4)) + i).toFloat()
        val fall = if (mode == Mode.Cool) run else 1 - run
        val x = part(seed(i, 3).toDouble() + p * 0.018 * z + air.leftRight * 0.10 * z) * (w + 60.dp.toPx()) - 30.dp.toPx() + wave * 7.dp.toPx()
        val at = Offset(x, fall * (h + 40.dp.toPx()) - 20.dp.toPx() + air.upDown * 14.dp.toPx() * z)
        val ends = (run * 6).coerceAtMost((1 - run) * 6).coerceIn(0f, 1f)
        val alpha = ends * (if (z > 1f) 0.18f else 0.44f)
        when (mode) {
            Mode.Cool -> flake(at, z * 9.dp.toPx(), (p * 14 * (0.5 - seed(i, 5))).toFloat() * 2 + i * 31, Color.White.copy(alpha = alpha))
            Mode.Heat -> {
                val r = z * 2.6.dp.toPx() * (1 - run * 0.5f)
                drawCircle(Color(0xFFFFC266).copy(alpha = alpha * 0.35f), r * 2.6f, at)
                drawCircle(Color(0xFFFFE3A8).copy(alpha = (alpha * 1.5f).coerceAtMost(0.8f)), r, at)
            }
            // Drops rise, shrink and are gone: the room is drying.
            Mode.Dry -> drop(at, z * 8.dp.toPx() * (1 - run * 0.75f), Color(0xFFDFFFF0).copy(alpha = alpha))
            else -> drawCircle((if (i % 2 == 0) Color(0xFFFFD2B8) else Color(0xFFCFE4FF)).copy(alpha = alpha * 0.8f), z * 4.dp.toPx(), at)
        }
    }
}

private fun DrawScope.glow(at: Offset, r: Float, color: Color, alpha: Float) =
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)), at, r), r, at)

/** Long streaks of moving air that bend with the up-down swing. */
private fun DrawScope.breeze(air: Air, count: Int, strength: Float) {
    val w = size.width
    for (i in 0 until count) {
        val length = w * (0.35f + 0.4f * seed(i, 11))
        val head = part(seed(i, 12) + air.travel * (0.07 + 0.06 * seed(i, 13))) * (w + 2 * length) - length * 0.5f
        val y = size.height * (0.08f + 0.88f * (i + 0.5f * seed(i, 14)) / count)
        val path = Path()
        for (n in 0..14) {
            val x = head - length + length * n / 14
            val bend = sin(x / w * 2 * PI * (0.7 + 0.5 * seed(i, 15)) + i).toFloat() * 9.dp.toPx() + air.upDown * (x / w) * 34.dp.toPx()
            if (n == 0) path.moveTo(x, y + bend) else path.lineTo(x, y + bend)
        }
        val ink = Color.White
        drawPath(
            path, Brush.horizontalGradient(listOf(ink.copy(alpha = 0f), ink.copy(alpha = strength), ink.copy(alpha = 0f)), head - length, head),
            style = Stroke((1.2f + 1.6f * seed(i, 16)).dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.flake(at: Offset, r: Float, turn: Float, ink: Color) {
    val stroke = (r * 0.15f).coerceAtLeast(1f)
    // One path, so that the arms do not show through each other.
    val p = Path()
    fun line(a: Offset, b: Offset) { p.moveTo(at.x + a.x, at.y + a.y); p.lineTo(at.x + b.x, at.y + b.y) }
    for (i in 0 until 6) {
        val a = Math.toRadians(i * 60.0)
        fun arm(along: Float, side: Float) = Offset(
            (cos(a) * along - sin(a) * side).toFloat() * r, (sin(a) * along + cos(a) * side).toFloat() * r,
        )
        line(Offset.Zero, arm(1f, 0f))
        if (r > 4.dp.toPx()) { line(arm(0.55f, 0f), arm(0.82f, 0.27f)); line(arm(0.55f, 0f), arm(0.82f, -0.27f)) }
    }
    rotate(turn, at) { drawPath(p, ink, style = Stroke(stroke, cap = StrokeCap.Round)) }
}

private fun DrawScope.drop(at: Offset, r: Float, ink: Color) = drawPath(Path().apply {
    moveTo(at.x, at.y - r * 1.3f)
    cubicTo(at.x + r * 0.35f, at.y - r * 0.6f, at.x + r * 0.75f, at.y - r * 0.1f, at.x + r * 0.75f, at.y + r * 0.3f)
    arcTo(Rect(Offset(at.x, at.y + r * 0.3f), r * 0.75f), 0f, 180f, false)
    cubicTo(at.x - r * 0.75f, at.y - r * 0.1f, at.x - r * 0.35f, at.y - r * 0.6f, at.x, at.y - r * 1.3f)
    close()
}, ink)
