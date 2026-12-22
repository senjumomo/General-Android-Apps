package com.tidewater

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** An orbit camera that eases towards where the fingers put it, and never ends up inside the rock or under the waves. */
class Rig(private val rock: (Float, Float, Float) -> Float) {
    var yaw = HOME_YAW; private set
    var pitch = HOME_PITCH; private set
    var dist = HOME_DIST; private set
    var aimYaw = yaw; private set
    var aimPitch = pitch; private set
    var aimDist = dist; private set

    /** Extra turn from tilting the phone, in radians. */
    @Volatile var tiltX = 0f
    @Volatile var tiltY = 0f
    private var easedTiltX = 0f
    private var easedTiltY = 0f

    /** How far to slide the picture so an open sheet does not cover it, as a share of the screen. */
    @Volatile var panX = 0f
    @Volatile var panY = 0f
    var shiftX = 0f; private set
    var shiftY = 0f; private set

    val eye = FloatArray(3)

    /** Right, up and forward, one after the other. */
    val axes = FloatArray(9)
    val tan = FloatArray(2)

    fun orbit(dxDp: Float, dyDp: Float) {
        aimYaw -= dxDp * .0062f
        aimPitch = (aimPitch + dyDp * .0048f).coerceIn(-.12f, 1.3f)
    }

    fun zoom(factor: Float) {
        aimDist = (aimDist * factor).coerceIn(3.2f, 24f)
    }

    fun home() {
        aimYaw = HOME_YAW + (round((yaw - HOME_YAW) / TAU) * TAU).toFloat()
        aimPitch = HOME_PITCH
        aimDist = HOME_DIST
    }

    fun jump(yaw: Float, pitch: Float, dist: Float) {
        this.yaw = yaw; this.pitch = pitch; this.dist = dist
        aimYaw = yaw; aimPitch = pitch; aimDist = dist
    }

    fun update(dt: Float, aspect: Float, crest: Float) {
        val ease = 1 - exp(-dt * 11)
        yaw += (aimYaw - yaw) * ease
        pitch += (aimPitch - pitch) * ease
        dist *= (aimDist / dist).pow(ease)
        easedTiltX += (tiltX - easedTiltX) * ease * .6f
        easedTiltY += (tiltY - easedTiltY) * ease * .6f
        shiftX += (panX - shiftX) * ease
        shiftY += (panY - shiftY) * ease

        val p = (pitch + easedTiltY).coerceIn(-.14f, 1.32f)
        val y = yaw + easedTiltX
        val dx = sin(y) * cos(p)
        val dy = sin(p)
        val dz = cos(y) * cos(p)
        var d = dist * (1 + shiftY * .35f)
        repeat(24) { // back out of solid rock
            val gap = rock(TX + dx * d, TY + dy * d, dz * d)
            if (gap <= .45f) d += max(.12f, .5f - gap)
        }
        eye[0] = TX + dx * d
        eye[1] = max(TY + dy * d, crest + .22f)
        eye[2] = dz * d

        var fx = TX - eye[0]
        var fy = TY - eye[1]
        var fz = -eye[2]
        val l = sqrt(fx * fx + fy * fy + fz * fz)
        fx /= l; fy /= l; fz /= l
        val rl = hypot(fz, fx)
        val rx = -fz / rl
        val rz = fx / rl
        floatArrayOf(rx, 0f, rz, -rz * fy, rz * fx - rx * fz, rx * fy, fx, fy, fz).copyInto(axes)
        tan[0] = if (aspect < 1) FOV else FOV * aspect
        tan[1] = if (aspect < 1) FOV / aspect else FOV
    }

    private companion object {
        const val HOME_YAW = .16f
        const val HOME_PITCH = .10f
        const val HOME_DIST = 9.6f
        const val FOV = .43f
        const val TX = .05f
        const val TY = 1.75f
    }
}

/** The sculpture: three rings, each turning on pins fixed in the one outside it, and the glass in the middle. */
class Gimbal {
    val center = floatArrayOf(.12f, 2.08f, .25f)

    /** Rows are each part's own axes. Order: inner ring, middle ring, outer ring, glass. */
    val parts = Array(4) { FloatArray(9) }

    fun update(t: Double) {
        val outer = mul(rx(1.15 + sin(t * .17) * .25), ry(t * .21))
        val middle = mul(rx(t * .43 + .9), outer)
        val inner = mul(rz(t * .61 + .5), middle)
        val glass = mul(rx(t * .37), inner)
        listOf(inner, middle, outer, glass).forEachIndexed { i, m -> for (k in 0..8) parts[i][k] = m[k].toFloat() }
        center[1] = (2.08 + sin(t * .8) * .055).toFloat()
    }

    /** Model matrix of a part, column by column; [mirror] turns it upside down for the reflection in the water. */
    fun transform(part: Int, mirror: Boolean, out: FloatArray) {
        val m = parts[part]
        val s = if (mirror) -1f else 1f
        for (c in 0..2) {
            out[c * 4] = m[c * 3] * SCALE
            out[c * 4 + 1] = m[c * 3 + 1] * SCALE * s
            out[c * 4 + 2] = m[c * 3 + 2] * SCALE
            out[c * 4 + 3] = 0f
        }
        out[12] = center[0]; out[13] = center[1] * s; out[14] = center[2]; out[15] = 1f
    }

    private fun rx(a: Double) = doubleArrayOf(1.0, 0.0, 0.0, 0.0, cos(a), sin(a), 0.0, -sin(a), cos(a))
    private fun ry(a: Double) = doubleArrayOf(cos(a), 0.0, -sin(a), 0.0, 1.0, 0.0, sin(a), 0.0, cos(a))
    private fun rz(a: Double) = doubleArrayOf(cos(a), sin(a), 0.0, -sin(a), cos(a), 0.0, 0.0, 0.0, 1.0)
    private fun mul(a: DoubleArray, b: DoubleArray) = DoubleArray(9) { i -> (0..2).sumOf { a[i / 3 * 3 + it] * b[it * 3 + i % 3] } }

    private companion object { const val SCALE = 1.22f }
}

/** A light's view of a ball of radius [r] round [c], looking along the sun's rays. Column by column. */
fun sunView(sun: FloatArray, c: FloatArray, r: Float): FloatArray {
    val f = FloatArray(3) { -sun[it] }
    val up = if (abs(f[1]) > .95f) floatArrayOf(1f, 0f, 0f) else floatArrayOf(0f, 1f, 0f)
    val x = cross(up, f)
    val l = sqrt(dot(x, x))
    for (i in 0..2) x[i] /= l
    val y = cross(f, x)
    val k = 1 / r
    return floatArrayOf(
        x[0] * k, y[0] * k, f[0] * k, 0f, x[1] * k, y[1] * k, f[1] * k, 0f, x[2] * k, y[2] * k, f[2] * k, 0f,
        -dot(x, c) * k, -dot(y, c) * k, -dot(f, c) * k, 1f,
    )
}

fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
fun times(a: FloatArray, b: FloatArray) = FloatArray(16) { i -> (0..3).sumOf { a[it * 4 + i % 4].toDouble() * b[i / 4 * 4 + it] }.toFloat() }
fun radians(degrees: Float) = (degrees * PI / 180).toFloat()
