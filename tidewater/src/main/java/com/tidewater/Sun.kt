package com.tidewater

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Where the sun is, and what colour its light has left after crossing the air, for a time of day from 0 (golden hour) to 1 (noon). */
class Sun(val time: Float) {
    private val elevation = (4 + 56 * time.toDouble().pow(1.25)) * PI / 180
    val dir: FloatArray
    val color = FloatArray(3)

    /** Direction of the light once it is under water. */
    val bent: FloatArray

    init {
        val az = -.30 + time * 2.4
        val c = cos(elevation)
        val y = sin(elevation)
        dir = floatArrayOf((sin(az) * c).toFloat(), y.toFloat(), (-cos(az) * c).toFloat())
        val k = 1 / 1.333
        bent = floatArrayOf((dir[0] * k).toFloat(), sqrt(1 - k * k * (1 - y * y)).toFloat(), (dir[2] * k).toFloat())

        // Optical depth of air, haze and ozone along the sun ray, with the same densities as the sky shader
        val ground = 6360.0
        val r = ground + .05
        val length = -r * y + sqrt(r * r * (y * y - 1) + 6460.0 * 6460.0)
        val depth = DoubleArray(3)
        var last = 0.0
        for (i in 1..60) {
            val l = length * (i / 60.0).pow(2)
            val m = (l + last) / 2
            val dt = l - last
            last = l
            val h = sqrt(m * m + 2 * m * r * y + r * r) - ground
            depth[0] += exp(-h / 8) * dt
            depth[1] += exp(-h / 1.2) * dt
            depth[2] += max(0.0, 1 - abs(h - 25) / 15) * dt
        }
        for (i in 0..2) color[i] = (22 * exp(-(AIR[i] * depth[0] + HAZE * 4.4 * 1.11 * depth[1] + OZONE[i] * depth[2]) * 1e-3)).toFloat()
    }

    /** Exposure in stops that keeps the scene readable from dusk to noon. */
    val exposure: Float
        get() = (ln(.84 / (.35 + 1.25 * sin(elevation) * (color[1] / 16) + color[0] / 60).pow(.72)) / ln(2.0)).toFloat()

    companion object {
        const val HAZE = .85f
        private val AIR = doubleArrayOf(5.802, 13.558, 33.1)
        private val OZONE = doubleArrayOf(.65, 1.881, .085)

        fun clock(time: Float): String {
            val minutes = ((18.75 - 6.75 * time.toDouble().pow(.8)) * 60).roundToInt()
            return "%d:%02d".format(minutes / 60, minutes % 60)
        }
    }
}
